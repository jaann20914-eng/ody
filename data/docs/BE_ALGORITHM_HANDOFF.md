# 주변 탐색 · 출발-도착 여정 알고리즘 — Backend 전달

작성 2026-09-11 · Jira **S15P21A405-217** · 대응 BE 이슈 **S15P21A405-59**(기준점 주변 탐색) · **S15P21A405-61**(두 곡 사이 경로)
결정 근거 **D12**(구현 주체 = Backend) · **D3**(먼 곡도 항상 잇는다) · **D10**(여정 기본 = 축 통로) · **D9**(pgvector)

이 문서 하나로 두 기능을 Spring 에서 구현할 수 있게 쓴다. data 트랙은 DB 적재까지 책임지고 API 를 제공하지 않는다.
알고리즘 원본은 삭제된 Python 참조 구현이며 git 이력에 남아 있다.

```bash
git show da646f6^:data/retrieval/neighbors.py      # 주변 탐색
git show da646f6^:data/retrieval/journey.py        # 여정 (축 통로 DP · linear)
git show da646f6^:data/retrieval/postprocess.py    # 후처리 규칙
```

---

## 0. 한 문단 요약

곡은 16차원 좌표를 갖는다(`music.location vector(16)`, PCA-16). **주변 탐색**은 그 공간에서 L2 거리 최근접을 뽑고
후처리 규칙(같은 녹음 접기 · 아티스트 상한 · 길이)으로 거른다. **출발-도착 여정**은 A→B 직선을 n등분한 지점마다
후보를 뽑아, 걸음이 짧고 직선에서 덜 벗어나는 곡 열을 Viterbi DP 로 고른다. 두 기능 모두 pgvector 질의 + 애플리케이션 로직이고
새로운 저장소나 서비스가 필요 없다.

---

## 1. 전제 — DB 에 있는 것과 없는 것

적재 완료 상태는 `specs/18_db_ingest/spec.md` 다.

| 테이블 | 행 수 | 쓰는 컬럼 |
|---|---|---|
| `music` | 6,624,399 | `id`(1..6,624,399) · `mbid` · `title` · `artist` · `duration`(초, INT) · `location vector(16)` |
| `genre` / `music_genre` | 29 / 71,285 | 장르 표시용. 곡 66,036개(전체의 1.0%)만 링크가 있다 |
| `map_sample` | 1,094 | 1레이어 첫 화면(스펙 16) |

인덱스 3개: `music_location_hnsw_idx`(16차원 L2, `vector_l2_ops`) · `music_l1_gist`(`point(pc1,pc2)`, 421 MB) · `music_l2_gist`(`point(pc3,pc4)`, 421 MB).

### 참조 구현에는 있었지만 DB 에는 없는 것

| 참조 구현 | DB | BE 가 쓸 대체 |
|---|---|---|
| `serve_mask`(제외 곡 마스크) | 없음 | **불필요**. 적재 단계에서 `excluded` 곡을 아예 넣지 않았다. `music` 전 행이 서빙 대상이다 |
| `canonical` 코드(같은 녹음 그룹 id) | 없음 | 거리 `< τ_dup` **또는** `(artist, title)` 정규화 키 일치로 같은 녹음을 판정한다 |
| `n_submissions`(허브 판정) | 없음 | **불필요**. 허브 페널티는 규칙에서 OFF 다 |
| `flag_*`(후순위 표시) | 없음 | 1차에서는 후순위 정렬을 생략한다. v2.2 번들에서 컬럼이 생기면 그때 붙인다 |

정규화 키는 `lower(trim(title))` + `lower(trim(artist))` 로 충분하다. 둘 중 하나가 NULL·빈 문자열이면 키를 만들지 않고 거리 판정만 쓴다
(적재 시 제목이 빈 곡 3,977개가 있다).

---

## 2. 공통 상수

값의 유일한 출처는 `data/serving/v2.1-pca16/postprocess_rules.json` 이다. 하드코딩하지 말고 설정으로 빼서 번들 교체 때 같이 바꾼다.

| 이름 | 값 | 뜻 | 근거 |
|---|---|---|---|
| `tau_dup` | **1.6624** | 이 거리 미만은 같은 녹음으로 보고 접는다 | 다른 곡 최근접 p1. 이 값에서 다른 곡 손실 1.00%, 같은 녹음 61.2% 접힘 |
| `artist_cap` | **3** | 결과 안 같은 아티스트 최대 곡 수 | top-10 최다 아티스트 p90 = 3 |
| `tau_far` | **4.912** | 마지막 이웃 거리가 이보다 크면 "유사도 낮음" 표시 | 무작위 쿼리 nn10 p90 |
| `length_range_s` | **30 ~ 1200** | 이 밖의 길이는 결과에서 뺀다 | 지도의 1.755% |
| `hub_penalty` | **OFF** | 적용하지 않음 | 상위 1% 곡 슬롯 점유 2.80%(기준 5%) |
| 여정 먼 곡 기준 | **10.7** | 끝점 거리가 이보다 크면 `far: true` | 멜론 정답쌍 거리 median |

거리는 전부 **L2**(`<->`, `vector_l2_ops`)다. 코사인·내적으로 바꾸면 위 임계값이 전부 무의미해진다.

거리 눈금(숫자를 읽을 때):

```text
0.0        같은 파일
< 1.0      같은 녹음의 다른 제출본
1.66       τ_dup — 여기 미만은 접는다
2.3 ~ 4.2  잘 나온 top-10 의 10위 거리
4.91       τ_far — 넘으면 "유사도 낮음"
10.7       플레이리스트 정답쌍 median
~15.7      무작위 두 곡
```

---

## 3. 주변 탐색 (S15P21A405-59)

### 3.1 입력·출력

입력은 둘 중 하나다.

- 곡 기준: `musicId`(또는 `mbid`), `k`(기본 10)
- 임의 좌표 기준: 16차원 좌표 `q`, `k`. 지도에서 사용자가 찍은 점, 사용자 온보딩 좌표가 여기 해당한다.

출력: 곡 `k`개(id·mbid·title·artist·dist) + `lowSimilarity` 플래그.

### 3.2 SQL

```sql
-- 1) 질의 좌표를 먼저 읽는다 (곡 기준일 때만)
SELECT location FROM music WHERE id = :id;

-- 2) 후보를 넉넉히 뽑는다. 후처리가 걸러내므로 k 가 아니라 100 이다.
SELECT id, mbid, title, artist, duration, location, location <-> :qvec AS dist
FROM music
WHERE id <> :id
ORDER BY location <-> :qvec
LIMIT 100;
```

`:qvec` 은 `[x1,x2,...,x16]` 형태의 문자열을 `vector` 로 캐스팅한 바인드 파라미터다.
실측 13.9 ms(HNSW, warm, `LIMIT 10` 기준 — `output/map_layer_bench_2026-09-11.json`). `LIMIT 100` 은 이보다 조금 더 든다.

### ⚠️ 함정 1 — 질의 벡터를 서브쿼리로 넘기지 마라

```sql
-- 금지
SELECT id FROM music ORDER BY location <-> (SELECT location FROM music WHERE id = :id) LIMIT 10;
```

실행계획에서 `InitPlan` 으로 들어가 HNSW 가 그 값을 쓰지 못한다. 2026-09-10 실측에서 **recall 0.0000**,
자기 자신(거리 0) 대신 거리 23.3 짜리가 1위로 나왔다. 오류가 아니라 조용히 틀린 답이라 더 위험하다.
좌표를 먼저 읽어 바인드 파라미터로 넘기면 recall 0.9995 다.

### ⚠️ 함정 2 — pgvector 0.7.0 은 필터를 걸면 덜 반환한다

0.7.0 에는 iterative index scan 이 없다. HNSW 가 `ef_search` 개 후보를 먼저 뽑고 그 다음 `WHERE` 를 적용하므로,
선택도 높은 조건(장르·한국 곡 등)을 걸면 `LIMIT 10` 을 요청해도 10개보다 적게 나온다. 대응 순서는
① 자주 쓰는 조건에 부분 인덱스 → ② `SET LOCAL hnsw.ef_search = 200` → ③ 0.8.0 이상 상향(인프라 결정)이다.
**후처리 조건은 SQL 에 넣지 말고 애플리케이션에서 걸어라.** 그래서 후보를 100개 뽑는다.

### 3.3 후처리 — 판정 순서

참조 구현 `postprocess.apply_rules` 의 순서를 그대로 옮긴 것이다. **순서를 바꾸면 결과가 달라진다.**
후보는 거리 오름차순으로 들어오고, 앞에서부터 하나씩 보며 `kept` 에 채운다.

```text
kept = []                    # 결과
keptKeys = {}                # 이미 담은 (artist,title) 정규화 키
artistCount = {}             # 아티스트별 담은 수

for cand in 후보(거리 오름차순):
    1. cand.id == query.id                            -> 건너뛴다
    2. duration 이 있고 30 <= duration <= 1200 아니면  -> 건너뛴다
    3. dist < tau_dup (1.6624)                        -> 건너뛴다   # 쿼리와 같은 녹음
    4. cand 의 키가 keptKeys 에 있으면                 -> 건너뛴다   # 앞선 이웃과 같은 녹음
    5. cand 의 키가 쿼리의 키와 같으면                  -> 건너뛴다   # 제목·아티스트가 같은 다른 제출본
    6. artistCount[cand.artist] >= 3                  -> 건너뛴다
    담는다. keptKeys·artistCount 갱신.
    len(kept) == k 이면 멈춘다.

lowSimilarity = (kept 가 비었거나 kept 마지막 거리 > tau_far 4.912)
```

- 임의 좌표 기준 질의에는 1·3·5 단계가 없다(쿼리 곡이 없으므로). 나머지는 같다.
- 100개를 다 보고도 `k`개를 못 채우면 `ef_search` 를 올려 다시 뽑는다. 그래도 모자라면 있는 만큼 반환하고
  `lowSimilarity: true` 로 표시한다. 규칙을 풀어서 채우지 않는다.

### 3.4 수용 기준

| | 기준 | 확인 방법 |
|---|---|---|
| AC-N1 | 같은 (artist,title) 키가 결과에 두 번 나오지 않는다 | 무작위 200곡 질의 결과 집계 |
| AC-N2 | 같은 아티스트가 4곡 이상 나오지 않는다 | 같은 질의 결과 집계 |
| AC-N3 | 거리 1.6624 미만인 곡이 결과에 없다 | 같은 질의 결과 집계 |
| AC-N4 | p95 ≤ 50 ms (커넥션 풀 기준) | 200회 질의 지연 분포 |
| AC-N5 | 10위 거리 > 4.912 인 질의는 `lowSimilarity: true` | 같은 질의 결과 |

---

## 4. 출발-도착 여정 (S15P21A405-61)

### 4.1 왜 축 통로인가

곡 x 를 A→B 축에 대해 두 값으로 본다.

```text
u = (B − A) / |B − A|
진행도  p = ((x − A) · u) / |B − A|     # A 에서 0, B 에서 1
축 이탈 r = ‖(x − A) − p·(B − A)‖       # 축에서 옆으로 벗어난 거리
```

역은 진행도 구간(층)마다 하나씩 고르고, 열 전체의 비용을 최소화한다.

```text
비용 = Σ(인접 역 거리)² + λ·Σ(역의 축 이탈)²        λ = 2.0
```

걸음²이 이어짐을 짧게 유지하고, 축이탈²이 A→B 방향에서 벗어나지 않게 붙든다.
직선 보간(`linear`)은 보간 지점마다 **독립으로** 최근접을 고르기 때문에 연속한 두 역이 실제로 서로 이웃인 비율이 27% 에 그친다.

| 방식 | 인접 역 거리 median (p50) | 진행도 역행 | 규칙 위반 |
|---|---|---|---|
| 직선 보간 `linear` | 3.43 | 40쌍 중 21쌍 | 0 |
| 축 통로 DP `axis` | **2.95** | **0** | 0 |

40쌍 실측은 `output/bench_journey_v2.1-pca16.json` 이다. **기본 모드는 `axis`**(D10). `linear` 는 비교·폴백용으로 남긴다.

참고: 정성 확인 때 나온 "인접 역이 서로 kNN 이웃인 비율 27% → 100%" 수치는 kNN 그래프 간선을 **전이 제약으로 강제한** 실험 변형(`docs/qual_journey.md`)의 것이다.
여기 적는 `axis` 는 그 제약 없이 통로 + 비용만 쓴다. BE 는 kNN 그래프를 적재하지 않았으므로 그 변형을 구현할 수 없고, 할 필요도 없다.

### 4.2 역 수 (D3)

먼 곡도 항상 잇는다. 끝점 거리 `L = ‖B − A‖` 에 따라

```text
L <= 10.7   ->  n = 10
L >  10.7   ->  n = clamp(round(10 + (L − 10.7)), 10, 20)
far = (L > 10.7)
```

`far` 는 응답에 실어 FE 가 "많이 떨어진 두 곡입니다" 를 표시하게 한다. 거리가 멀다고 거절하지 않는다.

### 4.3 층 후보 뽑기 — 전곡 스캔을 pgvector 질의로 바꾼다

참조 구현은 660만 곡 전부의 p·r 을 계산해 통로(`r ≤ R`, 진행도 구간)를 만들었다. BE 는 그럴 필요가 없다.
직선 위 k번째 지점을 `c_k = A + t_k·(B − A)`, `t_k = k/(n+1)` 이라 하면

```text
‖x − c_k‖² = L²·(p − t_k)² + r²
```

즉 **`c_k` 에 가까운 곡 = 그 층의 진행도에 있고 축 이탈이 작은 곡**이다. 통로 스캔 대신 HNSW 최근접 질의로 같은 후보 집합을 얻는다.

```sql
-- 층마다 한 번. n=10 이면 10회.
SELECT id, mbid, title, artist, duration, location
FROM music
ORDER BY location <-> :ck
LIMIT 200;
```

층당 200개면 충분하다(참조 구현의 층 상한은 400, 축 이탈 작은 순). 받은 뒤 애플리케이션에서:

1. `p`, `r` 을 계산한다.
2. `p <= 0` 또는 `p >= 1` 인 곡은 버린다(A 뒤 · B 너머).
3. A·B 자신과 A·B 와 같은 녹음(키 일치 또는 거리 < τ_dup)인 곡을 버린다.
4. `duration` 이 30~1200 밖이면 버린다.
5. 남은 곡이 30개 미만인 층이 있으면 그 층만 `LIMIT` 을 2배로 올려 다시 뽑는다(최대 2회). 그래도 비면 그 층을 버리고 `n` 을 1 줄인다.

### 4.4 DP (Viterbi)

층 1..n 을 지나는 최소비용 경로를 구한다. 시작은 A, 끝은 B 다.

```text
cost[0][A] = 0,  p(A) = 0
각 층 k 에 대해:
    for v in 층k:
        cost[k][v] = min over u in 층(k-1) of
                        cost[k-1][u] + step(u,v)²
                        단 step(u,v) >= tau_dup  이고  p(v) > p(u)  인 u 만
                     + lambda * r(v)²                 # lambda = 2.0
        back[k][v] = argmin u
마지막에 B 로 한 번 더 전이한다 (p(B) = 1, 같은 두 제약 적용).
역추적해서 경로를 얻는다.
```

- `step(u,v)` 는 두 좌표의 L2 거리다. 층 간 전이 행렬은 200×200 이고 층이 10개면 40만 번의 16차원 거리 계산이다. Java 에서 수십 ms 다.
- **`step < τ_dup` 인 전이를 금지**하는 것이 핵심이다. 막지 않으면 같은 녹음의 다른 제출본으로 제자리걸음하는 경로가 나온다.
- **`p(v) > p(u)` 제약도 빼면 안 된다.** 층 후보를 HNSW 최근접으로 뽑으면 이웃한 층의 후보 집합이 겹친다(참조 구현은 진행도 구간으로 잘라서 안 겹쳤다).
  제약 없이 돌리면 같은 곡이 두 역에 나오고 진행도가 역행한다 — 2026-09-11 예시 생성에서 실제로 나왔다.
  이 제약 하나로 역 중복과 역행이 동시에 사라진다.
- 어떤 층에서도 유한한 비용이 없으면 실패다. 4.3-5 의 완화를 한 번 더 적용하고, 그래도 안 되면 `linear` 로 폴백한다.

### 4.5 규칙 위반 복구

DP 가 끝난 뒤 경로(양 끝 제외)에 후처리 규칙을 검사한다. 위반이 있으면 **고치고 다시 푼다**(최대 8회).

| 위반 | 복구 |
|---|---|
| 같은 녹음이 두 번 등장 | 뒤에 나온 **그 곡만** 후보에서 제외하고 재실행 |
| 같은 아티스트가 4곡 이상 | **그 아티스트 전체**에 비용 `+1e4` 를 더하고 재실행 |

아티스트를 행 단위로 막으면 DP 가 같은 아티스트의 다른 곡을 계속 집어 수렴하지 않는다(참조 구현 실측).
벌점은 유한해서, 그 아티스트밖에 없는 통로도 막히지 않는다.

### 4.6 `linear` 모드 (폴백·비교용)

```text
for k in 1..n:
    c_k = A + (k/(n+1))·(B − A)
    아직 쓰지 않은 곡 중 c_k 에 가장 가까운 곡 하나를 고른다
    그 곡과 같은 (artist,title) 키인 곡을 이후 후보에서 막는다
```

SQL 은 4.3 과 같고 `LIMIT` 만 20이면 된다. 진행도가 역행할 수 있다(40쌍 중 21쌍) — 알려진 성질이고 결함이 아니다.

### 4.7 응답 스키마

```json
{
  "mode": "axis",
  "endpointDist": 10.46,
  "far": false,
  "nStations": 10,
  "reachable": true,
  "stations": [
    {"rank": 1, "musicId": 123456, "mbid": "...", "title": "...", "artist": "...",
     "distFromPrev": 2.29, "progress": 0.091}
  ]
}
```

`stations` 는 A·B 를 **포함하지 않는다**. FE 가 A + stations + B 로 그린다.
`reachable: false` 면 `stations` 는 빈 배열이다. D3 대로 정상 입력에서 여기 오면 안 된다 — 로그를 남긴다.

### 4.8 파라미터

| 이름 | 값 | 설명 |
|---|---|---|
| `LAMBDA_OFF_AXIS` | 2.0 | 축 이탈 벌점. 크면 직선에 붙고 걸음이 커진다. λ=0.5·1·2 가 같은 경로였다(실측) |
| 층당 후보 | 200 | 참조 구현 400. 지연·품질 맞바꿈 지점 |
| 층 최소 후보 | 30 | 이보다 적으면 후보를 더 뽑는다 |
| `MAX_REPAIR` | 8 | 규칙 위반 재시도 상한 |
| `ARTIST_PENALTY` | 1e4 | 상한 초과 아티스트 벌점 |

예상 지연: 층 질의 10회 × 14 ms ≈ 140 ms + DP 수십 ms. 참조 구현(전곡 스캔, Python)이 p95 1.54초였으므로
목표 p95 2초는 여유 있게 든다.

### 4.9 수용 기준

| | 기준 | 확인 방법 |
|---|---|---|
| AC-J1 | 무작위 40쌍 전부 `reachable: true` | 40쌍 호출 |
| AC-J2 | `axis` 모드에서 진행도가 단조 증가한다 | 같은 40쌍의 `progress` 수열 |
| AC-J3 | 인접 역 거리가 전부 ≥ 1.6624 | 같은 40쌍 |
| AC-J4 | 같은 아티스트 4곡 이상·같은 녹음 중복 0건 | 같은 40쌍 |
| AC-J5 | p95 ≤ 2초 | 같은 40쌍 지연 분포 |
| AC-J6 | 끝점 거리 > 10.7 인 쌍이 `far: true` 이고 역이 10~20개 | 먼 쌍 포함해 측정 |

---

## 5. BE 가 직접 돌릴 수 있는 점검

### 5.1 인덱스와 좌표가 살아 있는지

```sql
SELECT count(*) FROM music;                                  -- 6624399
SELECT count(*) FROM music WHERE location IS NULL;           -- 0
SELECT indexname FROM pg_indexes WHERE tablename = 'music';  -- HNSW 인덱스가 있어야 한다
```

### 5.2 서브쿼리 함정 재현 (한 번 보고 나면 안 밟는다)

```sql
-- 틀린 쪽: 자기 자신이 1위로 안 나온다
SELECT id, location <-> (SELECT location FROM music WHERE id = 1) AS d
FROM music ORDER BY location <-> (SELECT location FROM music WHERE id = 1) LIMIT 3;

-- 맞는 쪽: 1번 곡이 거리 0 으로 1위
SELECT location FROM music WHERE id = 1;   -- 결과를 :qvec 으로 넘긴다
SELECT id, location <-> :qvec AS d FROM music ORDER BY location <-> :qvec LIMIT 3;
```

### 5.3 후처리 전후 비교

같은 질의를 후처리 없이 / 있이 각각 200회 돌려 ① 같은 녹음 중복 건수 ② 같은 아티스트 4곡 이상 질의 수를 센다.
참조 구현 실측은 후처리 후 중복률 0, 도배율 0 이었다(전 0.029 / 0.044).

### 5.4 참조 구현과 대조가 필요하면

data 트랙이 같은 입력에 대한 Python 참조 출력(골든)을 만들어 줄 수 있다. `serving/v2.1-pca16` 번들과 좌표 parquet 이 있는 로컬에서
돌리는 일이라 BE 쪽에서는 재현할 수 없다. 필요하면 S15P21A405-217 에 코멘트로 요청하면 된다.

---

## 6. 바뀌면 같이 바꿔야 하는 것

- 번들이 `v2.2-pca16` 으로 올라가면 **길이 규칙이 60~360초로 바뀐다**(D1). 임계값을 설정에서 읽고 있으면 값만 교체하면 된다.
- v2.2 에는 `flag_instrumental` 이 생긴다. 3.3 의 후순위 정렬을 그때 붙인다.
- 좌표가 바뀌는 버전(major)은 `music.location` 재적재 + HNSW 재빌드가 필요하다. τ 값들도 그 번들의 `postprocess_rules.json` 을 다시 읽어야 한다.

---

출처: Kakao Entertainment, melon (www.melon.com) · MLHD+ (MetaBrainz Foundation) · MusicBrainz canonical dump 2026-08-17
