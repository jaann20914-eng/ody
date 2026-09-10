# 팀 개발 흐름 — Jira 이슈 · 브랜치 · MR · 자동 완료

모든 파트(frontend / backend / data)가 같은 규칙을 쓴다. 이 문서 하나만 읽으면 된다.
Jira 자동화의 내부 설계는 [GitLab Jira 자동화](gitlab-jira-automation.md)에 있다.

## 1. 한눈에

```text
Jira 이슈 만들기 ──▶ 키 붙인 브랜치 ──▶ 커밋·push ──▶ MR (target: <part>/dev) ──▶ merge
  사람 또는 Claude       S15P21A405-N          키 포함        GitLab                자동으로 Jira "완료"
```

| Jira 상태 | 누가 바꾸나 | 시점 |
| --- | --- | --- |
| 해야 할 일 | 이슈를 만든 사람 또는 Claude | 이슈 생성 시 |
| 진행 중 | Claude(브랜치 만들 때) 또는 사람(수동) | 작업 시작 |
| 완료 | **Jira Automation** (actor: Automation for Jira) | MR이 `<part>/dev`로 merge된 순간. 누가 merge했는지 이슈 댓글로 남는다 |

자동화는 **완료 전환만** 한다. 이슈를 만들어 주지 않고, push나 MR 열기에는 반응하지 않는다.

## 2. 브랜치와 MR target

| 파트 | 작업 브랜치 | MR target |
| --- | --- | --- |
| frontend | `frontend/<type>/S15P21A405-N-<desc>` | `frontend/dev` |
| backend | `backend/<type>/S15P21A405-N-<desc>` | `backend/dev` |
| data | `data/<type>/S15P21A405-N-<desc>` | `data/dev` |
| infra | `infra/<type>/S15P21A405-N-<desc>` | `master` (자동 완료 대상 아님) |
| docs | `common/docs/S15P21A405-N-<desc>` | `master` (자동 완료 대상 아님) |

- `<type>`: `feat` `fix` `refactor` `chore` `test` `docs`
- `<desc>`: 소문자·숫자·하이픈만. 예: `backend/feat/S15P21A405-57-nearby-users`
- 키는 브랜치에 **하나만**. 형식이 다르면 자동화가 무시한다.
- `master`로 직접 MR을 올리면 코드는 들어가지만 Jira는 움직이지 않는다.
- `<part>/dev` → `master` 승격 MR은 파트 리드가 올린다. 자동화는 이 MR을 무시한다(이슈는 이미 완료).

2026-09-10 기준 원격 브랜치: `backend/dev`, `data/dev` 존재. `frontend/dev`는 기존 `frontend` 브랜치와
이름이 충돌해서 만들 수 없다(§6 참고).

## 3. 경로 A — Claude Code를 쓰는 경우

이슈 생성부터 push까지 Claude가 한다. 사람은 요청하고, MR을 올리고, merge한다.

1. 작업 브랜치나 `master`에서 Claude에게 요청한다. 예:
   - "곡 이웃 검색 API 구현해줘"
   - "지도 확대 시 PC Layer 단계 전환 버그 고쳐줘"
2. Claude가 한다:
   - Jira에서 같은 미완료 이슈가 있는지 검색. 없으면 새 이슈 생성(배경·작업 범위·제외 범위·Acceptance Criteria 포함).
   - `<part>/<type>/S15P21A405-N-<desc>` 브랜치 생성. 이슈를 **진행 중**으로 전환.
   - 구현, 커밋(메시지에 키), push.
3. 사람이 GitLab에서 MR을 만든다. **target은 `<part>/dev`**. 제목에 키를 넣는다: `[S15P21A405-57] 주변 사용자 조회 API 구현`.
4. 리뷰 후 merge. Jira 이슈가 자동으로 **완료**가 된다.

Claude는 이슈를 "완료"로 바꾸지 않는다. 훅이 키 없는 브랜치에서의 파일 수정·commit·push를 막는다.

## 4. 경로 B — Claude Code를 쓰지 않는 경우

1. Jira에서 이슈를 만든다. 제목은 `[FE]` `[BE]` `[DATA]` 접두 + 한 줄. 설명에 배경·범위·완료 조건.
2. 이슈를 **진행 중**으로 바꾼다(수동).
3. 키 붙인 브랜치를 만든다:
   ```bash
   git fetch origin
   git switch -c backend/feat/S15P21A405-57-nearby-users origin/backend/dev
   ```
4. 커밋 메시지에 키를 넣는다: `feat: 주변 사용자 조회 API 구현 [S15P21A405-57]`
5. push 후 MR. **target `<part>/dev`**, 제목에 키.
6. merge되면 자동으로 **완료**.

## 5. 하지 말 것

- 키 없는 브랜치에서 작업. 자동화가 못 찾는다.
- 브랜치 하나에 이슈 여러 개. 이슈 하나 = 브랜치 하나 = MR 하나.
- `master`로 파트 작업 MR. Jira가 안 움직인다.
- Jira에서 손으로 "완료" 처리. merge가 곧 완료다. 손으로 먼저 바꾸면 자동화는 아무 것도 안 한다(문제는 없다).
- 이미 완료된 이슈를 다시 열고 예전 MR 재전송. 다시 완료가 될 수 있다.

## 6. 자주 묻는 것

**Q. 이슈가 없으면 자동으로 만들어 주나?**
아니다. Claude에게 요청하면 Claude가 만들고, 아니면 직접 만든다. 자동화는 이미 있는 이슈만 완료로 바꾼다.

**Q. push했는데 Jira가 안 바뀐다.**
정상이다. Jira는 MR이 `<part>/dev`로 **merge될 때만** 바뀐다.

**Q. MR을 merge했는데 완료가 안 됐다.**
확인 순서: ① target이 `<part>/dev`였나 ② 브랜치 이름에 키가 정확히 하나인가 ③ 브랜치 파트와 target 파트가 같은가
④ Jira 이슈가 실제로 있나. 이후 Jira → 프로젝트 설정 → 자동화 → 규칙 `GitLab part dev merge to Done` → Audit log에서
해당 시각 항목의 `result=` 값을 본다.

**Q. `frontend/dev`가 없다.**
원격에 `frontend` 브랜치가 있어서 Git이 `frontend/dev`를 만들 수 없다(같은 이름의 브랜치와 디렉터리 충돌).
FE 리드가 `frontend` 브랜치를 `master`에 merge하거나 다른 이름으로 바꾼 뒤 만든다:
```bash
git push origin origin/master:refs/heads/frontend/dev
```

**Q. 이슈를 잘못 만들었다.**
Jira에서 직접 정리한다. 자동화는 이슈를 삭제·수정하지 않는다.

## 7. 팀 공지문 (복사해서 쓰기)

```text
[공지] Jira·브랜치·MR 규칙 (2026-09-10부터)

1. 작업 전 Jira 이슈를 만듭니다. Claude Code를 쓰면 요청만 하세요. Claude가 이슈·브랜치·커밋까지 만듭니다.
2. 브랜치 이름: <파트>/<type>/S15P21A405-<번호>-<설명>
   예) backend/feat/S15P21A405-57-nearby-users
3. MR target은 파트 dev 브랜치입니다: frontend/dev, backend/dev, data/dev
   (master로 올리면 Jira가 자동으로 안 닫힙니다)
4. MR이 dev로 merge되면 Jira 이슈가 자동으로 "완료"가 됩니다. 손으로 바꾸지 않아도 됩니다.
5. 자동화는 이슈를 만들어 주지는 않습니다. push만으로는 아무 일도 일어나지 않습니다.

자세한 내용: docs/TEAM_WORKFLOW.md
```
