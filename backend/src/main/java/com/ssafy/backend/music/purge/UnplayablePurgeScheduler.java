package com.ssafy.backend.music.purge;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 재생 불가 곡 삭제 배치의 방아쇠 (S15P21A405-534).
 *
 * <p><b>cron 을 쓴다</b> — 다른 스케줄러들은 {@code fixedDelayString} 이지만, 이 배치는 지도
 * 대표곡 재생성 <b>직전</b>에 돌아야 한다(spec FR-007). 고정 지연은 실행 시점이 기동 시각에
 * 따라 흘러가서 "직전" 을 맞출 수 없다.
 *
 * <p>주기 하한은 1일이다. 외부 판정 서비스가 재생 불가 판정을 1일만 보관하므로
 * ({@code data/videoid/lookup.py}) 그보다 짧게 돌리면 지운 곡을 다음 조회에서 다시 판정한다.
 *
 * <p>⚠️ 대표곡 재생성이 자동 주기로 바뀌기 전까지(D-Schedule) 이 cron 을 켜지 않는다. 기본값은
 * 일요일 04:00 이고 test 프로파일에서는 오지 않는 날짜로 막아 둔다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UnplayablePurgeScheduler {

	private final UnplayablePurgeService purgeService;

	/**
	 * 예외를 잡아 로그만 남긴다. 스케줄러를 죽이지 않는다 — 한 번 실패해도 다음 주기에 다시
	 * 온다(기존 {@code PresenceCleanupScheduler} 와 같은 방식).
	 */
	@Scheduled(cron = "${ody.purge.unplayable.cron}", zone = "${ody.purge.unplayable.zone}")
	public void run() {
		try {
			purgeService.purge();
		} catch (Exception e) {
			log.warn("[Purge] 실행 실패 — 다음 주기에 다시 시도한다", e);
		}
	}
}
