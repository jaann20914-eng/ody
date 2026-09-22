# Phase 1 — 검증 절차

**Date**: 2026-09-22 | **Branch**: `backend/feat/S15P21A405-534-unplayable-purge-batch`

## 전제

- JDK 17, `backend/` 에서 Gradle 래퍼
- **DB 불필요** — 자동 검증은 전부 mock 과 `BoundSql` 검사다
- 운영 리허설은 별도 절에 있고 사람이 실행한다

## 1. 자동 검증 (완료 조건)

```bash
cd backend && ./gradlew test
```

| 무엇 | 기대 |
| --- | --- |
| 대상이 상한 이하 | 7개 표 삭제가 순서대로 호출된다 |
| **대상이 상한 초과** | **삭제 매퍼가 한 번도 호출되지 않는다.** 경고 로그만 남는다 |
| **락 미획득** | 대상 조회·삭제 전부 미호출. 조기 종료 |
| 대상 0건 | 오류 없이 끝나고 결과가 전부 0 |
| 결과 집계 | 표별 반환값이 결과 객체에 그대로 담긴다 |
| 삭제 조건 | 7개 삭제문 전부에 `is_unplayable` 조건이 있다 |
| 미조회 곡 보호 | 삭제문에 `video_id` 기반 조건이 **없다** (정본은 플래그다) |

매퍼 SQL 검사는 `MusicSearchMapperVideoIdFilterTests` 방식을 쓴다 — MyBatis `Configuration` 에서 `BoundSql` 을 꺼내 문자열을 본다. DB 를 띄우지 않는다.

## 2. 빌드

```bash
cd backend && ./gradlew build
```

## 3. 운영 리허설 (스케줄 켜기 전 필수)

**주기를 아주 길게 설정해 자동 실행을 막은 상태에서** 수동으로 한 번 돌린다.

### 3-1. 사전 계측

```sql
SELECT count(*) FILTER (WHERE is_unplayable) AS target,
       (SELECT count(*) FROM map_sample s JOIN music m ON m.id = s.music_id WHERE m.is_unplayable) AS map_hit,
       (SELECT count(*) FROM music_report r JOIN music m ON m.id = r.music_id WHERE m.is_unplayable) AS report_hit,
       (SELECT count(*) FROM play_history h JOIN music m ON m.id = h.music_id WHERE m.is_unplayable) AS history_hit,
       (SELECT count(*) FROM music_discovery d JOIN music m ON m.id = d.music_id WHERE m.is_unplayable) AS discovery_hit
FROM music;
```

2026-09-22 기준 기대값: `700 | 117 | 12 | 8 | 7`

### 3-2. 실행 후 확인

로그 요약의 표별 건수가 3-1 의 수치와 **일치해야 한다.** 그리고:

```sql
-- 끊긴 참조가 0건이어야 한다 (표마다)
SELECT count(*) FROM map_sample s WHERE NOT EXISTS (SELECT 1 FROM music m WHERE m.id = s.music_id);
SELECT count(*) FROM music_report r WHERE NOT EXISTS (SELECT 1 FROM music m WHERE m.id = r.music_id);
SELECT count(*) FROM play_history h WHERE NOT EXISTS (SELECT 1 FROM music m WHERE m.id = h.music_id);
SELECT count(*) FROM music_discovery d WHERE NOT EXISTS (SELECT 1 FROM music m WHERE m.id = d.music_id);
SELECT count(*) FROM playlist_item p WHERE NOT EXISTS (SELECT 1 FROM music m WHERE m.id = p.music_id);

-- 대상이 사라졌어야 한다
SELECT count(*) FROM music WHERE is_unplayable;   -- 0
```

### 3-3. 대표곡 재생성

삭제 직후 재생성을 돌려 빈 자리를 메운다.

```bash
docker cp build_map_layer.sql ody-postgres:/tmp/
docker exec ody-postgres bash -lc 'psql -X -v ON_ERROR_STOP=1 -U $POSTGRES_USER -d $POSTGRES_DB -f /tmp/build_map_layer.sql'
```

스크립트 끝의 검증 질의가 `orphan_rows` · `unplayable_rows` · `over_kmax_cells` 를 내놓는다. **셋 다 0** 이어야 한다.

> 운영 쓰기는 사람이 직접 실행한다. 읽기 전용 훅이 에이전트의 쓰기 명령을 막는다.

## 4. 중복 실행 가드 확인

Blue-Green 전환 창에서 두 슬롯이 동시에 살아 있으므로, **요약 로그가 한 번만 남는지** 본다. 두 벌 남으면 락이 동작하지 않는 것이다.

배포 직후 로그에서 확인한다.

```bash
docker logs backend-green --since 10m 2>&1 | grep -c '\[Purge\]'
docker logs backend-blue  --since 10m 2>&1 | grep -c '\[Purge\]'
```

한쪽만 요약을 남기고 다른 쪽은 락 미획득 로그를 남기면 정상이다.

## 5. 스케줄 켜기 전 최종 점검

- [ ] **D-Gone 합의 완료** — 삭제된 곡을 참조할 때의 프론트 동작이 정해졌다
- [ ] **D-Schedule 완료** — 대표곡 재생성 주기가 정해졌고 배치 시각을 그 앞에 붙였다
- [ ] 3절 리허설에서 표별 건수가 사전 계측과 일치했다
- [ ] 끊긴 참조 0건 확인
- [ ] 4절에서 요약 로그가 한 번만 남는 것 확인

## 되돌리기

**삭제된 곡은 코드 롤백으로 돌아오지 않는다.** 스케줄을 끄면(주기 설정을 아주 길게) 더 지워지지 않을 뿐이다. 복구는 카탈로그 재적재뿐이며, 이 대가는 명세 "알려진 한계"에 적혀 있다.
