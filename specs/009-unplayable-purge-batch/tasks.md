---
description: "Task list for 재생 불가 곡 정기 삭제"
---

# Tasks: 재생 불가 곡 정기 삭제

**Input**: Design documents from `/specs/009-unplayable-purge-batch/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: 포함한다. 헌법 III(완료 전 검증)과 명세 SC-002·SC-003·SC-006 이 검증 가능한 회귀를 요구한다. 비가역 삭제라 "안 지워야 할 것을 안 지우는지"를 테스트로 고정한다.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 병렬 가능 (다른 파일, 의존 없음)
- **[Story]**: US1 / US2 / US3

## Path Conventions

웹 앱 구조 — 백엔드 `backend/src/main/java/...`, 테스트 `backend/src/test/java/...`

---

## Phase 1: Setup (설정 키)

**Purpose**: 주기와 상한을 코드 밖으로 뺀다. 둘 다 운영에서 조정될 값이다

- [X] T001 `application.yml` 에 배치 설정 블록 추가 — `ody.purge.unplayable.cron`(기본 일요일 04:00 `0 0 4 * * SUN`, zone `Asia/Seoul`)과 `ody.purge.unplayable.max-targets`(기본 100000 — 10000 에서 상향, 주당 증가분 15,000 보다 작아 첫 실행부터 걸렸다), `backend/src/main/resources/application.yml`
- [X] T002 test 프로파일에서 배치가 돌지 않도록 cron 을 비활성값으로 둔다 — 테스트가 실제 삭제를 시도하면 안 된다, `backend/src/main/resources/application.yml` (test 프로파일 블록)

**⚠️ cron 을 쓰는 이유**: 기존 스케줄러는 `fixedDelayString` 이지만, 이 배치는 **대표곡 재생성 직전 시각**에 붙어야 한다(FR-007). 고정 지연은 기동 시각에 따라 실행 시점이 흘러가서 "직전"을 맞출 수 없다.

---

## Phase 2: Foundational (모든 스토리의 선행)

**Purpose**: 실행 껍데기 — 락으로 중복 실행을 막고, 대상을 세고, 결과를 담을 그릇을 만든다

**⚠️ CRITICAL**: 락 없이 삭제 코드를 붙이면 Blue-Green 전환 창에서 두 번 실행된다

- [X] T003 [P] `PurgeResult` record 추가 — 대상 곡 수, 표별 삭제 건수 7개, 종료 사유(정상/상한초과/락미획득), `backend/src/main/java/com/ssafy/backend/music/purge/PurgeResult.java`
- [X] T004 [P] `UnplayablePurgeMapper` 인터페이스 추가 — `tryLock`, `countTargets`, 표별 `delete*` 7개 선언, `backend/src/main/java/com/ssafy/backend/music/mapper/UnplayablePurgeMapper.java`
- [X] T005 `UnplayablePurgeMapper.xml` 에 락·카운트 문 추가 — `SELECT pg_try_advisory_xact_lock(534)` 와 (xact 변형 — 세션 락은 커넥션 풀에 남는다) `SELECT count(*) FROM music WHERE is_unplayable`. **왜 advisory lock 인지 주석으로 남긴다**(Blue-Green 창, 선례 없음), `backend/src/main/resources/mapper/music/UnplayablePurgeMapper.xml`
- [X] T006 `UnplayablePurgeService` 골격 추가 — 락 획득 실패 시 조기 종료, 획득 시 대상 수 조회까지. 삭제는 아직 없음 (T003·T004·T005 의존), `backend/src/main/java/com/ssafy/backend/music/purge/UnplayablePurgeService.java`
- [X] T007 [P] 락 미획득 시 조기 종료 테스트 — 삭제 매퍼가 한 번도 호출되지 않는다, `backend/src/test/java/com/ssafy/backend/music/purge/UnplayablePurgeServiceTests.java`

**Checkpoint**: 배치가 안전하게 "아무것도 안 하는" 상태로 동작한다

---

## Phase 3: User Story 1 - 재생할 수 없는 곡을 마주치지 않는다 (Priority: P1) 🎯 MVP

**Goal**: 재생 불가로 판정된 곡이 카탈로그에서 사라진다

**Independent Test**: 재생 불가 곡 하나를 골라 서비스를 호출한 뒤 그 곡이 조회되지 않는지 확인한다

### Tests for User Story 1

- [X] T008 [P] [US1] `music` 삭제 조건이 `is_unplayable` 인지 검사 — `BoundSql` 에 조건이 있고 `video_id` 기반 조건이 **없는지**(정본은 플래그다), `backend/src/test/java/com/ssafy/backend/music/purge/UnplayablePurgeMapperSqlTests.java`
- [X] T009 [P] [US1] 미조회 곡 보호 테스트 — 삭제문에 `is_unplayable` 조건이 빠진 문장이 하나도 없는지 (SC-002), 같은 파일

### Implementation for User Story 1

- [X] T010 [US1] `UnplayablePurgeMapper.xml` 에 `deleteMusic` 추가 — `DELETE FROM music WHERE is_unplayable`, `backend/src/main/resources/mapper/music/UnplayablePurgeMapper.xml`
- [X] T011 [US1] `UnplayablePurgeService` 가 `music` 삭제를 호출하고 건수를 결과에 담는다 (T010 의존), `backend/src/main/java/com/ssafy/backend/music/purge/UnplayablePurgeService.java`

**Checkpoint**: 곡이 지워진다. 단 참조 기록이 아직 고아로 남는다 — US2 없이 배포하면 안 된다

---

## Phase 4: User Story 2 - 삭제가 다른 데이터를 조용히 망가뜨리지 않는다 (Priority: P1)

**Goal**: 곡을 가리키던 기록 여섯 종류가 함께 사라지고, 절반만 지워진 상태가 남지 않는다

**Independent Test**: 참조 행이 있는 재생 불가 곡으로 실행한 뒤 끊긴 참조가 0건인지 확인한다

### Tests for User Story 2

- [X] T012 [P] [US2] 삭제 순서 테스트 — 자식 6표를 먼저, `music` 을 마지막에 호출하는지 (`InOrder` 검증), `backend/src/test/java/com/ssafy/backend/music/purge/UnplayablePurgeServiceTests.java`
- [X] T013 [P] [US2] `explore_feedback` 삭제 조건 테스트 — 네 칼럼(`music_id`·`anchor_music_id`·`target_music_id`·`prev_music_id`) 중 하나라도 대상을 가리키면 지우는지, `backend/src/test/java/com/ssafy/backend/music/purge/UnplayablePurgeMapperSqlTests.java`

### Implementation for User Story 2

- [X] T014 [US2] `UnplayablePurgeMapper.xml` 에 참조 삭제 6문 추가 — `map_sample`·`music_report`·`music_discovery`·`play_history`·`playlist_item`·`explore_feedback`. 각각 `is_unplayable` 인 곡을 가리키는 행만, `backend/src/main/resources/mapper/music/UnplayablePurgeMapper.xml`
- [X] T015 [US2] `UnplayablePurgeService` 가 자식 6표 → `music` 순서로 삭제한다 (T014 의존), `backend/src/main/java/com/ssafy/backend/music/purge/UnplayablePurgeService.java`
- [X] T016 [US2] 실행 단위 트랜잭션 경계 적용 — `@Transactional` 로 한 실행 전체를 묶는다(FR-004), 같은 파일

**Checkpoint**: 끊긴 참조 없이 삭제된다. 배포 가능한 최소 단위는 여기까지다

---

## Phase 5: User Story 3 - 무엇이 지워졌는지 알 수 있다 (Priority: P2)

**Goal**: 실행마다 대상 수와 표별 건수가 남고, 상한을 넘으면 아무것도 지우지 않는다

**Independent Test**: 상한보다 큰 대상을 만들어 실행하고 삭제 0건 + 경고가 남는지 확인한다

### Tests for User Story 3

- [X] T017 [P] [US3] 상한 초과 시 삭제 0건 테스트 — 대상 수가 상한보다 클 때 삭제 매퍼 전부 미호출 (SC-006), `backend/src/test/java/com/ssafy/backend/music/purge/UnplayablePurgeServiceTests.java`
- [X] T018 [P] [US3] 결과 집계 테스트 — 표별 반환값이 `PurgeResult` 에 그대로 담기는지, 같은 파일
- [X] T019 [P] [US3] 대상 0건 실행 테스트 — 오류 없이 끝나고 결과가 전부 0 인지, 같은 파일

### Implementation for User Story 3

- [X] T020 [US3] 상한 검사 추가 — 대상 수가 `max-targets` 초과면 삭제 전에 중단하고 경고를 남긴다(FR-005), `backend/src/main/java/com/ssafy/backend/music/purge/UnplayablePurgeService.java`
- [X] T021 [US3] 요약 로그 추가 — `[Purge]` 접두로 대상 수·표별 건수·종료 사유를 한 줄에. 락 미획득과 상한 초과도 각각 남긴다(FR-006), 같은 파일

**Checkpoint**: 세 스토리 완료. 운영에서 무엇이 일어났는지 로그로 재구성할 수 있다

---

## Phase 6: 스케줄링과 검증

- [X] T022 `UnplayablePurgeScheduler` 추가 — `@Scheduled(cron = "${ody.purge.unplayable.cron}", zone = "${ody.purge.unplayable.zone}")` 로 서비스를 호출. 예외를 잡아 로그만 남기고 스케줄러를 죽이지 않는다(기존 `PresenceCleanupScheduler` 방식), `backend/src/main/java/com/ssafy/backend/music/purge/UnplayablePurgeScheduler.java`
- [X] T023 `./gradlew test` 통과 확인
- [X] T024 `./gradlew build` 통과 확인
- [X] T025 커밋 및 MR 작성 (target `backend/dev`, 제목에 `[S15P21A405-534]`)

---

## Phase 7: 가동 전 (차단 항목 — 코드 완료와 별개)

**⚠️ 아래가 끝나기 전에는 스케줄을 켜지 않는다.** 코드는 배포해도 되지만 cron 이 돌면 실제로 지워진다

- [ ] T026 **[BLOCKED]** D-Gone 합의 — 삭제된 곡을 클라이언트가 참조할 때의 동작. FE 회신 대기(노션 물음, BE2 는 FE 해석안 권고). 지금 계약으로는 프론트가 "아직 안 찾아봄"으로 읽어 영원히 재시도한다
- [ ] T027 D-Schedule 처리 — 대표곡 재생성을 **월요일 04:00 KST** 자동 주기로 바꾼다(BE2 직접, S15P21A405-561 별도 브랜치·MR). T001 의 cron 은 그 1시간 전인 `0 0 3 * * MON` 으로 이미 옮겼다. 남은 것은 561 의 cron 설치뿐이다
- [ ] T028 운영 리허설 — quickstart §3. 사전 계측(기대 `700 | 117 | 12 | 8 | 7`) → 수동 1회 실행 → 표별 건수 일치 확인 → 끊긴 참조 0건 확인. **운영 쓰기는 사람이 실행한다**
- [ ] T029 대표곡 재생성 실행 후 검증 — 스크립트 끝 검증 질의의 `orphan_rows`·`unplayable_rows`·`over_kmax_cells` 가 전부 0 (quickstart §3-3)
- [ ] T030 중복 실행 가드 확인 — 배포 직후 두 슬롯 로그에서 `[Purge]` 요약이 한 번만 남는지 (quickstart §4)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: 의존 없음. T001 의 cron 값은 T027 에서 확정되지만 기본값으로 먼저 둔다
- **Foundational (Phase 2)**: 모든 스토리를 막는다. 특히 **락(T005)이 없으면 삭제를 붙이지 말 것**
- **US1 (Phase 3)**: Foundational 이후. 단독 배포 금지 — 참조가 고아로 남는다
- **US2 (Phase 4)**: US1 의 T011 에 의존(같은 서비스 메서드를 확장). **배포 가능한 최소 단위는 US1+US2**
- **US3 (Phase 5)**: US2 이후. 상한 검사가 삭제보다 앞에 끼어들어야 해서 삭제 경로가 완성된 뒤가 자연스럽다
- **Phase 6**: 위 전부 완료 후
- **Phase 7**: 코드와 독립. T026·T027 이 가동을 막는다

### Within Each User Story

- US1: T008·T009(테스트) → T010(SQL) → T011(서비스)
- US2: T012·T013(테스트) → T014(SQL) → T015(순서) → T016(트랜잭션)
- US3: T017~T019(테스트) → T020(상한) → T021(로그)

### Parallel Opportunities

- T003·T004 (record 와 인터페이스, 다른 파일)
- T008·T009 (같은 테스트 파일이라 실제로는 한 번에 작성)
- T012·T013 (다른 테스트 파일 — 서비스 테스트와 SQL 테스트)
- T017·T018·T019 (같은 파일, 한 번에 작성)
- T023·T024 는 순차 (build 가 test 를 포함)

---

## Implementation Strategy

### MVP 는 US1 단독이 아니다

US1 만 배포하면 곡은 지워지지만 **참조 기록이 고아로 남는다.** 지금은 FK 가 없어 오류도 안 나고 조용히 깨진다. **배포 가능한 최소 단위는 US1 + US2** 다.

US3(관측)를 빼고 배포하는 것도 권하지 않는다 — 비가역 삭제인데 무엇이 지워졌는지 모르는 상태가 된다. 상한 검사(T020)도 US3 에 있어서, 빼면 폭주 방지가 없다.

### 실제 배포 단위

Phase 2~6 을 한 번에 낸다. 스토리를 쪼개 배포할 이유가 없다 — 전체가 400줄 미만이고, 부분 배포는 위 두 가지 위험을 만든다.

### 켜는 순서

1. Phase 2~6 배포 (cron 은 기본값, 아직 안 돌거나 먼 미래)
2. T026 D-Gone 합의 완료
3. T027 재생성 자동화 + cron 을 그 직전으로
4. T028~T030 리허설·검증
5. 스케줄 가동

---

## Notes

- `[P]` = 다른 파일, 의존 없음
- **삭제문마다 `is_unplayable` 조건이 있는지**가 이 작업의 유일한 치명적 검증점이다(T009). 하나 빠지면 464만 곡이 대상이 된다
- DDL 은 없다. `is_unplayable` 인덱스를 만들지 않는 근거는 research.md §2
- 운영 쓰기(T028·T029)는 읽기 전용 훅 때문에 에이전트가 실행할 수 없다. 사람이 돌린다
