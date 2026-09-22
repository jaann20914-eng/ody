package com.ssafy.backend.realtime.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.annotation.support.SimpAnnotationMethodMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.MimeTypeUtils;

import com.ssafy.backend.common.CustomException;
import com.ssafy.backend.realtime.config.WebSocketAuthInterceptor.WebSocketPrincipal;
import com.ssafy.backend.realtime.dto.reaction.ReactionRequest;
import com.ssafy.backend.realtime.dto.ride.RideEndReason;
import com.ssafy.backend.realtime.dto.ride.RideViewKind;
import com.ssafy.backend.realtime.dto.ride.RideViewPayload;
import com.ssafy.backend.realtime.dto.ride.RideViewRequest;
import com.ssafy.backend.realtime.error.RealtimeErrorCode;
import com.ssafy.backend.realtime.message.RealtimeMessageType;
import com.ssafy.backend.realtime.message.WebSocketDestination;
import com.ssafy.backend.realtime.scheduler.PresenceCleanupScheduler;
import com.ssafy.backend.realtime.service.reaction.ReactionService;
import com.ssafy.backend.realtime.service.ride.RideViewService;
import com.ssafy.backend.realtime.session.WebSocketSessionService;
import com.ssafy.backend.security.JwtTokenProvider;

/**
 * 589·590·591 을 실제 Redis 로 돌려 본다 — 단위 테스트가 mock 으로 가렸던 자리들이다.
 *
 * SCAN 으로 남은 탑승을 찾는 것, 지도 화면 모양을 hash 로 저장하고 다시 읽는 것, 반응 쿨다운 키가
 * 실제로 생기고 막는 것, REST 검증·인증, STOMP 매핑과 소문자 enum 역직렬화.
 * 바깥 세계(DB·좌표·표시·발송)는 {@link RealtimeScenarioSupport} 와 같이 가짜다.
 */
@Import(JdbcTransactionOnlyConfig.class)
@EnabledIfEnvironmentVariable(named = "RUN_REDIS_INTEGRATION", matches = "true")
@AutoConfigureMockMvc
@SpringBootTest(properties = {
		"spring.profiles.active=test,realtime",
		"spring.data.redis.host=${REDIS_TEST_HOST:127.0.0.1}",
		"spring.data.redis.port=${REDIS_TEST_PORT:6380}",
		// 스케줄러가 시험 중에 끼어들지 않게 한다. 정리는 테스트가 직접 부른다.
		"realtime.presence.sweep-interval-ms=3600000",
		"realtime.presence.recount-interval-ms=3600000",
		"realtime.presence.ride-orphan-sweep-interval-ms=3600000",
		"realtime.viewport.cell-counts-interval-ms=3600000",
})
class RideViewReactionRedisIntegrationTests extends RealtimeScenarioSupport {

	@Autowired RideViewService rideViewService;
	@Autowired ReactionService reactionService;
	@Autowired PresenceCleanupScheduler scheduler;
	@Autowired WebSocketSessionService webSocketSessionService;
	@Autowired SimpAnnotationMethodMessageHandler stompHandler;
	@Autowired JwtTokenProvider jwtTokenProvider;
	@Autowired MockMvc mockMvc;

	/** 부모가 모르는 키다. 이 시험이 만든 것만 지운다. */
	@AfterEach
	void wipeViewAndCooldownKeys() {
		redis.delete(redis.keys("ride:view:scenario-it-*"));
		redis.delete(redis.keys("reaction-cd:scenario-it-*"));
	}

	// ── 589 · 접속 없이 남은 따라가기 정리 ─────────────────────

	@Test
	@DisplayName("SCAN 이 따라가는 사람을 찾고, presence 가 사라진 탑승만 지운다")
	void orphanSweepRemovesRideWithoutPresence() {
		String captain = stand(SONG_A);
		String ghost = stand(SONG_B);
		String alive = stand(SONG_C);
		rideService.mount(ghost, captain);
		rideService.mount(alive, captain);
		assertThat(rideRepository.ridingEmails()).contains(ghost, alive);

		// 정리가 건너뛰어진 것처럼 presence 만 지운다. 탑승 등록은 남아 있다.
		redis.delete("presence:user:" + ghost);
		redis.opsForZSet().remove("presence:expiry", ghost);

		scheduler.sweepOrphanRides();

		assertThat(redis.hasKey("ride:captain:" + ghost)).isFalse();
		assertThat(redis.hasKey("ride:captain:" + alive)).isTrue();
		assertThat(rideRepository.riders(captain)).containsExactly(alive);
	}

	@Test
	@DisplayName("접속 번호가 바뀐 탑승도 정리한다 — 재접속 정리가 예외로 빠진 경우다")
	void orphanSweepRemovesRideFromOldConnection() {
		String captain = stand(SONG_A);
		String rider = stand(SONG_B);
		rideService.mount(rider, captain);

		// 새 접속이 들어왔는데 onUserGone 이 안 돈 것처럼 번호만 올린다.
		redis.opsForHash().put("presence:user:" + rider, "epoch", "2");

		scheduler.sweepOrphanRides();

		assertThat(redis.hasKey("ride:captain:" + rider)).isFalse();
		assertThat(rideRepository.riders(captain)).isEmpty();
		// 갇히지 않는다 — riding 표시가 지워져 다시 곡에 설 수 있다.
		assertThat(redis.opsForHash().hasKey("presence:user:" + rider, "riding")).isFalse();
	}

	// ── 591 · 지도 화면 모양 ───────────────────────────────

	@Test
	@DisplayName("화면 모양을 저장하면 그대로 읽히고, 탑승 직후 그 사람에게 한 번 간다")
	void viewIsStoredAndSentOnMount() {
		String captain = stand(SONG_A);
		RideViewPayload journey = new RideViewPayload(RideViewKind.JOURNEY, 10L, 20L, null, null);
		// 종류에 맞지 않는 번호(playlistId)는 버려져야 한다.
		rideViewService.relay(captain, new RideViewRequest(RideViewKind.JOURNEY, 10L, 20L, 99L, null));
		assertThat(rideRepository.findView(captain)).isEqualTo(journey);

		// 종류를 바꾸면 옛 종류의 번호가 남지 않아야 한다.
		rideViewService.relay(captain, new RideViewRequest(RideViewKind.NEARBY, null, null, null, 7L));
		assertThat(rideRepository.findView(captain))
				.isEqualTo(new RideViewPayload(RideViewKind.NEARBY, null, null, null, 7L));
		assertThat(redis.opsForHash().hasKey("ride:view:" + captain, "startMusicId")).isFalse();

		String rider = stand(SONG_B);
		clearInvocations(realtimeMessageService);
		rideService.mount(rider, captain);

		verify(realtimeMessageService).sendToUser(eq(rider), eq(WebSocketDestination.QUEUE_PRESENCE),
				eq(RealtimeMessageType.RIDE_VIEW),
				eq(new RideViewPayload(RideViewKind.NEARBY, null, null, null, 7L)));
	}

	@Test
	@DisplayName("기본 지도로 돌아가면 키가 없어지고, 탑승 직후 아무것도 안 간다")
	void defaultViewDeletesKeyAndSendsNothingOnMount() {
		String captain = stand(SONG_A);
		rideViewService.relay(captain, new RideViewRequest(RideViewKind.PLAYLIST, null, null, 3L, null));
		rideViewService.relay(captain, new RideViewRequest(RideViewKind.DEFAULT, null, null, null, null));
		assertThat(redis.hasKey("ride:view:" + captain)).isFalse();

		String rider = stand(SONG_B);
		clearInvocations(realtimeMessageService);
		rideService.mount(rider, captain);

		verify(realtimeMessageService, never()).sendToUser(any(), any(), eq(RealtimeMessageType.RIDE_VIEW), any());
	}

	@Test
	@DisplayName("마지막 라이더가 내리면 화면 모양이 지워지고, 한 명이라도 남으면 유지된다")
	void lastDismountClearsView() {
		String captain = stand(SONG_A);
		String rider1 = stand(SONG_B);
		String rider2 = stand(SONG_C);
		rideService.mount(rider1, captain);
		rideService.mount(rider2, captain);
		rideViewService.relay(captain, new RideViewRequest(RideViewKind.NEARBY, null, null, null, 7L));

		rideService.dismount(rider1);
		assertThat(redis.hasKey("ride:view:" + captain)).isTrue();

		rideService.dismount(rider2);
		assertThat(redis.hasKey("ride:view:" + captain)).isFalse();
	}

	@Test
	@DisplayName("인솔자가 사라져 선단이 해체되면 화면 모양도 지워진다")
	void disbandClearsView() {
		String captain = stand(SONG_A);
		String rider = stand(SONG_B);
		rideService.mount(rider, captain);
		rideViewService.relay(captain, new RideViewRequest(RideViewKind.JOURNEY, 10L, 20L, null, null));

		rideService.disband(captain, RideEndReason.CAPTAIN_LEFT);

		assertThat(redis.hasKey("ride:view:" + captain)).isFalse();
		assertThat(redis.hasKey("ride:captain:" + rider)).isFalse();
	}

	@Test
	@DisplayName("STOMP /app/ride/view 가 소문자 kind 를 읽어 저장하고, 번호가 빠지면 RIDE_VIEW_INVALID 를 보낸다")
	void stompMappingParsesLowercaseKind() {
		String captain = stand(SONG_A);
		String sessionId = "sess-" + UUID.randomUUID();
		webSocketSessionService.register(sessionId, captain);

		stompHandler.handleMessage(stompSend(sessionId, captain,
				"{\"kind\":\"journey\",\"startMusicId\":10,\"endMusicId\":20}"));
		assertThat(rideRepository.findView(captain))
				.isEqualTo(new RideViewPayload(RideViewKind.JOURNEY, 10L, 20L, null, null));

		clearInvocations(realtimeMessageService);
		stompHandler.handleMessage(stompSend(sessionId, captain, "{\"kind\":\"journey\",\"startMusicId\":10}"));

		ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
		verify(realtimeMessageService).sendToUser(eq(captain), eq(WebSocketDestination.QUEUE_ERRORS),
				eq(RealtimeMessageType.PRESENCE_ERROR), payload.capture());
		assertThat(((Map<?, ?>) payload.getValue()).get("code")).isEqualTo("RIDE_VIEW_INVALID");
		// 거부됐으니 저장은 그대로다.
		assertThat(rideRepository.findView(captain).endMusicId()).isEqualTo(20L);

		webSocketSessionService.unregister(sessionId);
	}

	private static Message<byte[]> stompSend(String sessionId, String email, String json) {
		StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
		accessor.setDestination("/app" + WebSocketDestination.APP_RIDE_VIEW);
		accessor.setSessionId(sessionId);
		accessor.setUser(new WebSocketPrincipal(email));
		accessor.setSessionAttributes(new HashMap<>()); // 핸들러가 세션 속성 맵을 요구한다. 실제 소켓은 항상 들고 온다
		accessor.setContentType(MimeTypeUtils.APPLICATION_JSON);
		accessor.setLeaveMutable(true);
		return MessageBuilder.createMessage(json.getBytes(StandardCharsets.UTF_8), accessor.getMessageHeaders());
	}

	// ── 590 · 반응 ────────────────────────────────────────

	@Test
	@DisplayName("같은 층이면 한 번 가고, 5초 쿨다운 키가 생겨 두 번째는 막힌다")
	void reactionSendsOnceThenCoolsDown() {
		String me = stand(SONG_A);
		String you = stand(SONG_C); // 멀리 떨어진 곡이지만 같은 층이다
		clearInvocations(realtimeMessageService);

		reactionService.send(me, new ReactionRequest(you, "fire"));

		verify(realtimeMessageService).sendToUser(eq(you), eq(WebSocketDestination.QUEUE_PRESENCE),
				eq(RealtimeMessageType.REACTION), any());
		Long ttl = redis.getExpire("reaction-cd:" + me + ":" + you, TimeUnit.SECONDS);
		assertThat(ttl).isBetween(1L, 5L);

		assertThatThrownBy(() -> reactionService.send(me, new ReactionRequest(you, "wave")))
				.isInstanceOf(CustomException.class)
				.extracting("errorCode").isEqualTo(RealtimeErrorCode.REACTION_COOLDOWN);
		// 반대 방향은 따로 센다.
		reactionService.send(you, new ReactionRequest(me, "wave"));
		verify(realtimeMessageService).sendToUser(eq(me), eq(WebSocketDestination.QUEUE_PRESENCE),
				eq(RealtimeMessageType.REACTION), any());
	}

	@Test
	@DisplayName("다른 층·접속만 한 사람에게는 REACTION_NOT_NEARBY, 내가 층 위에 없으면 PRESENCE_ERROR")
	void reactionRejectsOutsideMyLayer() {
		String me = stand(SONG_A);
		String otherLayer = watcher();
		musicPlayService.play(otherLayer, SONG_B, "MAP", OTHER_LAYER); // 첫 재생이라 요청한 층에 선다
		String connectedOnly = watcher();

		assertThatThrownBy(() -> reactionService.send(me, new ReactionRequest(otherLayer, "fire")))
				.extracting("errorCode").isEqualTo(RealtimeErrorCode.REACTION_NOT_NEARBY);
		assertThatThrownBy(() -> reactionService.send(me, new ReactionRequest(connectedOnly, "fire")))
				.extracting("errorCode").isEqualTo(RealtimeErrorCode.REACTION_NOT_NEARBY);
		assertThatThrownBy(() -> reactionService.send(connectedOnly, new ReactionRequest(me, "fire")))
				.extracting("errorCode").isEqualTo(RealtimeErrorCode.PRESENCE_ERROR);
		assertThat(redis.keys("reaction-cd:" + me + ":*")).isEmpty();
	}

	@Test
	@DisplayName("REST — Bearer 로 200, 형식 위반 400 INVALID_INPUT, 자기 자신 400 REACTION_SELF, 재전송 429")
	void reactionRestEndpoint() throws Exception {
		String me = stand(SONG_A);
		String you = stand(SONG_B);
		String bearer = "Bearer " + jwtTokenProvider.createAccessToken(me);

		mockMvc.perform(post("/api/realtime/reactions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"toEmail\":\"" + you + "\",\"reactionKey\":\"fire\"}"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/realtime/reactions").header("Authorization", bearer)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"toEmail\":\"" + you + "\",\"reactionKey\":\"fire\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true));

		mockMvc.perform(post("/api/realtime/reactions").header("Authorization", bearer)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"toEmail\":\"" + you + "\",\"reactionKey\":\"fire\"}"))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.error.code").value("REACTION_COOLDOWN"));

		mockMvc.perform(post("/api/realtime/reactions").header("Authorization", bearer)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"toEmail\":\"" + you + "\",\"reactionKey\":\"Fire!\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

		mockMvc.perform(post("/api/realtime/reactions").header("Authorization", bearer)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"toEmail\":\"" + me + "\",\"reactionKey\":\"fire\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("REACTION_SELF"));
	}
}
