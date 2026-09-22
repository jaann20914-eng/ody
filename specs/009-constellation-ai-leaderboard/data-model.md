# Data Model: 별자리 AI 평가 및 리더보드

## Entity: constellation_entry

제출 당시 별자리 스냅샷과 현재 평가 결과를 나타낸다.

| Field | Type | Constraints / meaning |
| --- | --- | --- |
| id | bigint | PK |
| owner_email | varchar | `user.email` FK, NOT NULL, 사용자 탈퇴 시 CASCADE |
| source_playlist_id | bigint nullable | 원본 추적용 `playlist.id` FK, 플레이리스트 삭제 시 SET NULL |
| playlist_name | varchar | 제출 당시 제목, NOT NULL |
| snapshot_hash | char(64) | 곡 ID·순서·좌표의 SHA-256 |
| status | varchar | `PENDING`, `SUCCESS`, `FAILED` |
| score | smallint nullable | SUCCESS일 때 0~100 |
| reason | varchar(160) nullable | SUCCESS일 때 사용자 표시용 이유 |
| evaluation_version | varchar | 렌더링·프롬프트·평가 기준 통합 버전 |
| lease_expires_at | timestamptz nullable | PENDING 중복 실행 방지 및 복구 기준 |
| failure_code | varchar nullable | FAILED 분류 코드, 원문 응답 저장 금지 |
| created_at | timestamptz | 제출 시각 |
| evaluated_at | timestamptz nullable | 성공 또는 실패 완료 시각 |

Constraints and indexes:

- `UNIQUE(owner_email, snapshot_hash)`로 동일 사용자의 동일 스냅샷 중복 제출 방지
- SUCCESS는 `score`, `reason`, `evaluated_at` 필수
- FAILED는 `failure_code`, `evaluated_at` 필수
- PENDING은 `lease_expires_at` 필수
- 공개 목록용 `(status, created_at DESC, id DESC)` 인덱스
- 공개 여부는 저장하지 않고 `status='SUCCESS'`와 작성자 `is_public=true`를 조회 시 적용

## Entity: constellation_entry_track

원본 플레이리스트와 독립적으로 제출 당시 곡 순서와 별자리 좌표를 보존한다.

| Field | Type | Constraints / meaning |
| --- | --- | --- |
| entry_id | bigint | PK part 1, 작품 삭제 시 CASCADE |
| position | smallint | PK part 2, 0~29 |
| music_id | bigint | 음악 식별자, 작품 안에서 UNIQUE |
| x | real | -1~1 |
| y | real | -1~1 |

한 작품에는 2~30개 행이 있어야 한다. API는 `position ASC` 순서로 반환한다.

## Entity: constellation_entry_like

사용자가 한 작품에 표시한 주간 좋아요 상태다.

| Field | Type | Constraints / meaning |
| --- | --- | --- |
| entry_id | bigint | PK part 1, 작품 삭제 시 CASCADE |
| email | varchar | PK part 2, 사용자 탈퇴 시 CASCADE |
| week_start | date | PK part 3, 해당 날짜가 KST 월요일인지 검증 |
| created_at | timestamptz | 좋아요 시각 |

Indexes:

- PK `(entry_id, email, week_start)`가 사용자별 작품당 주간 한 표를 보장
- 리더보드 집계를 위한 `(week_start, entry_id)` 인덱스
- 새 주의 상태는 새 `week_start` 행이 없는 것으로 표현하며 초기화 배치는 없다.

## Entity: constellation_evaluation_quota

사용자별 하루 3회 외부 평가 제한을 위한 최소 집계다.

| Field | Type | Constraints / meaning |
| --- | --- | --- |
| email | varchar | PK part 1, 사용자 탈퇴 시 CASCADE |
| quota_date | date | PK part 2, 외부 호출을 시작한 KST 날짜 |
| used_count | smallint | 0~3, 실제 외부 호출 시작 직전에 원자 증가 |

Indexes:

- PK `(email, quota_date)`만 사용한다.
- `used_count < 3` 조건의 UPSERT로 확인과 증가를 한 문장으로 처리한다.
- 과거 quota 행 정리는 현재 범위에 포함하지 않는다.

## State Transitions

```text
NONE ──submit──> PENDING ──valid AI result──> SUCCESS
                    └────call/validation failure──> FAILED

FAILED ──owner retry within quota──> PENDING
PENDING ──lease expiry + owner retry within quota──> PENDING

PENDING | SUCCESS | FAILED ──owner delete──> removed
```

- SUCCESS 작품은 점수와 관계없이 공개 후보가 된다.
- 작성자가 비공개이면 공개 조회에서 숨기며, 재공개하면 같은 작품이 다시 보인다.
- 원본 플레이리스트 변경·삭제는 작품 상태나 스냅샷을 바꾸지 않는다.
- 재평가는 FAILED 또는 만료된 PENDING에서만 허용한다. SUCCESS를 새 모델로 자동 재평가하지 않는다.

## Derived Values

- `weekStart`: 요청 시각을 Asia/Seoul로 변환한 날짜에서 가장 최근 월요일
- `weeklyLikeCount`: 현재 `weekStart`의 좋아요 행 수
- `isLiked`: 현재 사용자·현재 `weekStart` 행 존재 여부
- `isPublic`: 작품이 SUCCESS이고 작성자 `is_public=true`
- `nextEvaluationAt`: 오늘 KST 평가 시도가 3회이면 다음 KST 자정
