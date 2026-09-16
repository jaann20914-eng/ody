-- music_v2 마무리 — HNSW 뒤에 돈다 (스펙 18, Jira S15P21A405-385)
--
-- 1) music 에만 있는 컬럼을 music_v2 에 같은 타입·기본값으로 추가
-- 2) music 값으로 music_v2 빈 값 채우기 (조인 키 mbid — id 는 체계가 다르다)
-- 3) music 의 나머지 인덱스 4개 복제
-- 4) VACUUM ANALYZE (CREATE INDEX 뒤 ANALYZE 누락으로 플랜이 틀어진 이력, S15P21A405-305)
--
-- 멱등하다. 두 번 돌려도 같다. finish_music_v2.sh 가 부른다.
\timing on
\set ON_ERROR_STOP on

\echo '== 1. 빠진 컬럼 추가'
DO $$
DECLARE r record;
BEGIN
  FOR r IN
    SELECT a.attname AS col,
           format_type(a.atttypid, a.atttypmod) AS coltype,
           pg_get_expr(d.adbin, d.adrelid) AS coldefault,
           a.attnotnull AS notnull
      FROM pg_attribute a
      LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
     WHERE a.attrelid = 'public.music'::regclass
       AND a.attnum > 0 AND NOT a.attisdropped
       AND NOT EXISTS (SELECT 1 FROM pg_attribute v
                        WHERE v.attrelid = 'public.music_v2'::regclass
                          AND v.attname = a.attname AND v.attnum > 0 AND NOT v.attisdropped)
  LOOP
    EXECUTE format('ALTER TABLE public.music_v2 ADD COLUMN %I %s%s%s',
                   r.col, r.coltype,
                   CASE WHEN r.coldefault IS NULL THEN '' ELSE ' DEFAULT ' || r.coldefault END,
                   CASE WHEN r.notnull THEN ' NOT NULL' ELSE '' END);
    RAISE NOTICE '추가: % %', r.col, r.coltype;
  END LOOP;
END $$;

\echo '== 2. 채울 양 (music 에는 있고 music_v2 에는 없는 값)'
SELECT count(*) FILTER (WHERE v.album IS NULL AND m.album IS NOT NULL) AS album,
       count(*) FILTER (WHERE v.release_year IS NULL AND m.release_year IS NOT NULL) AS release_year,
       count(*) FILTER (WHERE v.album_mbid IS NULL AND m.album_mbid IS NOT NULL) AS album_mbid,
       count(*) FILTER (WHERE v.bpm IS NULL AND m.bpm IS NOT NULL) AS bpm,
       count(*) FILTER (WHERE m.youtube_url IS NOT NULL) AS youtube_url,
       count(*) FILTER (WHERE m.video_id IS NOT NULL) AS video_id,
       count(*) FILTER (WHERE m.play_cnt > 0) AS play_cnt,
       count(*) FILTER (WHERE m.youtube_cnt > 0) AS youtube_cnt,
       count(*) FILTER (WHERE m.acoustic_cnt > 0) AS acoustic_cnt
FROM music_v2 v JOIN music m ON m.mbid = v.mbid;

\echo '== 3. 채우기 — 바뀌는 행만 쓴다 (HNSW 유지 비용 때문에 WHERE 가 필수)'
UPDATE music_v2 v
   SET album            = COALESCE(v.album, m.album),
       release_year     = COALESCE(v.release_year, m.release_year),
       album_mbid       = COALESCE(v.album_mbid, m.album_mbid),
       bpm              = COALESCE(v.bpm, m.bpm),
       youtube_url      = COALESCE(v.youtube_url, m.youtube_url),
       video_id         = COALESCE(v.video_id, m.video_id),
       video_checked_at = COALESCE(v.video_checked_at, m.video_checked_at),
       play_cnt         = GREATEST(v.play_cnt, m.play_cnt),
       youtube_cnt      = GREATEST(v.youtube_cnt, m.youtube_cnt),
       acoustic_cnt     = GREATEST(COALESCE(v.acoustic_cnt, 0), COALESCE(m.acoustic_cnt, 0))
  FROM music m
 WHERE m.mbid = v.mbid
   AND ((v.album IS NULL AND m.album IS NOT NULL)
     OR (v.release_year IS NULL AND m.release_year IS NOT NULL)
     OR (v.album_mbid IS NULL AND m.album_mbid IS NOT NULL)
     OR (v.bpm IS NULL AND m.bpm IS NOT NULL)
     OR (v.youtube_url IS NULL AND m.youtube_url IS NOT NULL)
     OR (v.video_id IS NULL AND m.video_id IS NOT NULL)
     OR (v.video_checked_at IS NULL AND m.video_checked_at IS NOT NULL)
     OR m.play_cnt > v.play_cnt
     OR m.youtube_cnt > v.youtube_cnt
     OR COALESCE(m.acoustic_cnt, 0) > COALESCE(v.acoustic_cnt, 0));
-- location 은 덮지 않는다. 새 번들 좌표가 정답이고 스펙 18 AC2 가 비트 일치를 요구한다.

\echo '== 4. music 의 나머지 인덱스 복제 (GiST 2개·HNSW·PK 는 이미 있다)'
CREATE INDEX IF NOT EXISTS music_v2_vec_1_to_4  ON public.music_v2 USING btree ((((location)::real[])[1:4]));
CREATE INDEX IF NOT EXISTS music_v2_pc1_4       ON public.music_v2 USING btree ((((location)::real[])[1]), (((location)::real[])[2]), (((location)::real[])[3]), (((location)::real[])[4]));
CREATE INDEX IF NOT EXISTS music_v2_title_lower ON public.music_v2 USING btree (lower((title)::text) text_pattern_ops);
CREATE INDEX IF NOT EXISTS music_v2_artist_lower ON public.music_v2 USING btree (COALESCE(lower((artist)::text), ''::text) text_pattern_ops);

\echo '== 5. ANALYZE'
VACUUM ANALYZE music_v2;
VACUUM ANALYZE music_genre_v2;
VACUUM ANALYZE map_sample_v2;

\echo '== 6. 결과'
SELECT indexname, pg_size_pretty(pg_relation_size(quote_ident(indexname)::regclass)) AS size
FROM pg_indexes WHERE tablename = 'music_v2' ORDER BY indexname;
SELECT count(*) AS rows, count(DISTINCT mbid) AS uniq,
       count(*) FILTER (WHERE video_id IS NOT NULL) AS video_id,
       count(*) FILTER (WHERE play_cnt > 0) AS played
FROM music_v2;
SELECT pg_size_pretty(pg_total_relation_size('music_v2')) AS music_v2_total,
       pg_size_pretty(pg_database_size(current_database())) AS db_total;
