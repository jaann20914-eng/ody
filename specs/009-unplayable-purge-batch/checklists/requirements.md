# Specification Quality Checklist: 재생 불가 곡 정기 삭제

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-09-22 | **Revised**: 2026-09-22 (clarify 3문항 반영)
**Feature**: [spec.md](../spec.md)

## Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

## Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic (no implementation details)
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

## Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

## Notes

### clarify 세션 (2026-09-22) — 3문항

1. **참조 기록 삭제 범위** → 여섯 종류 전부. FR-003 에 표별 실측 규모(합계 144행)까지 박았다. 부분 삭제는 SC-003 을 통과할 수 없다.
2. **대표곡 재생성 트리거** → 배치가 직접 하지 않고 **재생성 직전에 실행**. 앱이 트리거할 수 없음을 실측으로 확인했다 — 스크립트가 psql 전용 문법(`\if`, `:"변수"`)이고 백엔드 컨테이너에 psql 이 없다. 재구현은 262줄 로직 두 벌, 이미지 변경은 인프라 소유라 둘 다 접었다.
3. **재생성이 자동 주기인가** → 아니다, 수동이다. **자동화를 데이터·인프라에 요청**하고 그 앞에 배치를 붙인다. 그 전까지 주기를 확정할 수 없어 FR-008 에 "설정으로 변경 가능"을 넣었다.

### 반영 과정에서 정리한 것

- 앞선 답변이 뒤 답변에 덮인 곳 네 군데를 **교체**했다(중복 방치 안 함) — Status 줄, 주기 항목, 대표곡 항목, 확정된 결정 표. 결정 표에 5·6번을 추가했다.
- `상대 파트에 알려야 할 점` 이 두 조각으로 갈렸던 것을 하나로 합치고, 데이터·인프라 요청을 CLAUDE.md §1 형식(무엇을 왜)으로 별도 절에 뺐다.

### 남은 의존 — 계획을 막지 않는다

- **D-Gone** (삭제된 곡 참조 시 응답) — FE 회신 대기. 노션 물음 발행됨, BE2 권고안 댓글로 달아둠. **배치 가동 전**에만 반영되면 된다.
- **D-Schedule** (재생성 자동화) — 데이터·인프라 요청. **배치 일정 확정**만 막고 구현은 설정값으로 진행 가능하다.
- 대상 상한 초기값은 계획 단계에서 정한다. 명세에 수치를 박으면 운영 조정 때 명세가 거짓이 된다.
