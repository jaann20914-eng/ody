package com.ssafy.backend.realtime.service.ride;

import org.springframework.context.annotation.Profile;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.stereotype.Component;

import com.ssafy.backend.realtime.dto.ride.RideEndReason;
import com.ssafy.backend.user.UserVisibilityChanged;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 인솔자가 비공개로 바꾸면 선단을 푼다.
 *
 * 예전에는 공개 설정이 DB 값만 바꿔, 이미 따라오던 사람들은 비공개가 된 인솔자의 위치와 재생을
 * 계속 받았다. 따라가기 시작 때의 확인({@link RideService#mount})만으로는 이미 탄 사람을 내리지 못한다.
 *
 * 사유는 {@link RideEndReason#CAPTAIN_ENDED} 를 쓴다 — 인솔자는 그대로 있고, 받는 쪽은
 * 다시 잇기를 시도하지 않고 바로 내려야 한다. {@code CAPTAIN_LEFT} 를 쓰면 화면이 재연결을 기다린다.
 */
@Slf4j
@Component
@Profile("realtime")
@RequiredArgsConstructor
public class RideVisibilityListener {

	private final RideService rideService;

	// 비공개 값이 DB에 저장된 뒤에 푼다. 저장 전에 풀면, 그 사이 들어온 탑승이 아직 공개로 읽어
	// 재확인(RideService#mount)을 통과해 버린다. 트랜잭션 밖에서 발행돼도 실행되게 fallback 을 켠다.
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	public void onVisibilityChanged(UserVisibilityChanged event) {
		if (event.isPublic()) {
			return; // 공개로 바뀐 것은 따라가기에 영향이 없다
		}
		// 따라오던 사람이 없으면 스크립트가 빈 결과를 돌려주고 끝난다. 던지지 않는다.
		var result = rideService.disband(event.email(), RideEndReason.CAPTAIN_ENDED);
		if (result.hadRiders()) {
			log.info("[Ride] 인솔자 비공개 전환 — 선단 해체 인원={}", result.riders().size());
		}
	}
}
