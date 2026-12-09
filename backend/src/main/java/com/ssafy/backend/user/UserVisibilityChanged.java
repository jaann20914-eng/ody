package com.ssafy.backend.user;

/**
 * 공개 설정이 바뀌었다.
 *
 * 사용자 모듈은 실시간 모듈(realtime 프로필에서만 뜬다)을 모르므로, 바뀐 사실만 알리고
 * 따라가기 정리 같은 뒷일은 받는 쪽이 맡는다.
 *
 * @param email 바꾼 사람
 * @param isPublic 바뀐 값
 */
public record UserVisibilityChanged(String email, boolean isPublic) {
}
