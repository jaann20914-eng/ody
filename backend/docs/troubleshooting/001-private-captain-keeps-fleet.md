# 001. 인솔자가 비공개로 바꿔도 따라오던 사람들이 계속 붙어 있다

- 커밋: `93f4597`(1차) · 이번 브랜치(등록 직후 재확인, 커밋 후 해체, 정원 동시 테스트)
- 날짜: 2026-12-10

## 증상

공개 설정은 "내 위치·재생을 남에게 보이지 않게" 하는 스위치다. 그런데 따라가기(선단)에서는 두 군데가 열려 있었다.

1. 인솔자가 비공개로 바꿔도 **이미 따라오던 사람은 그대로** 인솔자의 곡 이동과 재생을 받았다.
2. 비공개 사용자도 지도에서 누르면 **새로 따라갈 수 있었다**.

## 원인

- `UserService.updatePublicVisibility`가 DB 값만 바꿨다. 실시간 모듈(realtime 프로필)은 그 변화를 알 길이 없었다.
- `RideService.mount`는 접속·정원·줄줄이 금지만 보고 공개 여부는 보지 않았다.

사용자 모듈은 실시간 모듈에 의존할 수 없다(실시간은 프로필로 켜고 끄는 별도 모듈). 그래서 직접 호출 대신 **이벤트**로 알렸다.

## 해결 1 — 비공개 전환 시 해체, 탑승 시 확인 (`93f4597`)

| 위치 | 변경 |
|---|---|
| `UserService` | 공개 설정 저장 뒤 `UserVisibilityChanged(email, isPublic)` 발행 |
| `RideVisibilityListener` (realtime) | 비공개로 바뀌면 `disband(CAPTAIN_ENDED)` — 따라오던 사람은 재연결 대기 없이 바로 하차 (`CAPTAIN_LEFT`는 화면이 재연결을 기다림) |
| `RideService.mount` | 인솔자가 비공개(또는 계정 없음)면 Lua 등록 전에 `RIDE_CAPTAIN_PRIVATE`(403) |

## 남은 틈 — 확인과 등록 사이

1차 수정 뒤에도 순서가 이렇게 겹치면 비공개 인솔자에게 한 명이 붙어 남는다.

```
탑승자 A                         인솔자 C
1. 공개 확인 → 공개
                                 2. 비공개 저장
                                 3. 선단 해체 (A는 아직 없음)
4. Lua 등록 → 성공  ← 비공개 C에게 붙음
```

확인(DB)과 등록(Redis)이 서로 다른 저장소라 한 번에 묶을 수 없다.

## 해결 2 — 등록 직후 한 번 더 확인 + 커밋 뒤 해체

- `mount`: Lua 등록이 성공한 직후 공개 여부를 **다시** 읽는다. 비공개면 등록을 되돌리고 403.
- `RideVisibilityListener`: `@TransactionalEventListener(AFTER_COMMIT, fallbackExecution = true)` — 비공개 값이 **저장된 뒤에만** 해체한다.

두 순서가 모두 닫힌다.

| 비공개 저장 시점 | 결과 |
|---|---|
| 재확인보다 먼저 | 재확인에서 걸려 등록을 되돌림 |
| 재확인보다 나중 | 해체는 저장 뒤에 일어나고, 그때 A는 이미 등록돼 있으므로 함께 풀림 |

## 검증

| 테스트 | 내용 |
|---|---|
| `RideServiceTests.privateCaptainIsRejectedBeforeMount` | 비공개 인솔자 → Lua 등록 전에 거부 |
| `RideServiceTests.unknownCaptainIsTreatedAsPrivate` | 계정 없음 → 거부 |
| `RideServiceTests.captainWentPrivateDuringMountIsUndone` | 첫 확인 공개·재확인 비공개 → 등록 되돌림, 자리 이동·재생 기록 없음 |
| `RideServiceTests.captainGoingPrivateDisbands` | 비공개 전환 → 따라오던 사람에게 `RIDE_ENDED(CAPTAIN_ENDED)` |
| `RideServiceTests.goingPublicLeavesRideAlone` | 공개 전환은 선단에 손대지 않음 |
| `UserVisibilityServiceTests` | 공개 설정 변경 시 이벤트 발행, 잘못된 입력이면 발행 안 함 |

## 같이 추가한 것 — 마지막 한 자리 동시 탑승

정원(20) 확인과 등록이 `ride-mount.lua` 한 스크립트 안에 있어 원자적이라는 설명에, 그동안 **동시 요청 테스트가 없었다**(순차 탑승 정원 테스트뿐).

`RideMountRedisIntegrationTests.lastSeatGoesToExactlyOne` (실제 Redis, `RUN_REDIS_INTEGRATION=true`)
- 19명을 먼저 태우고, 30명을 `CyclicBarrier`로 동시에 출발 → **정확히 1명 OK, 29명 FULL**
- 10회 반복, 매 회 인원수 20·거부된 사람에게 등록 없음 확인

## 남은 한계

- 재확인과 해체 사이는 짧은 순간 겹칠 수 있다(등록 → 해체까지 수 ms). 그 사이 위치 이벤트가 한 번 갈 수 있다.
- 이벤트는 같은 프로세스 안에서만 전달된다. 실시간 서버를 따로 띄우면 Redis Pub/Sub 등으로 옮겨야 한다.
