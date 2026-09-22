# Implementation Plan: 재생 불가 곡 정기 삭제

**Branch**: `backend/feat/S15P21A405-534-unplayable-purge-batch` | **Date**: 2026-09-22 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/009-unplayable-purge-batch/spec.md`

## Summary

재생 불가로 판정된 곡(`music.is_unplayable = true`)과 그 곡을 가리키는 기록 여섯 종류를 주기적으로 삭제한다. 대상 규모가 상한을 넘으면 아무것도 지우지 않고 멈춘다. 대표곡 재생성은 직접 하지 않고 그 **직전에** 돌도록 일정을 맞춘다.

**설계를 좌우하는 실측 두 가지**

- **Blue-Green 배포 중 두 슬롯이 동시에 살아 있다.** `deploy.sh` 가 새 컨테이너를 띄우고 health check 를 통과한 뒤 nginx 를 전환하므로, 그 창에서 `@Scheduled` 가 두 인스턴스에서 각각 뜬다. 비가역 삭제라 **중복 실행 가드가 필수**다.
- **`is_unplayable` 에 인덱스가 없다**(`music` 인덱스 10개 중 없음). 대상 선별은 전수 스캔이지만 464만 행 스캔이 약 95ms 로 측정돼 있어 주 1회 배치에는 인덱스가 필요 없다. **DDL 없이 간다.**

## Technical Context

**Language/Version**: Java 17 (`sourceCompatibility = '17'`)

**Primary Dependencies**: Spring Boot 4.1.1, MyBatis 4.1.0. 스케줄링은 이미 켜져 있다(`realtime/config/RealtimeTaskConfig` 의 `@EnableScheduling`) — 새로 붙일 것이 없다

**Storage**: PostgreSQL. `music` 과 이를 가리키는 6개 표. **스키마 변경·DDL 없음**

**Testing**: JUnit 5 + Mockito + AssertJ. 매퍼 SQL 은 MyBatis `Configuration` 에서 `BoundSql` 을 꺼내 검사하는 기존 방식을 쓴다(`MusicSearchMapperVideoIdFilterTests` 선례)

**Target Platform**: Linux 서버(Docker) 위 Spring Boot. **Blue-Green 2슬롯**

**Project Type**: 웹 서비스 (`backend/` + `frontend/`)

**Performance Goals**: 주 1회 실행. 현재 규모(대상 700곡 · 참조 144행)에서 한 자릿수 초 안에 끝나야 한다

**Constraints**:
- 중복 실행 금지 (Blue-Green 창)
- 대상 규모 상한 초과 시 삭제 0건
- 실행 주기 하한 1일 (외부 판정 보관 기간)
- 대표곡 재생성 직전 실행

**Scale/Scope**: 변경 파일 5개 + 테스트 2개. 마이그레이션·프론트 변경 없음

## Constitution Check

*GATE: Phase 0 전 통과 필요. Phase 1 설계 후 재확인 — 재확인 결과 동일.*

| 원칙 | 판정 | 근거 |
| --- | --- | --- |
| I. 명세 우선 | 통과 | spec + clarify(3문항) 완료. 체크리스트 16/16 |
| II. 계약 우선 | 통과 | 이 배치는 API 계약을 바꾸지 않는다. 다만 삭제가 응답에 드러나는 지점을 [contracts/deleted-song-visibility.md](./contracts/deleted-song-visibility.md) 에 적었고, **D-Gone 합의를 가동 선행 조건**으로 못박았다 |
| III. 완료 전 검증 | 통과 예정 | 아래 검증 계획. `./gradlew test`·`build` 통과가 완료 조건 |
| **IV. 데이터 재현성** | **마찰 — Complexity Tracking 기록** | 하드 삭제는 계보를 없앤다. 아래 참고 |
| VIII. 관측 가능성 | 통과 | 아래 "확인할 지표" |
| IX. 암묵적 가정 금지 | 통과 | 모든 수치가 2026-09-22 운영 실측이다. 추정값을 요구사항에 넣지 않았다 |
| **X. 아키텍처 경계** | **마찰 — Complexity Tracking 기록** | `data/ingest/` · 스케줄러를 BE2 가 직접 고친다. 아래 참고 |

**확인할 지표** (원칙 VIII):

| 무엇 | 어떻게 확인하나 |
| --- | --- |
| 실행됐는가 | 실행마다 남는 요약 로그 (대상 곡 수 + 표별 건수) |
| 중복 실행을 막았는가 | 락 미획득 시 남는 로그. Blue-Green 전환 창에 두 슬롯 중 하나만 요약 로그를 남긴다 |
| 상한에 걸렸는가 | 초과 시 경고 로그 + 삭제 0건 |
| 실제로 줄었는가 | `SELECT count(*) FROM music WHERE is_unplayable` 이 실행 전후로 감소 |
| 끊긴 참조가 없는가 | 6개 표 각각 `WHERE NOT EXISTS (SELECT 1 FROM music ...)` 가 0건 |

새 미터·지표는 넣지 않는다. 기존 realtime 스케줄러도 로그만 남기고 "지표는 후속"으로 두고 있어 그 선을 맞춘다.

## Project Structure

### Documentation (this feature)

```text
specs/009-unplayable-purge-batch/
├── plan.md · spec.md · research.md · data-model.md · quickstart.md
├── contracts/deleted-song-visibility.md
├── checklists/requirements.md
└── tasks.md                       # /speckit-tasks 산출물
```

### Source Code (repository root)

```text
backend/src/main/java/com/ssafy/backend/music/purge/
├── UnplayablePurgeScheduler.java   # 신규 — @Scheduled, 주기는 설정값
├── UnplayablePurgeService.java     # 신규 — 락·상한 검사·트랜잭션 경계·집계
└── PurgeResult.java                # 신규 — 대상 수와 표별 건수 (로그용 record)

backend/src/main/java/com/ssafy/backend/music/mapper/
└── UnplayablePurgeMapper.java      # 신규 — 락·대상 수·표별 삭제

backend/src/main/resources/mapper/music/
└── UnplayablePurgeMapper.xml       # 신규 — 삭제 7문 + 락 + 카운트

backend/src/test/java/com/ssafy/backend/music/purge/
├── UnplayablePurgeServiceTests.java    # 신규 — 상한·락·집계 분기
└── UnplayablePurgeMapperSqlTests.java  # 신규 — 삭제 대상 조건이 is_unplayable 인지
```

**Structure Decision**: 새 패키지 `music/purge` 하나를 만든다. 스케줄러를 서비스와 분리하는 것은 **기존 집 규칙**이다(`realtime/scheduler/PresenceCleanupScheduler` → `PresenceService`). 파일 수로는 합치는 게 짧지만 주변 코드와 다르게 생기는 쪽을 택하지 않았다.

포트·어댑터는 만들지 않는다. 구현이 하나뿐이고 바깥에서 갈아끼울 이유가 없다 — 서비스가 매퍼를 직접 쓴다.

## 핵심 설계 결정

### 1. 중복 실행 가드 — Postgres advisory lock (트랜잭션 수명)

```sql
SELECT pg_try_advisory_xact_lock(534)   -- 못 잡으면 이번 실행은 건너뛴다
```

**왜 이것인가**: Blue-Green 창에서 두 슬롯이 같은 DB 를 본다. 애플리케이션 락(동기화·`AtomicBoolean`)은 인스턴스 안에서만 유효해 무용하다.

**왜 세션 락이 아니라 `xact` 인가** (구현 중 정정): `pg_try_advisory_lock` 은 세션 락이라 커넥션이 풀로 돌아가도 해제되지 않는다. 풀 커넥션은 오래 살기 때문에 한 번 잡은 락이 다음 실행들을 영구히 막을 수 있다. 이 배치는 실행 전체가 한 트랜잭션이므로(결정 2) `xact` 락의 수명이 정확히 맞고, 커밋·롤백에 자동 해제된다. `UnplayablePurgeMapperSqlTests` 가 이 변형을 쓰는지 고정한다.
**기각한 대안**: 락 테이블 직접 만들기(정리 책임이 생긴다), 리더 선출(이 규모에 과하다), 그냥 두기(두 트랜잭션이 같은 행을 지우려 대기하다 한쪽이 0건을 만나 무해하게 끝나지만, 상한 검사가 각자 돌아 로그가 두 벌 남고 "몇 건 지웠나"를 신뢰할 수 없다).

### 2. 트랜잭션 경계 — 실행당 하나

한 실행 전체를 한 트랜잭션으로 묶는다. FR-004("한 곡의 삭제는 참조 정리까지 함께")를 가장 단순하게 만족하고, 현재 규모(844행)에서 트랜잭션이 길어질 걱정이 없다.
**곡 단위 트랜잭션을 고르지 않은 이유**: 700번 커밋할 이유가 없고, 중간 실패 시 "절반은 지워짐" 상태가 실제로 만들어진다. FR-004 는 곡 단위를 허용하지만 실행 단위가 더 강한 보장이다.
**규모가 커지면**: 상한(FR-005)이 먼저 걸려 멈춘다. 상한을 올릴 때 트랜잭션 크기를 다시 본다.

### 3. 삭제 순서 — 자식 먼저, `music` 마지막

```
map_sample → music_report → music_discovery → play_history
           → playlist_item → explore_feedback → music
```

지금은 `music` 을 참조하는 FK 가 0개라 순서가 기술적으로 강제되지 않는다. 그래도 자식부터 지운다 — 나중에 FK 가 제대로 걸리면(구 테이블 `music_v1` 을 가리키는 6개를 정리하면) 이 순서만 맞는다.

### 4. 대상 상한 — 기본 100,000

처음에는 10,000 으로 뒀다. 당시 대상이 700곡이라 14배 여유로 봤다. **그 근거가 틀렸다** — 판정은 시간당 약 850건 진행되고 그중 32%가 재생 불가라 **주당 증가분이 약 15,000** 이다(2026-09-22 실측). 주 1회 배치의 상한이 한 주 증가분보다 작으면 첫 실행부터 걸리고, 한 번 걸리면 대상이 줄지 않아 배치가 영영 돌지 않는다.

100,000 은 현재 속도로 약 6주치이고 카탈로그의 2% 다. 막으려던 것(판정 채움 작업의 사고)은 자릿수로 드러나므로 이 선에서도 그대로 잡힌다 — 낮은 상한이 더 안전한 게 아니라 더 자주 걸릴 뿐이다.

**나눠 지우기(한 번에 N곡씩)는 넣지 않았다.** 상한에 걸리는 일이 실제로 생기면 그때 넣는다. 지금 만들면 대상 id 를 먼저 고르는 구조로 삭제문 7개를 다 바꿔야 하고, 삭제를 하지 않기로 결정되면 통째로 버리는 코드가 된다.

### 5. 실행 주기 — 기본 주 1회, 설정값

`@Scheduled(cron = "${ody.purge.unplayable.cron}", zone = "${ody.purge.unplayable.zone}")`. 기본값은 일요일 04:00 이고 test 프로파일에서는 오지 않는 날짜(2월 31일)로 막는다.

**기존 스케줄러는 `fixedDelayString` 인데 왜 cron 인가**: 고정 지연은 실행 시점이 기동 시각에 따라 흘러가서 "대표곡 재생성 직전"(FR-007)을 맞출 수 없다. 재생성을 월요일 04:00 KST 로 자동화했으므로(D-Schedule, S15P21A405-561) 이 cron 은 그 1시간 전인 월요일 03:00 KST 다. 하한 1일은 명세 FR-008 이 정한다.

### 6. DDL 없음

`is_unplayable` 인덱스를 만들지 않는다. 464만 행 전수 스캔이 95ms 로 측정돼 있고 주 1회 실행이다. 인덱스를 추가하면 쓰기 경로(판정 기록)에 유지 비용만 붙는다. **규모가 커지면 그때 잰다.**

## 검증 계획 (원칙 III)

| 무엇 | 어떻게 |
| --- | --- |
| 상한 초과 시 삭제 0건 | 서비스 단위 테스트 — 대상 수를 상한보다 크게 만들고 삭제 매퍼가 호출되지 않는지 |
| 락 미획득 시 조기 종료 | 서비스 단위 테스트 — 락 false 일 때 삭제 매퍼 미호출 |
| 집계가 실제 삭제 건수인가 | 서비스 단위 테스트 — 표별 반환값이 결과에 그대로 담기는지 |
| 대상 조건이 `is_unplayable` 인가 | 매퍼 SQL 테스트 — `BoundSql` 에 조건이 있고 `video_id` 기반 조건이 없는지 |
| 미조회 곡 보호 | 매퍼 SQL 테스트 — 삭제문에 `is_unplayable` 조건이 빠진 문장이 없는지 |
| 전체 회귀 | `./gradlew test` · `./gradlew build` |

실제 삭제는 단위 테스트로 검증하지 않는다 — H2 에 6개 표를 세우는 비용이 크고, 진짜 확인은 [quickstart.md](./quickstart.md) 의 운영 리허설이다.

## 변경하지 않는 것

| 대상 | 이유 |
| --- | --- |
| `music` 스키마 | DDL 없이 동작한다 |
| `data/ingest/build_map_layer.sql` 의 내용 | 재생성 로직은 그대로 쓴다. **실행 방식·스케줄만** BE2 가 바꾼다 |
| `@EnableScheduling` 설정 | 이미 켜져 있다 |
| videoid 판정 경로 | S15P21A405-454 에서 끝났다. 이 배치는 그 결과만 읽는다 |
| API 계약 | 새 엔드포인트 없음. 삭제의 관찰 효과만 contracts 에 기록 |

## Complexity Tracking

> 헌법 원칙과 마찰하는 두 항목. 둘 다 사용자 결정이며 근거와 기각한 대안을 남긴다.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| **원칙 IV (데이터 재현성)** — 하드 삭제는 삭제된 곡의 계보를 없앤다. 판정이 틀렸어도 되돌릴 수 없고, 신고 12건·재생 이력 8건이 함께 사라져 주간 통계의 과거 수치가 바뀐다 | 2026-09-22 사용자 결정. 재생 불가 곡을 카탈로그에서 완전히 빼는 것이 목적이고, 아카이브를 두면 "지웠지만 남아 있는" 상태가 생긴다 | **아카이브 후 삭제**를 제안했고 기각됐다. 되돌릴 수 있고 통계도 지켜지지만 보관 테이블의 수명·정리 책임이 새로 생긴다는 점에서 사용자가 하드 삭제를 택했다. 명세 "알려진 한계"에 대가를 명시했다 |
| **원칙 X (아키텍처 경계)** — `data/ingest/`(데이터 파트)와 스케줄러·컨테이너(인프라 파트)를 BE2 가 직접 고친다 | 대표곡 재생성이 수동 실행이라 "직전"을 일정으로 잡을 수 없다. 배치가 직접 트리거하는 것은 실측으로 불가(psql 전용 문법 · 컨테이너에 psql 없음)임을 확인했다 | **요청으로 돌리는 것**을 먼저 제안했고 사용자가 직접 처리로 정했다. 완화로 노션 ⚪ 통보를 발행해 소유자가 알게 했고, 본문에 "그쪽에서 처리하는 게 맞으면 요청으로 되돌린다"는 퇴로를 넣었다 |

## 가동 선행 조건

코드가 완성돼도 아래 둘이 정해지기 전에는 **스케줄을 켜지 않는다.**

1. **D-Gone** — 삭제된 곡을 클라이언트가 참조할 때의 응답. FE 회신 대기(노션 물음, BE2 권고안 댓글 첨부). 지금 계약으로는 프론트가 "아직 안 찾아봄"으로 읽어 영원히 재시도한다
2. ~~**D-Schedule**~~ — 해소. 대표곡 재생성을 월요일 04:00 KST 로 정했고(S15P21A405-561) 배치는 그 1시간 전인 월요일 03:00 KST 다. 561 의 cron 설치만 남았다
