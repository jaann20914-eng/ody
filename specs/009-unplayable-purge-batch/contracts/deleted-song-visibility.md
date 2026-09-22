# 계약 — 곡이 삭제되면 API 에서 어떻게 보이나

**Date**: 2026-09-22 | **소비자**: 프론트엔드 (FE1 Exploration · FE2 Service)

이 배치는 **새 엔드포인트를 만들지 않고 응답 형태도 바꾸지 않는다.** 다만 곡이 사라지므로 기존 응답에서 관찰되는 것이 달라진다. 그것만 적는다.

## 곡이 사라진 뒤의 각 경로

| 경로 | 삭제 전 | 삭제 후 |
| --- | --- | --- |
| `GET /api/music/search` | 이미 제외 (`NOT is_unplayable`) | 변화 없음 |
| `GET /api/music/major` | 이미 제외 | 변화 없음 |
| `GET /api/music/detail?id=` | 200 + `videoId: "none"` | **404 MUSIC_NOT_FOUND** |
| `GET /api/music/nearby?id=` | 200 | **404** |
| `POST /api/music/videoid` | `items` 에 `videoId: "none"` | **`items` 에서 누락** (예외 아님, 기존 관례) |
| `GET /api/music/journey` | 정거장에 포함될 수 있음 | 후보에서 사라짐 |
| 지도 대표곡 | 포함 | 재생성 전까지 **최대 117개 빈 자리**, 재생성 후 0 |

검색·지도는 이미 제외하고 있었으므로 **사용자가 새로 마주치는 변화는 곡 상세·주변 탐색의 404 와 일괄 조회의 누락**이다.

## ⚠️ 미해결 — 일괄 조회 누락이 프론트에서 잘못 읽힌다 (D-Gone)

`POST /api/music/videoid` 에서 곡이 누락되면 프론트 BFF 라우트가 이렇게 받는다.

```ts
// frontend/src/app/bff/music/[id]/video-id/route.ts:54
const raw = data.items?.find((v) => v.musicId === musicId)?.videoId ?? null;
//                                                              ^^^^^^^ 누락 → null → unsearched
```

`unsearched` 는 **"아직 안 찾아봄"** 이라 결과가 이렇게 된다.

- 존재하지 않는 곡에 "재생 준비 중 · 잠시 후 다시 눌러 주세요"가 영원히 표시된다
- `retryable: true` 라 누를 때마다 `retry()` 가 `staleTime` 30분을 무시하고 재조회를 쏜다. 백엔드는 매번 같은 빈 답을 준다
- 신고 안내(`SONG-04`)로 가는 분기도 안 탄다 — 그건 `notFound` 전용이다

**이것이 배치 가동의 선행 조건이다.** 노션 「삭제된 곡 상태 — BE 명시 vs FE 해석」 물음이 발행돼 있고 BE2 는 **FE 해석안(누락 = `notFound`)** 을 권고했다 — 라우트 한 줄로 세 증상이 다 제자리로 간다.

**코드 작성과 배치 구현은 이 답과 무관하게 진행한다.** 스케줄을 켜는 시점만 이 합의에 걸려 있다.

## 호환성

- 깨는 변경 없음. 필드·타입·경로가 그대로다
- 배포 순서 제약 없음 — 배치를 켜지 않으면 아무것도 사라지지 않는다
- 되돌리기: **코드 롤백으로는 삭제된 곡이 돌아오지 않는다.** 스케줄을 끄면 더 지워지지 않을 뿐이다. 복구는 카탈로그 재적재뿐이다
