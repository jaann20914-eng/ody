package com.ssafy.backend.music.mapper;

/**
 * 재생 불가 곡과 그 참조 기록 삭제 (S15P21A405-534).
 *
 * <p>모든 삭제문의 대상 조건은 {@code music.is_unplayable} 하나다. {@code video_id} 는 보지
 * 않는다 — 판정의 정본이 그 플래그로 옮겨갔고(S15P21A405-454), 전환 전 행에는 {@code 'none'}
 * 이 남아 있어 조건을 두 벌로 두면 어긋난다.
 *
 * <p><b>삭제 순서는 서비스가 책임진다.</b> {@code music} 을 참조하는 외래키가 운영에 하나도
 * 없어서(FK 6개가 전부 구 테이블 {@code music_v1} 을 가리킨다) DB 가 순서를 강제하지도, 연쇄
 * 삭제하지도 않는다.
 */
public interface UnplayablePurgeMapper {

	/**
	 * 이 배치의 실행권을 잡는다. 못 잡으면 다른 인스턴스가 돌고 있는 것이다.
	 *
	 * <p>Blue-Green 배포는 새 컨테이너를 띄우고 health check 를 통과한 뒤 nginx 를 전환하므로
	 * 그 창에서 두 슬롯이 동시에 살아 있다(backend/deploy.sh). 스케줄러는 인스턴스마다 뜨기
	 * 때문에 애플리케이션 락으로는 막을 수 없다.
	 */
	boolean tryLock();

	/** 삭제 대상 곡 수. 상한 검사에 쓴다 — 세기 전에는 아무것도 지우지 않는다. */
	int countTargets();

	int deleteMapSample();

	int deleteMusicReport();

	int deleteMusicDiscovery();

	int deletePlayHistory();

	int deletePlaylistItem();

	int deleteExploreFeedback();

	/** 곡 자체. 참조 기록을 모두 지운 뒤 마지막에 호출한다. */
	int deleteMusic();
}
