package com.ssafy.backend.music.purge;

/**
 * 재생 불가 곡 삭제 한 실행의 결과 (S15P21A405-534).
 *
 * <p>저장하지 않고 로그로만 나간다. 삭제가 비가역이라 <b>무엇을 얼마나 지웠는지를 사후에
 * 재구성할 수 있는 유일한 수단</b>이다(spec FR-006).
 *
 * @param outcome  이번 실행이 어떻게 끝났는지
 * @param targets  시작 시점에 고른 대상 곡 수. 건너뛴 실행에서는 0 또는 상한을 넘은 실제 수
 * @param mapSample 지도 대표곡 삭제 건수
 * @param report   신고 삭제 건수
 * @param discovery 발견 기록 삭제 건수
 * @param playHistory 재생 이력 삭제 건수
 * @param playlistItem 플레이리스트 항목 삭제 건수
 * @param feedback 탐색 피드백 삭제 건수
 * @param music    곡 삭제 건수
 */
public record PurgeResult(
		Outcome outcome,
		int targets,
		int mapSample,
		int report,
		int discovery,
		int playHistory,
		int playlistItem,
		int feedback,
		int music) {

	/** 실행이 끝난 사유. 삭제가 일어난 것은 {@link #DELETED} 뿐이다. */
	public enum Outcome {
		/** 정상 삭제 */
		DELETED,
		/** 대상이 없어 할 일이 없었다 */
		NOTHING_TO_DO,
		/** 대상이 상한을 넘어 아무것도 지우지 않았다 (spec FR-005) */
		OVER_LIMIT,
		/** 다른 인스턴스가 이미 돌고 있어 건너뛰었다 (Blue-Green 전환 창) */
		LOCK_NOT_ACQUIRED
	}

	public static PurgeResult skipped(Outcome outcome, int targets) {
		return new PurgeResult(outcome, targets, 0, 0, 0, 0, 0, 0, 0);
	}

	/** 참조 기록에서 지운 행 합계. 곡 자체는 포함하지 않는다. */
	public int references() {
		return mapSample + report + discovery + playHistory + playlistItem + feedback;
	}
}
