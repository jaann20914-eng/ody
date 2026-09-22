package com.ssafy.backend.music.purge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.ssafy.backend.music.mapper.UnplayablePurgeMapper;
import com.ssafy.backend.music.purge.PurgeResult.Outcome;

/**
 * 삭제 배치의 안전장치 (S15P21A405-534).
 *
 * <p>이 테스트가 지키는 것은 "지워야 할 것을 지우는가" 가 아니라 <b>"지우면 안 될 때 지우지
 * 않는가"</b> 다. 삭제가 비가역이라 그쪽이 훨씬 비싸다.
 */
class UnplayablePurgeServiceTests {

	private static final int MAX = 10_000;

	private final UnplayablePurgeMapper mapper = mock(UnplayablePurgeMapper.class);
	private final UnplayablePurgeService service = new UnplayablePurgeService(mapper, MAX);

	/** 다른 슬롯이 돌고 있으면 대상 조회조차 하지 않는다 — Blue-Green 전환 창 보호. */
	@Test
	void skips_withoutTouchingAnything_whenLockNotAcquired() {
		when(mapper.tryLock()).thenReturn(false);

		PurgeResult result = service.purge();

		assertEquals(Outcome.LOCK_NOT_ACQUIRED, result.outcome());
		verify(mapper).tryLock();
		verifyNoMoreInteractions(mapper);
	}

	/**
	 * 상한 초과면 <b>아무것도 지우지 않는다</b> (spec FR-005 · SC-006).
	 *
	 * <p>판정을 채우는 별도 작업이 대량으로 돌면 한 실행의 대상이 갑자기 커진다. 되돌릴 수
	 * 없으니 사람이 확인할 때까지 멈춘다.
	 */
	@Test
	void deletesNothing_whenTargetsOverLimit() {
		when(mapper.tryLock()).thenReturn(true);
		when(mapper.countTargets()).thenReturn(MAX + 1);

		PurgeResult result = service.purge();

		assertEquals(Outcome.OVER_LIMIT, result.outcome());
		assertEquals(MAX + 1, result.targets());
		assertEquals(0, result.music());
		assertEquals(0, result.references());
		verify(mapper).tryLock();
		verify(mapper).countTargets();
		verifyNoMoreInteractions(mapper); // 삭제 매퍼는 단 하나도 호출되지 않았다
	}

	/** 상한과 같은 수는 통과한다 — 경계에서 멈추지 않는다. */
	@Test
	void deletes_whenTargetsEqualLimit() {
		when(mapper.tryLock()).thenReturn(true);
		when(mapper.countTargets()).thenReturn(MAX);
		when(mapper.deleteMusic()).thenReturn(MAX);

		assertEquals(Outcome.DELETED, service.purge().outcome());
	}

	@Test
	void doesNothing_whenNoTargets() {
		when(mapper.tryLock()).thenReturn(true);
		when(mapper.countTargets()).thenReturn(0);

		PurgeResult result = service.purge();

		assertEquals(Outcome.NOTHING_TO_DO, result.outcome());
		verify(mapper).tryLock();
		verify(mapper).countTargets();
		verifyNoMoreInteractions(mapper);
	}

	/**
	 * 자식 기록을 먼저, {@code music} 을 마지막에 지운다.
	 *
	 * <p>지금은 {@code music} 을 참조하는 FK 가 0개라 순서가 DB 로 강제되지 않는다. FK 가
	 * {@code music} 으로 정리되면 이 순서만 성립하므로 지금부터 고정한다.
	 */
	@Test
	void deletesChildrenBeforeMusic() {
		when(mapper.tryLock()).thenReturn(true);
		when(mapper.countTargets()).thenReturn(700);

		service.purge();

		InOrder order = inOrder(mapper);
		order.verify(mapper).deleteMapSample();
		order.verify(mapper).deleteMusicReport();
		order.verify(mapper).deleteMusicDiscovery();
		order.verify(mapper).deletePlayHistory();
		order.verify(mapper).deletePlaylistItem();
		order.verify(mapper).deleteExploreFeedback();
		order.verify(mapper).deleteMusic();
	}

	/** 표별 삭제 건수가 결과에 그대로 담긴다 — 로그가 유일한 사후 확인 수단이다(FR-006). */
	@Test
	void collectsPerTableCounts() {
		when(mapper.tryLock()).thenReturn(true);
		when(mapper.countTargets()).thenReturn(700);
		when(mapper.deleteMapSample()).thenReturn(117);
		when(mapper.deleteMusicReport()).thenReturn(12);
		when(mapper.deleteMusicDiscovery()).thenReturn(7);
		when(mapper.deletePlayHistory()).thenReturn(8);
		when(mapper.deletePlaylistItem()).thenReturn(0);
		when(mapper.deleteExploreFeedback()).thenReturn(0);
		when(mapper.deleteMusic()).thenReturn(700);

		PurgeResult result = service.purge();

		assertEquals(Outcome.DELETED, result.outcome());
		assertEquals(700, result.targets());
		assertEquals(117, result.mapSample());
		assertEquals(12, result.report());
		assertEquals(7, result.discovery());
		assertEquals(8, result.playHistory());
		assertEquals(0, result.playlistItem());
		assertEquals(0, result.feedback());
		assertEquals(700, result.music());
		assertEquals(144, result.references()); // 2026-09-22 운영 실측 합계
	}
}
