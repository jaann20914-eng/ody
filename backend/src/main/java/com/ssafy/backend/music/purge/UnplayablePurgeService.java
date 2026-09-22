package com.ssafy.backend.music.purge;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.backend.music.mapper.UnplayablePurgeMapper;
import com.ssafy.backend.music.purge.PurgeResult.Outcome;

import lombok.extern.slf4j.Slf4j;

/**
 * 재생 불가 곡과 그 참조 기록을 지운다 (S15P21A405-534).
 *
 * <p>대상은 {@code music.is_unplayable = true} 인 곡뿐이다. <b>미조회 곡은 대상이 아니다</b> —
 * 약 464만 곡이 그 상태이고 "아직 묻지 않았다" 는 뜻이지 재생할 수 없다는 뜻이 아니다.
 *
 * <p>삭제는 되돌릴 수 없다. 그래서 세 가지 장치를 둔다.
 * <ol>
 *   <li>실행권 락 — Blue-Green 전환 창에서 두 슬롯이 동시에 지우는 것을 막는다</li>
 *   <li>대상 규모 상한 — 넘으면 <b>아무것도 지우지 않고</b> 멈춘다</li>
 *   <li>실행 요약 로그 — 무엇을 얼마나 지웠는지 사후에 재구성할 유일한 수단이다</li>
 * </ol>
 *
 * <p>대표곡 재생성은 하지 않는다. 그 스크립트가 이미 재생 불가 곡을 표본에서 배제하고
 * ({@code data/ingest/build_map_layer.sql}) psql 전용 문법이라 앱에서 호출할 수 없다.
 * 이 배치는 재생성 <b>직전</b>에 돌도록 일정을 맞춘다(spec FR-007).
 */
@Slf4j
@Service
public class UnplayablePurgeService {

	private final UnplayablePurgeMapper mapper;
	private final int maxTargets;

	public UnplayablePurgeService(UnplayablePurgeMapper mapper,
			@Value("${ody.purge.unplayable.max-targets}") int maxTargets) {
		this.mapper = mapper;
		this.maxTargets = maxTargets;
	}

	/**
	 * 한 번 실행한다.
	 *
	 * <p>실행 전체가 한 트랜잭션이다(spec FR-004) — 참조 기록만 지워지고 곡이 남거나, 그
	 * 반대가 되는 상태를 만들지 않는다. 락도 이 트랜잭션에 묶여 커밋·롤백에 자동 해제된다.
	 *
	 * @return 무엇을 얼마나 지웠는지. 삭제가 일어난 것은 {@link Outcome#DELETED} 뿐이다
	 */
	@Transactional
	public PurgeResult purge() {
		if (!mapper.tryLock()) {
			// 다른 슬롯이 이미 돌고 있다. 재시도하지 않는다 — 다음 주기에 어차피 다시 온다.
			log.info("[Purge] 건너뜀 — 다른 인스턴스가 실행 중");
			return PurgeResult.skipped(Outcome.LOCK_NOT_ACQUIRED, 0);
		}

		int targets = mapper.countTargets();
		if (targets == 0) {
			log.info("[Purge] 대상 없음");
			return PurgeResult.skipped(Outcome.NOTHING_TO_DO, 0);
		}
		if (targets > maxTargets) {
			// 판정을 채우는 별도 작업이 대량으로 돌면 여기 걸린다. 사람이 확인할 일이다.
			log.warn("[Purge] 중단 — 대상 {}곡이 상한 {}곡을 넘었다. 아무것도 지우지 않았다",
					targets, maxTargets);
			return PurgeResult.skipped(Outcome.OVER_LIMIT, targets);
		}

		// 자식부터 지우고 music 을 마지막에. 지금은 FK 가 없어 순서가 강제되지 않지만,
		// FK 가 music 으로 정리되면 이 순서만 성립한다.
		// 지역 변수로 풀어 쓴다 — 생성자 인자에 몰아넣으면 순서가 인자 평가 규칙에 숨는다.
		int mapSample = mapper.deleteMapSample();
		int report = mapper.deleteMusicReport();
		int discovery = mapper.deleteMusicDiscovery();
		int playHistory = mapper.deletePlayHistory();
		int playlistItem = mapper.deletePlaylistItem();
		int feedback = mapper.deleteExploreFeedback();
		int music = mapper.deleteMusic();

		PurgeResult result = new PurgeResult(Outcome.DELETED, targets,
				mapSample, report, discovery, playHistory, playlistItem, feedback, music);

		log.info("[Purge] 완료 — 대상 {}곡 · 곡 {} · 참조 {} (대표곡 {} · 신고 {} · 발견 {} · 재생이력 {} · 플리항목 {} · 피드백 {})",
				result.targets(), result.music(), result.references(),
				result.mapSample(), result.report(), result.discovery(),
				result.playHistory(), result.playlistItem(), result.feedback());
		return result;
	}
}
