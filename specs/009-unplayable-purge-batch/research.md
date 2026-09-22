# Phase 0 — 조사

**Date**: 2026-09-22 | **Branch**: `backend/feat/S15P21A405-534-unplayable-purge-batch`

명세에 `NEEDS CLARIFICATION` 은 없다. 이 문서는 **계획을 바꾼 실측 네 가지**와 기각한 대안을 남긴다.

## 1. Blue-Green 배포 중 두 슬롯이 동시에 산다 — 중복 실행 가드가 필수

`backend/deploy.sh` 를 읽었다. 순서가 이렇다.

```
새 컨테이너 기동 → health check → nginx 설정 교체 → nginx reload → 구 슬롯 정리
```

`docker rm -f "$TARGET_CONTAINER"` 는 **실패 시 롤백 경로**(103·165·196행)에만 있고, 정상 경로에서는 nginx 전환(205행)까지 두 컨테이너가 다 살아 있다. 컨테이너 이름이 `backend-blue` / `backend-green` 둘이다.

`@Scheduled` 는 인스턴스마다 뜨므로 **그 창에서 배치가 두 번 실행될 수 있다.** 비가역 삭제라 그냥 둘 수 없다.

**결정: Postgres advisory lock — `pg_try_advisory_xact_lock`.**
**근거**: 두 인스턴스가 같은 DB 를 보므로 락은 DB 에 있어야 한다.
**세션 락(`pg_try_advisory_lock`)을 쓰지 않은 이유** (구현 중 정정): 세션 락은 커넥션이 풀로 반납돼도 해제되지 않는다. 풀 커넥션이 오래 살기 때문에 한 번 잡은 락이 다음 실행들을 영구히 막는다 — 정확히 "배치가 조용히 멈춘다" 는 사고다. 이 배치는 실행 전체가 한 트랜잭션이므로 `xact` 락의 수명이 트랜잭션과 일치하고 커밋·롤백에 자동 해제된다.
**기각한 대안**
- 애플리케이션 락(`synchronized`, `AtomicBoolean`) — 인스턴스 안에서만 유효해 이 문제를 못 막는다
- 락 테이블 직접 만들기 — 만료·정리 책임이 새로 생긴다. advisory lock 이 그걸 공짜로 준다
- 리더 선출(Redis 등) — 주 1회 배치에 과하다. Redis 는 이미 있지만 TTL 기반 락은 시계 문제를 들여온다
- 가드 없이 두기 — 두 트랜잭션이 같은 행을 지우려 대기하다 한쪽이 0건을 만나 데이터는 무해하다. 하지만 **상한 검사가 각자 돌고 로그가 두 벌 남아 "몇 건 지웠나"를 신뢰할 수 없다.** 관측 가능성(FR-006)이 깨진다

## 2. `is_unplayable` 에 인덱스가 없다 — 그래도 DDL 을 만들지 않는다

운영 `music` 의 인덱스 10개를 전부 확인했다. `is_unplayable` 을 쓰는 것은 **없다**.

```
music_v2_pkey · music_v2_title_lower · music_v2_artist_lower
music_l1_gist · music_l2_gist · music_v2_l1_gist · music_v2_l2_gist
music_v2_location_hnsw_idx · music_v2_pc1_4 · music_v2_vec_1_to_4
```

그래서 대상 선별(`WHERE is_unplayable`)은 전수 스캔이다.

**결정: 인덱스를 만들지 않는다.**
**근거**: 464만 행 전수 스캔이 약 95ms 로 이미 측정돼 있다. 주 1회 배치에 그 비용은 무의미하다. 반대로 인덱스를 붙이면 **판정 기록 경로(실시간 조회)에 쓰기 비용이 상시로 붙는다** — 그쪽이 사용자 응답 경로다.
**다시 볼 조건**: 대상 규모가 크게 늘어 상한을 올릴 때 같이 잰다.

## 3. 스케줄러는 집 규칙이 이미 있다

`realtime/scheduler/PresenceCleanupScheduler` 를 읽고 패턴을 맞췄다.

| 항목 | 기존 방식 |
| --- | --- |
| 스케줄링 활성화 | `realtime/config/RealtimeTaskConfig` 의 `@EnableScheduling` — **이미 켜져 있다** |
| 주기 | `@Scheduled(fixedDelayString = "${realtime.presence.sweep-interval-ms:5000}")` — 설정 키 + 기본값 |
| 구조 | 스케줄러와 서비스를 분리 (`PresenceCleanupScheduler` → `PresenceService`) |
| 실패 처리 | 반복문 안·바깥 모두 try/catch, `log.warn` 후 계속. 스케줄러를 죽이지 않는다 |
| 지표 | 로그만. 주석에 "지표는 후속" |
| 프로파일 | `@Profile("realtime")` 으로 게이트 |

**결정: 이 패턴을 그대로 쓴다.** 파일 수만 보면 스케줄러와 서비스를 합치는 쪽이 짧지만, 주변 코드와 다르게 생기는 것을 택하지 않았다.

**프로파일 게이트는 붙이지 않는다** — realtime 스케줄러가 `@Profile("realtime")` 인 것은 그 기능이 프로파일로 나뉘어 있기 때문이고, 이 배치는 항상 도는 것이 맞다. 대신 주기를 설정으로 빼서 필요하면 끌 수 있게 한다.

## 4. advisory lock 은 이 저장소에서 처음이다

`pg_try_advisory_lock` 사용처가 없다(`backend/src/main` 전수 검색 0건). 선례가 없으니 **왜 필요한지를 코드 주석에 남긴다** — Blue-Green 창이라는 맥락을 모르면 다음 사람이 "락이 왜 있지" 하고 걷어낸다.

## 5. 삭제 대상과 참조 실측 (2026-09-22)

| 표 | 삭제 대상 곡을 가리키는 행 | 표 전체 |
| --- | --- | --- |
| `map_sample` | 117 | 7,204 |
| `music_report` | 12 | (신고된 곡 31) |
| `play_history` | 8 | — |
| `music_discovery` | 7 | 32 |
| `playlist_item` | 0 | 0 |
| `explore_feedback` | 0 | 77 |
| **합계** | **144** | |

대상 곡은 **700**, `music` 전체는 4,648,531 이다.

`music` 을 참조하는 FK 는 0개이고 6개가 전부 구 테이블 `music_v1` 을 가리킨다. 삭제를 막는 것도, 연쇄 삭제도 없다 — 순서를 코드가 책임진다. 그래도 **자식 먼저** 지운다: 나중에 FK 가 `music` 으로 정리되면 그 순서만 맞는다.

## 6. 조사 중 확인했으나 범위 밖인 것

- **`music_v1` 잔재 정리** — FK 6개가 구 테이블을 가리키고 같은 id 가 다른 곡이다. 이 배치와 원인이 다르고, 정리는 BE4/DATA 영역이다
- **`bpm_fix` 73만 행** — v1 id 공간의 일회성 작업 테이블이다. `music` 과 무관해 삭제 영향이 없다
- **판정 오탐률** — 재생 불가 판정이 얼마나 정확한지 측정된 적이 없다. 이 배치는 판정을 그대로 신뢰한다(명세 Assumptions). 측정은 별건이다
