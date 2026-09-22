# Tasks: 별자리 AI 평가 및 리더보드

**Input**: Design documents from `/specs/009-constellation-ai-leaderboard/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: ODY 헌법의 완료 전 검증 원칙에 따라 계약·서비스·권한·동시성 테스트를 각 사용자 스토리에 포함한다.

**Ownership**: 현재 브랜치는 Backend 소유다. `[Frontend owner]`, `[Data/DB owner]`, `[Infra owner]` 태스크는 각 파트가 별도 Jira 이슈와 브랜치에서 수행한다.

## Phase 1: Setup

**Purpose**: 공개 계약과 파트별 작업 경계를 먼저 고정한다.

- [ ] T001 [P] Backend·Frontend가 공개 API 필드와 오류 코드를 검토하고 합의 결과를 `specs/009-constellation-ai-leaderboard/contracts/openapi.yaml`에 반영한다
- [ ] T002 [P] GMS 성공·범위 초과·빈 이유 fixture를 `backend/src/test/resources/constellation/gms/`에 작성하고 `specs/009-constellation-ai-leaderboard/contracts/gms-evaluation.schema.json`과 일치시킨다
- [ ] T003 [P] [Frontend owner] 별도 프론트 Jira 이슈와 브랜치를 만들고 `specs/009-constellation-ai-leaderboard/plan.md`의 Frontend 범위를 연결한다
- [ ] T004 [P] [Data/DB owner] DDL 적용 담당 이슈를 만들고 대상 운영 환경과 롤백 절차를 `docs/rules/BACKEND-NOTES.md` 협의 항목에 기록한다
- [ ] T005 [P] [Infra owner] 운영 시크릿 주입 담당 이슈를 만들고 `GMS_KEY`·`GMS_MODEL` 소유 위치를 `docs/infra/STATUS.md`에서 확인한다

---

## Phase 2: Foundational

**Purpose**: 모든 사용자 스토리가 공유하는 저장 구조, 설정, 시간 규칙과 오류 계약을 마련한다.

**⚠️ CRITICAL**: 이 단계가 끝나기 전에는 사용자 스토리 구현을 시작하지 않는다.

- [ ] T006 `constellation_entry`, `constellation_entry_track`, `constellation_entry_like`, `constellation_evaluation_quota` DDL과 인덱스·제약을 `backend/src/main/resources/db/constellation_entry_001_tables.sql`에 작성한다
- [ ] T007 [P] 작품·곡 스냅샷·일일 quota·목록 행 DTO를 `backend/src/main/java/com/ssafy/backend/constellation/entry/dto/`에 작성한다
- [ ] T008 [P] 작품 조회·상태 전환·일일 quota·주간 좋아요 메서드를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryMapper.java`에 정의한다
- [ ] T009 T006~T008 계약에 맞는 MyBatis SQL과 현재 주 집계를 `backend/src/main/resources/mapper/constellation/ConstellationEntryMapper.xml`에 구현한다
- [ ] T010 [P] GMS URL·키·모델·평가 버전·타임아웃·lease 설정을 `backend/src/main/resources/application.yml`에 추가한다
- [ ] T011 [P] 작품 없음·평가 진행 중·일일 한도·재시도 불가 오류 코드를 `backend/src/main/java/com/ssafy/backend/common/ConstellationEntryErrorCode.java`에 정의한다
- [ ] T012 [P] KST 주간 시작일과 다음 자정을 계산하는 최소 시간 유틸리티 및 경계 테스트를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationPeriod.java`와 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationPeriodTests.java`에 작성한다
- [ ] T013 [Data/DB owner] T006 DDL을 검토·백업 후 대상 PostgreSQL에 적용하고 테이블·FK·인덱스 확인 결과를 `docs/rules/BACKEND-NOTES.md`에 기록한다

**Checkpoint**: 저장 구조와 공통 계약이 준비되고 네 사용자 스토리를 구현할 수 있다.

---

## Phase 3: User Story 1 - 별자리 작품 제출 및 AI 평가 (Priority: P1) 🎯 MVP

**Goal**: 소유 플레이리스트를 불변 스냅샷으로 제출하고 GMS 평가 결과 또는 실패 상태를 확인한다.

**Independent Test**: 유효한 플레이리스트 제출이 2초 안에 PENDING을 반환하고, 가짜 GMS 결과로 SUCCESS가 되며 원본 수정·삭제 후에도 좌표와 순서가 유지되는지 검증한다.

### Tests for User Story 1

- [ ] T014 [P] [US1] 고정 크기·여백·점·연결선·결정성을 검증하는 렌더러 테스트를 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationImageRendererTests.java`에 작성한다
- [ ] T015 [P] [US1] GMS 성공·타임아웃·HTTP 오류·스키마 오류를 검증하는 클라이언트 테스트를 `backend/src/test/java/com/ssafy/backend/constellation/entry/GmsVisionClientTests.java`에 작성한다
- [ ] T016 [P] [US1] 소유권·2~30곡·중복 스냅샷·하루 3회·상태 전환·원본 독립성을 검증하는 서비스 테스트를 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntrySubmissionServiceTests.java`에 작성한다
- [ ] T017 [P] [US1] 제출 202·중복 200·권한 403·한도 429 응답을 검증하는 MVC 테스트를 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryControllerTests.java`에 작성한다

### Implementation for User Story 1

- [ ] T018 [P] [US1] Java2D로 512×512 무문자 PNG를 생성하는 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationImageRenderer.java`를 구현한다
- [ ] T019 [P] [US1] `RestClient`로 GMS Responses API를 호출하고 `score`·`reason`만 검증하는 `backend/src/main/java/com/ssafy/backend/constellation/entry/GmsVisionClient.java`를 구현한다
- [ ] T020 [US1] 플레이리스트 소유권 확인, 기존 `ConstellationService` 재사용, 스냅샷 해시, 작품·곡·일일 quota 원자 저장을 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryService.java`에 구현한다
- [ ] T021 [US1] 트랜잭션 종료 후 평가 실행, lease 확인, SUCCESS/FAILED 조건부 전환을 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEvaluationService.java`에 구현한다
- [ ] T022 [US1] 제출 및 내 작품 상태 조회 엔드포인트를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryController.java`에 구현한다
- [ ] T023 [P] [US1] [Frontend owner] 제출·PENDING·SUCCESS·FAILED 상태 타입과 API 함수를 `frontend/src/types/constellation-entry.ts`와 `frontend/src/api/constellation-entry.ts`에 작성한다
- [ ] T024 [US1] [Frontend owner] 소유 플레이리스트의 제출 버튼과 평가 상태 UI를 `frontend/src/components/constellation-leaderboard/constellation-submit.tsx`에 구현한다

**Checkpoint**: 작품 제출과 AI 평가만으로 독립적인 MVP를 시연할 수 있다.

---

## Phase 4: User Story 2 - 공개 작품 탐색 및 재생 (Priority: P2)

**Goal**: 공개 계정의 성공 작품을 목록·상세에서 보고 제출 당시 순서로 재생한다.

**Independent Test**: 성공 작품이 점수와 관계없이 조회되고, 비공개 계정 작품이 숨겨지며, 상세 곡 순서가 플레이어 큐 순서와 같은지 검증한다.

### Tests for User Story 2

- [ ] T025 [P] [US2] 공개 성공 작품 필터·점수 무관 공개·비공개 숨김·재공개 복원·페이지 경계를 검증하는 서비스 테스트를 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryQueryServiceTests.java`에 작성한다
- [ ] T026 [P] [US2] 목록·상세·빈 목록·숨겨진 작품 404 계약을 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryQueryControllerTests.java`에 작성한다
- [ ] T027 [P] [US2] 목록 렌더링과 상세 재생 순서를 검증하는 프론트 테스트를 `frontend/src/components/constellation-leaderboard/constellation-leaderboard.test.tsx`에 작성한다

### Implementation for User Story 2

- [ ] T028 [US2] 공개 계정 SUCCESS 필터, 현재 주 집계, 안정적 페이지 정렬, 상세 곡 조립을 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryService.java`와 `backend/src/main/resources/mapper/constellation/ConstellationEntryMapper.xml`에 구현한다
- [ ] T029 [US2] 공개 목록·상세 엔드포인트를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryController.java`에 추가한다
- [ ] T030 [P] [US2] [Frontend owner] 리더보드 목록과 빈·로딩·오류 상태를 `frontend/src/components/constellation-leaderboard/constellation-leaderboard.tsx`에 구현한다
- [ ] T031 [P] [US2] [Frontend owner] 작품 상세에서 기존 별자리 렌더러와 제출 순서 재생 큐를 연결하는 `frontend/src/components/constellation-leaderboard/constellation-entry-detail.tsx`를 구현한다

**Checkpoint**: 좋아요 없이도 작품 공개·감상·재생 흐름을 독립적으로 사용할 수 있다.

---

## Phase 5: User Story 3 - 작품 좋아요 및 주간 인기 순위 (Priority: P3)

**Goal**: 사용자가 작품에 주간 한 표를 표시·취소하고 현재 주 득표순 리더보드를 본다.

**Independent Test**: 같은 목표 상태 요청과 동시 요청이 주간 한 표만 만들고, KST 월요일 경계에서 상태가 초기화되며 순위가 현재 주 수치로 정렬되는지 검증한다.

### Tests for User Story 3

- [ ] T032 [P] [US3] 좋아요 멱등성·동시 삽입·취소·새 주 재투표·비공개 작품 거부를 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryLikeServiceTests.java`에 작성한다
- [ ] T033 [P] [US3] 좋아요 응답과 현재 주 순위·동률 정렬 계약을 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryLikeControllerTests.java`에 작성한다
- [ ] T034 [P] [US3] [Frontend owner] 좋아요 낙관적 갱신과 실패 복원을 검증하는 `frontend/src/hooks/use-constellation-entry-like.test.tsx`를 작성한다

### Implementation for User Story 3

- [ ] T035 [US3] `(entry_id,email,week_start)` 삽입·삭제 결과를 기준으로 현재 주 상태와 COUNT를 반환하는 로직을 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryService.java`와 `backend/src/main/resources/mapper/constellation/ConstellationEntryMapper.xml`에 구현한다
- [ ] T036 [US3] 좋아요 목표 상태 엔드포인트를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryController.java`에 추가한다
- [ ] T037 [US3] [Frontend owner] 현재 주 좋아요 버튼·수치·리더보드 재정렬을 `frontend/src/hooks/use-constellation-entry.ts`와 `frontend/src/components/constellation-leaderboard/constellation-like-button.tsx`에 구현한다

**Checkpoint**: 주간 사용자 참여와 리더보드가 독립적으로 동작한다.

---

## Phase 6: User Story 4 - 내 제출 작품 관리 (Priority: P4)

**Goal**: 작성자가 실패·만료 작품을 재시도하고 자신의 작품을 삭제한다.

**Independent Test**: 작성자는 실패 작품을 한도 내에서 재시도하고 삭제할 수 있지만 다른 사용자는 할 수 없으며, 삭제 뒤 공개 조회와 좋아요가 사라지는지 검증한다.

### Tests for User Story 4

- [ ] T038 [P] [US4] 실패·lease 만료 재시도, 진행 중·성공 재시도 거부, 하루 한도, 권한을 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryManagementServiceTests.java`에 작성한다
- [ ] T039 [P] [US4] 삭제 cascade·일일 quota 유지·소유자 전용 계약을 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntryManagementControllerTests.java`에 작성한다

### Implementation for User Story 4

- [ ] T040 [US4] 만료 회수·재시도 시도 생성·평가 재실행·소유자 삭제를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryService.java`에 구현한다
- [ ] T041 [US4] 재시도와 삭제 엔드포인트를 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEntryController.java`에 추가한다
- [ ] T042 [US4] [Frontend owner] 내 작품 목록·실패 재시도·삭제 확인 UI를 `frontend/src/components/constellation-leaderboard/my-constellation-entries.tsx`에 구현한다

**Checkpoint**: 실패 복구와 공개 철회까지 전체 사용자 흐름이 완성된다.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: 운영 구성, 관측성, 문서 동기화와 전체 검증을 마친다.

- [ ] T043 [P] 평가 요청·성공·실패·지연과 좋아요 변경 실패 Micrometer 계측을 `backend/src/main/java/com/ssafy/backend/constellation/entry/ConstellationEvaluationService.java`와 `backend/src/main/resources/application.yml`에 추가한다
- [ ] T044 [P] API·DDL·프론트 영향과 파트별 적용 상태를 `docs/rules/FEATURES.md`와 `docs/rules/BACKEND-NOTES.md`에 동기화한다
- [ ] T045 [Infra owner] `GMS_KEY`와 `GMS_MODEL`을 운영 백엔드 환경에 주입하고 시크릿 비노출·롤백 절차를 `docs/infra/DEPLOYMENT.md`에 기록한다
- [ ] T046 [P] GMS 원문·Authorization·사용자 이메일이 로그에 남지 않는지 검증하는 테스트를 `backend/src/test/java/com/ssafy/backend/constellation/entry/ConstellationEntrySecretLoggingTests.java`에 작성한다
- [ ] T047 `backend/gradlew.bat test build`를 실행하고 결과를 `specs/009-constellation-ai-leaderboard/quickstart.md` 기준으로 확인한다
- [ ] T048 [Frontend owner] `npm run lint`, `npm test`, `npm run build`를 실행하고 결과를 `specs/009-constellation-ai-leaderboard/quickstart.md` 기준으로 확인한다
- [ ] T049 [Data/DB owner] 운영 적용 후 네 테이블·FK·인덱스와 롤백 가능 여부를 확인하고 실제 적용 상태를 `docs/rules/BACKEND-NOTES.md`에 기록한다

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: 바로 시작 가능하며 계약 합의가 T006 이후 구현의 기준이다.
- **Foundational (Phase 2)**: Setup 완료 후 진행하고 모든 사용자 스토리를 차단한다.
- **US1 (Phase 3)**: Foundational 완료 후 시작하는 MVP다.
- **US2 (Phase 4)**: 작품 스냅샷과 SUCCESS 상태가 필요하므로 US1에 의존한다.
- **US3 (Phase 5)**: 공개 작품이 필요하므로 US2에 의존한다.
- **US4 (Phase 6)**: US1의 평가 상태와 일일 quota에 의존하며 US2·US3와 병렬 진행 가능하다.
- **Polish (Phase 7)**: 포함할 사용자 스토리 구현 후 진행한다.

### User Story Dependencies

```text
Foundational → US1 → US2 → US3
                  └────→ US4
```

- **US1**: 제출과 평가만으로 독립 검증 가능.
- **US2**: US1의 성공 작품을 읽지만 좋아요에는 의존하지 않음.
- **US3**: US2의 공개 작품에 주간 반응을 추가.
- **US4**: US1 뒤에 바로 병렬 구현 가능.

### Parallel Opportunities

- T001~T005는 파트별로 병렬 진행 가능하다.
- T007, T008, T010, T011, T012는 서로 다른 파일에서 병렬 진행 가능하다.
- 각 사용자 스토리의 테스트 태스크는 구현 전에 병렬 작성할 수 있다.
- US2와 US4는 US1 완료 후 병렬 진행 가능하다.
- Frontend 소유 태스크는 API 계약 합의 후 Backend 구현과 병렬 진행 가능하다.

## Parallel Example: User Story 1

```text
Backend A: T014 → T018 (이미지 렌더링)
Backend B: T015 → T019 (GMS 클라이언트)
Backend C: T016/T017 → T020/T021/T022 (제출·평가 상태·API)
Frontend: T023 → T024 (제출 및 상태 UI)
```

## Implementation Strategy

### MVP First

1. T001~T013으로 계약과 기반을 준비한다.
2. T014~T024로 US1 제출·평가 흐름만 구현한다.
3. 가짜 GMS로 성공·실패·원본 플레이리스트 변경 후 스냅샷 보존을 검증한다.
4. US2 공개 화면 전에 모델 출력 품질과 호출 비용을 확인한다.

### Incremental Delivery

1. **US1**: 제출 및 AI 평가
2. **US2**: 공개 탐색 및 재생
3. **US3**: 주간 좋아요 리더보드
4. **US4**: 실패 재시도와 삭제
5. **Polish**: 계측·시크릿·문서·전체 빌드

## Notes

- 사용자 좋아요는 주간 관계 자체가 정본이며 별도 카운터나 초기화 배치를 추가하지 않는다.
- AI 평가 원문과 렌더링 이미지는 저장하지 않는다.
- `evaluation_version` 변경 시 기존 SUCCESS 작품을 자동 재평가하지 않는다.
- 구현 중 새로운 파트 계약이 필요하면 해당 파트 파일을 직접 수정하지 말고 소유자 태스크를 추가한다.
