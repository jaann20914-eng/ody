package com.ssafy.backend.security;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

public final class RefreshTokenCookie {

	private static final String COOKIE_NAME = "refreshToken";
	private static final String COOKIE_PATH = "/api/auth";

	private RefreshTokenCookie() {
	}

	public static String issue(String refreshToken, long maxAgeMillis) {
		return build(refreshToken, Duration.ofMillis(maxAgeMillis));
	}

	public static String clear() {
		return build("", Duration.ZERO);
	}

	private static String build(String value, Duration maxAge) {
		return ResponseCookie.from(COOKIE_NAME, value)
				.httpOnly(true)
				.secure(true)
				// SameSite=None: 로컬 개발(http://localhost:3000)은 배포 백엔드와 cross-site 라
				// Lax 면 브라우저가 쿠키를 안 실어 /api/auth/reissue 가 조용히 실패한다 [S15P21A405-471].
				// Secure 가 함께 있어야 브라우저가 받아준다. localhost 는 secure context 라 http 여도 된다.
				.sameSite("None")
				.path(COOKIE_PATH)
				.maxAge(maxAge)
				.build()
				.toString();
	}
}
