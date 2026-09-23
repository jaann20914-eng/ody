-- 플레이리스트 삭제 500 — playlist_item FK 에 ON DELETE CASCADE [S15P21A405-629]
-- 이미 playlist·playlist_item 테이블이 있는 DB 에 실행한다. 트랜잭션 안에서 실행해도 된다. 다시 실행해도 안전하다.
--
-- 왜: PlaylistService.delete 는 "곡 매핑은 FK ON DELETE CASCADE 로 함께 삭제" 를 전제로 playlist 행만 지운다.
--   그런데 운영 FK fk_playlist_item_playlist 는 CASCADE 가 없어(NO ACTION) 곡이 든 플레이리스트 삭제가
--   전부 FK 위반 → 500 이었다 (2026-09-23 재현). 같은 모양의 playlist_like FK 는 이미 CASCADE 다.
--   코드가 뜻한 설계에 DB 를 맞춘다 — 곡(music) 자체는 지우지 않는다, 매핑 행만 지운다.
--
-- 확인: SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'fk_playlist_item_playlist';
--       → ... REFERENCES playlist(id) ON DELETE CASCADE
-- 롤백: 같은 두 줄에서 ON DELETE CASCADE 를 빼고 다시 만든다 (그러면 곡이 든 플리 삭제가 다시 500).

ALTER TABLE public.playlist_item DROP CONSTRAINT IF EXISTS fk_playlist_item_playlist;
ALTER TABLE public.playlist_item
    ADD CONSTRAINT fk_playlist_item_playlist FOREIGN KEY (playlist_id)
        REFERENCES public.playlist(id) ON DELETE CASCADE;
