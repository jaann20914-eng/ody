# Quickstart Validation: 별자리 AI 평가 및 리더보드

## Prerequisites

- PostgreSQL에 [data-model.md](data-model.md)의 네 테이블이 반영되어 있다.
- 백엔드 환경에 `GMS_KEY`가 설정되어 있다.
- `GMS_MODEL`은 생략 시 `gpt-4o-mini`, 테스트 환경에서는 가짜 GMS 응답 서버를 사용한다.
- 테스트 사용자 두 명과 2~30곡의 좌표가 유효한 플레이리스트가 있다.

## Contract validation

1. [openapi.yaml](contracts/openapi.yaml)이 OpenAPI 3.1 문법으로 파싱되는지 확인한다.
2. GMS 성공 fixture가 [gms-evaluation.schema.json](contracts/gms-evaluation.schema.json)을 통과하는지 확인한다.
3. 점수 -1·101, 빈 이유, 160자 초과 이유, 추가 필드가 있는 fixture가 거부되는지 확인한다.

## Backend checks

```powershell
Set-Location backend
./gradlew.bat test
./gradlew.bat build
```

Expected:

- 제출·평가 상태·일일 3회 제한·권한·중복·lease 테스트 통과
- 주간 경계·좋아요 멱등성·동시 요청·순위 테스트 통과
- GMS 타임아웃과 잘못된 JSON에서 작품이 FAILED가 되고 조회 API는 정상 동작

## End-to-end scenarios

### 1. Submit and evaluate

1. 사용자 A가 자신의 유효한 플레이리스트를 제출한다.
2. 응답이 2초 안에 `PENDING`과 작품 ID를 반환하는지 확인한다.
3. 가짜 GMS가 `{ "score": 82, "reason": "두 귀와 꼬리처럼 이어지는 윤곽이 보여요." }`를 반환한다.
4. 내 작품 조회가 `SUCCESS`, 점수 82, 이유, 제출 당시 좌표를 반환하는지 확인한다.
5. 원본 플레이리스트의 곡 순서를 바꾸고 삭제해도 작품 상세의 순서와 좌표가 그대로인지 확인한다.

### 2. Failure, retry, and quota

1. GMS를 타임아웃으로 설정하고 작품을 제출한다.
2. 작품이 `FAILED`와 분류된 실패 코드만 반환하는지 확인한다.
3. 같은 작품을 재시도하여 중복 작품 없이 일일 quota만 한 건 증가하는지 확인한다.
4. KST 하루에 외부 평가를 세 번 시작한 뒤 네 번째 요청이 429와 다음 KST 자정을 반환하는지 확인한다.

### 3. Public visibility

1. 평가 성공 작품은 점수와 관계없이 공개 목록에 나타나는지 확인한다.
2. 사용자 A를 비공개로 바꾸면 목록과 공개 상세에서 숨겨지는지 확인한다.
3. 다시 공개하면 같은 작품이 복원되는지 확인한다.
4. 사용자 A 탈퇴 시 작품·곡 스냅샷·좋아요가 삭제되는지 확인한다.

### 4. Weekly likes

1. 사용자 B가 작품에 `liked=true`를 두 번 요청해도 현재 주 집계가 1인지 확인한다.
2. `liked=false`를 두 번 요청해도 집계가 0 아래로 내려가지 않는지 확인한다.
3. KST 월요일 00:00 경계를 넘긴 뒤 지난주 상태가 `isLiked=false`, 집계 0으로 보이고 다시 좋아요할 수 있는지 확인한다.
4. 여러 작품이 현재 주 좋아요 수 내림차순으로 정렬되고 동률 순서가 반복 조회에서 같은지 확인한다.

## Frontend checks

```powershell
Set-Location frontend
npm run lint
npm test
npm run build
```

Expected:

- 제출 버튼은 소유 플레이리스트에서만 노출되고 PENDING·FAILED·SUCCESS 상태를 구분한다.
- 공개 목록과 상세가 기존 별자리 렌더러로 스냅샷 좌표를 표시한다.
- 상세 재생은 스냅샷 `position` 순서로 기존 플레이어 큐를 시작한다.
- 좋아요 상태와 현재 주 집계가 목표 상태 요청 결과와 일치한다.

## Operational checks

- `GMS_KEY` 값과 Authorization 헤더가 로그에 나타나지 않는다.
- 평가 요청 수, 성공·실패 수, 평가 지연을 `/actuator/prometheus`에서 확인한다.
- GMS를 중단해도 공개 목록·상세·좋아요와 기존 플레이리스트 API가 정상 응답한다.
