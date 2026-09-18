package com.ssafy.backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * refresh 쿠키 속성 회귀 테스트 [S15P21A405-471].
 *
 * SameSite=None 이 Lax 로 돌아가면 크로스 오리진(로컬 개발 → 배포 백엔드)에서 토큰 재발급이
 * 조용히 깨진다. 응답은 200 이고 쿠키만 안 실려서 테스트 없이는 알아채기 어렵다.
 */
class RefreshTokenCookieTests {

	@Test
	void 발급_쿠키는_크로스오리진에서_실리는_속성을_갖는다() {
		String cookie = RefreshTokenCookie.issue("token-value", 1_209_600_000L);

		assertThat(cookie)
				.contains("refreshToken=token-value")
				.contains("SameSite=None")
				.contains("Secure")
				.contains("HttpOnly")
				.contains("Path=/api/auth")
				.contains("Max-Age=1209600");
	}

	@Test
	void 삭제_쿠키도_같은_속성이어야_브라우저가_지운다() {
		String cookie = RefreshTokenCookie.clear();

		assertThat(cookie)
				.contains("SameSite=None")
				.contains("Secure")
				.contains("HttpOnly")
				.contains("Path=/api/auth")
				.contains("Max-Age=0");
	}
}
