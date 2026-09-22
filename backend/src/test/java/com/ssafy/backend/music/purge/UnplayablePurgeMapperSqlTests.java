package com.ssafy.backend.music.purge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.List;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 삭제문의 대상 조건 검사 (S15P21A405-534).
 *
 * <p>DB 를 띄우지 않고 MyBatis 가 만든 최종 SQL 문자열만 본다({@code MusicSearchMapperVideoIdFilterTests}
 * 와 같은 방식). <b>이 기능에서 가장 위험한 지점이 여기다</b> — 삭제문 하나에서 조건이 빠지면
 * 그 표가 통째로 비고, {@code music} 쪽에서 빠지면 464만 곡이 대상이 된다. 서비스 단위
 * 테스트는 매퍼를 mock 으로 두므로 이 누락을 잡지 못한다.
 */
class UnplayablePurgeMapperSqlTests {

	private static final String NS = "com.ssafy.backend.music.mapper.UnplayablePurgeMapper";

	/** 삭제문 7개 전부. 하나라도 빠뜨리면 검사에서 새므로 목록을 여기 고정한다. */
	private static final List<String> DELETE_IDS = List.of(
			"deleteMapSample", "deleteMusicReport", "deleteMusicDiscovery",
			"deletePlayHistory", "deletePlaylistItem", "deleteExploreFeedback", "deleteMusic");

	private static Configuration configuration;

	@BeforeAll
	static void parseMapperXml() throws Exception {
		configuration = new Configuration();
		String path = "mapper/music/UnplayablePurgeMapper.xml";
		try (InputStream in = Resources.getResourceAsStream(path)) {
			new XMLMapperBuilder(in, configuration, path, configuration.getSqlFragments()).parse();
		}
	}

	private static String sql(String id) {
		return configuration.getMappedStatement(NS + "." + id)
				.getBoundSql(null).getSql().replaceAll("\\s+", " ");
	}

	/**
	 * 삭제문 전부에 {@code is_unplayable} 조건이 있어야 한다 (spec FR-002 · SC-002).
	 *
	 * <p>이것이 미조회 곡 약 464만 곡을 지키는 유일한 장치다.
	 */
	@Test
	void everyDeleteFiltersByUnplayableFlag() {
		for (String id : DELETE_IDS) {
			String sql = sql(id);
			assertTrue(sql.contains("is_unplayable"),
					id + " 에 is_unplayable 조건이 없다 — 미조회 곡까지 지워진다: " + sql);
		}
	}

	/**
	 * 삭제 조건에 {@code video_id} 를 쓰지 않는다.
	 *
	 * <p>판정의 정본이 플래그로 옮겨갔고(S15P21A405-454) 전환 전 행에는 {@code 'none'} 이
	 * 남아 있다. 조건을 두 벌로 두면 둘이 어긋나는 순간 대상 집합이 달라진다.
	 */
	@Test
	void noDeleteDependsOnVideoId() {
		for (String id : DELETE_IDS) {
			String sql = sql(id);
			assertFalse(sql.contains("video_id"),
					id + " 이 video_id 를 보고 있다 — 판정의 정본은 is_unplayable 이다: " + sql);
		}
	}

	/** {@code music} 삭제는 조건이 빠지면 카탈로그가 사라진다. 조건이 붙어 있는지 따로 못박는다. */
	@Test
	void musicDeleteIsScopedToUnplayable() {
		String sql = sql("deleteMusic");

		assertTrue(sql.matches("(?i).*DELETE FROM music WHERE is_unplayable.*"),
				"deleteMusic 이 예상 형태가 아니다: " + sql);
	}

	/**
	 * 탐색 피드백은 곡을 가리키는 칼럼이 넷이다. 넷 다 봐야 한다 — 일부만 처리하면
	 * {@code NOT NULL} 인 칼럼이 끊긴 참조로 남는다.
	 */
	@Test
	void exploreFeedbackChecksAllFourMusicColumns() {
		String sql = sql("deleteExploreFeedback");

		for (String column : List.of("music_id", "anchor_music_id", "target_music_id", "prev_music_id")) {
			assertTrue(sql.contains(column),
					"deleteExploreFeedback 이 " + column + " 을 보지 않는다: " + sql);
		}
	}

	/** 락은 트랜잭션 수명에 묶인 xact 변형이어야 한다 — 세션 락은 풀 커넥션에 남아 배치를 영구 정지시킨다. */
	@Test
	void lockIsTransactionScoped() {
		String sql = sql("tryLock");

		assertTrue(sql.contains("pg_try_advisory_xact_lock"),
				"tryLock 이 xact 락이 아니다 — 세션 락은 커넥션 풀에서 해제되지 않는다: " + sql);
	}
}
