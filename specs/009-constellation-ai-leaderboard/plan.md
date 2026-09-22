# Implementation Plan: 별자리 AI 평가 및 리더보드

**Branch**: `backend/feat/S15P21A405-548-constellation-ai-leaderboard` | **Date**: 2026-09-22 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/009-constellation-ai-leaderboard/spec.md`

## Summary

사용자가 소유한 플레이리스트를 제출하면 기존 `ConstellationService`가 만든 권위 있는 2D 배치를 스냅샷으로 저장하고, 동일한 렌더링 규칙으로 만든 이미지 한 장을 GMS의 멀티모달 모델에 전달해 고양이 유사도 점수와 짧은 이유를 생성한다. 성공 작품은 작성자 계정이 공개인 동안 모두 공개한다. 공개 작품은 제출 당시 곡 순서로 재생할 수 있고, 사용자별 주간 좋아요 한 표를 기준으로 리더보드를 구성한다.

최소 구현을 위해 새 메시지 큐, 주간 초기화 배치, 좋아요 집계 사본, 관리자 화면을 만들지 않는다. 평가 작업은 DB의 상태와 만료 시각으로 중복을 막은 애플리케이션 비동기 실행으로 처리하고, 주간 좋아요는 `week_start`가 포함된 관계를 현재 주만 집계한다.

## Technical Context

**Language/Version**: Java 17, TypeScript 5.x

**Primary Dependencies**: Spring Boot 4.1.1, Spring MVC, Spring Security, MyBatis 4.1.0, Spring `RestClient`, Java2D `BufferedImage`/`ImageIO`, React 19, TanStack Query, Zustand

**Storage**: PostgreSQL; 기존 Redis는 이 기능의 정본 상태나 평가 큐로 사용하지 않음

**Testing**: JUnit 5, Spring MVC slice tests, 서비스 단위 테스트, 프론트엔드 Vitest, 계약 JSON 검증

**Target Platform**: 기존 Linux Docker 백엔드와 웹 프론트엔드

**Project Type**: Spring Boot API와 React 웹 애플리케이션

**Performance Goals**: 제출 접수 2초 이내 99%, 공개 목록·상세 1초 이내 95%, 기본 페이지 20건

**Constraints**: 기존 별자리 배치의 2~30곡·중복 불가·좌표 누락 불가 규칙 유지; GMS 호출 하루 사용자당 3회; 외부 호출 중 DB 트랜잭션을 유지하지 않음; 모델 장애가 조회·좋아요·플레이리스트 기능에 전파되지 않음

**Scale/Scope**: 단일 고양이 챌린지, 평가 성공 작품 전체 공개, 주간 리더보드 한 종류, 페이지 크기 최대 50; 다중 챌린지·시즌·댓글·신고·보상 제외

## Constitution Check

*GATE: Phase 0 전 확인, Phase 1 설계 후 재확인.*

| 원칙 | 설계 근거 | 상태 |
| --- | --- | --- |
| 명세 우선 | 5개 정책을 clarify로 확정하고 체크리스트 16/16 통과 | PASS |
| 계약 우선 | 공개 API와 GMS 구조화 응답 스키마를 `contracts/`에 정의 | PASS |
| 완료 전 검증 | 사용자 스토리별 계약·서비스·권한·동시성 테스트 태스크 포함 | PASS |
| 데이터 재현성 | 평가 버전, 스냅샷 해시, 고정 렌더링 규칙으로 평가 입력 재현 | PASS |
| 좌표 안정성 | 기존 `ConstellationService`의 서빙 좌표와 투영만 재사용 | PASS |
| 탐색 일관성 | 저장 좌표와 곡 순서를 기존 별자리 화면 및 플레이어에 그대로 전달 | PASS |
| 실험 격리 | 모델·프롬프트 변경은 평가 버전 변경 후 신규 평가에만 적용 | PASS |
| 관측 가능성 | 평가 요청 수·성공/실패·지연과 API 오류율을 기존 Actuator/Micrometer 경로로 노출 | PASS |
| 암묵적 가정 금지 | 공개·순위·주간 초기화·호출 제한·계정 정책을 명시적으로 확정 | PASS |
| 아키텍처 경계 | 백엔드는 평가·정본·API, 프론트는 렌더링·재생, DB 담당은 DDL 적용 | PASS |

### Post-design re-check

- 공개 계약과 저장 모델이 사용자 시나리오 및 확정 정책을 모두 표현한다.
- GMS 원문과 렌더링 이미지는 저장하지 않아 개인정보 및 저장 복잡도를 줄였다.
- 기존 좌표계와 플레이리스트 테이블을 변경하지 않아 좌표·기존 기능 호환성 위반이 없다.
- 새 외부 의존성과 별도 작업 큐를 추가하지 않았다.

## Project Structure

### Documentation (this feature)

```text
specs/009-constellation-ai-leaderboard/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── openapi.yaml
│   └── gms-evaluation.schema.json
└── tasks.md
```

### Source Code (repository root)

```text
backend/src/main/java/com/ssafy/backend/
├── constellation/entry/
│   ├── ConstellationEntryController.java
│   ├── ConstellationEntryService.java
│   ├── ConstellationEvaluationService.java
│   ├── ConstellationEntryMapper.java
│   ├── GmsVisionClient.java
│   ├── ConstellationImageRenderer.java
│   └── dto/
├── common/
└── music/service/ConstellationService.java

backend/src/main/resources/
├── mapper/constellation/ConstellationEntryMapper.xml
├── db/constellation_entry_001_tables.sql
└── application.yml

backend/src/test/java/com/ssafy/backend/constellation/entry/

frontend/src/
├── api/constellation-entry.ts
├── types/constellation-entry.ts
├── hooks/use-constellation-entry.ts
└── components/constellation-leaderboard/
```

**Structure Decision**: 기존 `music.constellation`은 순수 배치 계산 책임을 유지한다. 새 공개 작품·평가·좋아요 기능은 `constellation.entry`에 모으고 해당 서비스가 기존 `ConstellationService`를 호출한다. 프론트는 기존 별자리 렌더러와 플레이어 저장소를 재사용한다.

## Component Flow

1. 제출 API가 소유권·곡 수를 검증하고 기존 별자리 배치를 계산한다.
2. 한 트랜잭션에서 작품·곡 스냅샷을 저장하고 일일 평가 quota를 차감한 뒤 `PENDING` lease를 설정한다.
3. 트랜잭션 종료 후 비동기 평가가 동일 좌표를 512×512 무문자 이미지로 렌더링하여 GMS를 호출한다.
4. 구조화 결과를 검증해 작품을 `SUCCESS` 또는 `FAILED`로 전환한다.
5. 공개 조회는 `SUCCESS`이고 작성자 `is_public=true`인 작품만 현재 주 좋아요 수와 함께 반환한다.
6. 좋아요는 `(entry_id, email, week_start)` 고유 관계를 삽입·삭제하고 현재 주 행을 집계한다.

## Ownership and Handoffs

- **Backend**: 평가 상태, GMS 호출, 스냅샷, 공개 조회, 주간 좋아요, API 테스트와 DDL 초안.
- **Frontend**: 제출 버튼·상태 표시·리더보드·상세·좋아요·기존 플레이어 연결. 별도 프론트 브랜치에서 작업한다.
- **Data/DB**: 백엔드가 제공한 DDL 검토 및 운영 PostgreSQL 적용. PCA나 음악 좌표 재산출 작업은 없다.
- **Infra**: 운영 백엔드 환경에 `GMS_KEY`, `GMS_MODEL`, 선택적 타임아웃 값을 주입하고 시크릿이 로그에 노출되지 않는지 확인한다.

## Complexity Tracking

위반 없음. 일일 quota 테이블은 작품 삭제와 무관하게 사용자별 하루 3회 제한을 유지하기 위한 최소 상태다. 평가 시도 이력·집계 테이블·배치·큐는 두지 않는다.
