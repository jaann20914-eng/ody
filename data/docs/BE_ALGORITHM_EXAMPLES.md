# 주변 탐색 · 여정 예시 (v2.1-pca16, 6,624,399곡)

문서 `data/docs/BE_ALGORITHM_HANDOFF.md` 의 절차를 그대로 돌린 결과다. pgvector 대신 정확 kNN 을 썼고 후보 집합 정의·후처리·DP 는 문서와 같다.

임계값 τ_dup 1.6624 · artist_cap 3 · τ_far 4.912 · 길이 30~1200s


---

## 1. 주변 탐색 (top-10)


### Q1 [발라드(국내)] 성시경 — 거리에서

- 쿼리: [성시경 — 거리에서](https://www.youtube.com/results?search_query=%EC%84%B1%EC%8B%9C%EA%B2%BD+%EA%B1%B0%EB%A6%AC%EC%97%90%EC%84%9C) · 길이 280s
- 후보 100 → 후처리 후 10곡, 10위 거리 2.34 → lowSimilarity **false**

| # | 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|
| 1 | 1.74 | 玉置浩二 — HAPPY BIRTHDAY～愛が生まれた～ | - | [YouTube](https://www.youtube.com/results?search_query=%E7%8E%89%E7%BD%AE%E6%B5%A9%E4%BA%8C+HAPPY+BIRTHDAY%EF%BD%9E%E6%84%9B%E3%81%8C%E7%94%9F%E3%81%BE%E3%82%8C%E3%81%9F%EF%BD%9E) |
| 2 | 1.93 | Os Mutantes — Tecnicolor | - | [YouTube](https://www.youtube.com/results?search_query=Os+Mutantes+Tecnicolor) |
| 3 | 2.01 | Pete „Wyoming" Bender — Ich habe diese Frau geliebt | - | [YouTube](https://www.youtube.com/results?search_query=Pete+%E2%80%9EWyoming%22+Bender+Ich+habe+diese+Frau+geliebt) |
| 4 | 2.11 | Rebecca Wright & Donald McKay — Highland Harry | - | [YouTube](https://www.youtube.com/results?search_query=Rebecca+Wright+%26+Donald+McKay+Highland+Harry) |
| 5 | 2.14 | Jacob Dinesen — Long Run | - | [YouTube](https://www.youtube.com/results?search_query=Jacob+Dinesen+Long+Run) |
| 6 | 2.21 | Magda Andersson & Helhjärtat — Min bror | - | [YouTube](https://www.youtube.com/results?search_query=Magda+Andersson+%26+Helhj%C3%A4rtat+Min+bror) |
| 7 | 2.27 | Jane Birkin; Serge Gainsbourg — Dépressive | - | [YouTube](https://www.youtube.com/results?search_query=Jane+Birkin%3B+Serge+Gainsbourg+D%C3%A9pressive) |
| 8 | 2.30 | Jill Johnson — Himlen är oskyldigt blå | - | [YouTube](https://www.youtube.com/results?search_query=Jill+Johnson+Himlen+%C3%A4r+oskyldigt+bl%C3%A5) |
| 9 | 2.32 | Chris de Burgh — On a Christmas Night | - | [YouTube](https://www.youtube.com/results?search_query=Chris+de+Burgh+On+a+Christmas+Night) |
| 10 | 2.34 | Sophie B. Hawkins — Lose Your Way | - | [YouTube](https://www.youtube.com/results?search_query=Sophie+B.+Hawkins+Lose+Your+Way) |

### Q2 [댄스(국내)] 이정현 — 와

- 쿼리: [이정현 — 와](https://www.youtube.com/results?search_query=%EC%9D%B4%EC%A0%95%ED%98%84+%EC%99%80) · 길이 212s
- 후보 100 → 후처리 후 10곡, 10위 거리 3.74 → lowSimilarity **false**

| # | 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|
| 1 | 3.09 | M — I'm No Angel | - | [YouTube](https://www.youtube.com/results?search_query=M+I%27m+No+Angel) |
| 2 | 3.43 | Flash Bang Grenada — Good Cop, Bad Cop | - | [YouTube](https://www.youtube.com/results?search_query=Flash+Bang+Grenada+Good+Cop%2C+Bad+Cop) |
| 3 | 3.50 | Prizna — Fire (feat. The Demolition Man) (Urban Shakedown remix) | - | [YouTube](https://www.youtube.com/results?search_query=Prizna+Fire+%28feat.+The+Demolition+Man%29+%28Urban+Shakedown+remix%29) |
| 4 | 3.50 | Verde Amarelo — Vibrando Com a Seleção | - | [YouTube](https://www.youtube.com/results?search_query=Verde+Amarelo+Vibrando+Com+a+Sele%C3%A7%C3%A3o) |
| 5 | 3.51 | Hazell Dean — E.S.P. (Extra Sensual Persuasion) (Extended Version) | - | [YouTube](https://www.youtube.com/results?search_query=Hazell+Dean+E.S.P.+%28Extra+Sensual+Persuasion%29+%28Extended+Version%29) |
| 6 | 3.64 | Erick Jaimez — Erick Jaimez - Ladron | - | [YouTube](https://www.youtube.com/results?search_query=Erick+Jaimez+Erick+Jaimez+-+Ladron) |
| 7 | 3.66 | Roger — Thrill Seekers | - | [YouTube](https://www.youtube.com/results?search_query=Roger+Thrill+Seekers) |
| 8 | 3.66 | Zini & Kantini — Kick Ass | - | [YouTube](https://www.youtube.com/results?search_query=Zini+%26+Kantini+Kick+Ass) |
| 9 | 3.73 | Ziko — Audio Pressure | - | [YouTube](https://www.youtube.com/results?search_query=Ziko+Audio+Pressure) |
| 10 | 3.74 | Salt-N-Pepa Vs․ Armand Van Helden — Push It VS I Want Your Soul | - | [YouTube](https://www.youtube.com/results?search_query=Salt-N-Pepa+Vs%E2%80%A4+Armand+Van+Helden+Push+It+VS+I+Want+Your+Soul) |

### Q3 [록/메탈(해외)] King Krule — Baby Blue

- 쿼리: [King Krule — Baby Blue](https://www.youtube.com/results?search_query=King+Krule+Baby+Blue) · 길이 216s
- 후보 100 → 후처리 후 10곡, 10위 거리 3.03 → lowSimilarity **false**

| # | 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|
| 1 | 2.37 | Jacintha — Don't Smoke in Bed | - | [YouTube](https://www.youtube.com/results?search_query=Jacintha+Don%27t+Smoke+in+Bed) |
| 2 | 2.61 | Eliane Elias — Save Your Love for Me | 재즈 | [YouTube](https://www.youtube.com/results?search_query=Eliane+Elias+Save+Your+Love+for+Me) |
| 3 | 2.63 | Shakey Graves — Chinatown | - | [YouTube](https://www.youtube.com/results?search_query=Shakey+Graves+Chinatown) |
| 4 | 2.82 | Olle Vikström — Bostad | - | [YouTube](https://www.youtube.com/results?search_query=Olle+Vikstr%C3%B6m+Bostad) |
| 5 | 2.88 | Abram Shook — Quiet Side | - | [YouTube](https://www.youtube.com/results?search_query=Abram+Shook+Quiet+Side) |
| 6 | 2.94 | The Hot Sardines — Wake Up in Paris | - | [YouTube](https://www.youtube.com/results?search_query=The+Hot+Sardines+Wake+Up+in+Paris) |
| 7 | 2.97 | The Bony King of Nowhere — Visitor | - | [YouTube](https://www.youtube.com/results?search_query=The+Bony+King+of+Nowhere+Visitor) |
| 8 | 2.98 | Thee Oh Sees — Golden Phones | - | [YouTube](https://www.youtube.com/results?search_query=Thee+Oh+Sees+Golden+Phones) |
| 9 | 3.03 | 鷺巣詩郎 — hand of fate: playback | - | [YouTube](https://www.youtube.com/results?search_query=%E9%B7%BA%E5%B7%A3%E8%A9%A9%E9%83%8E+hand+of+fate%3A+playback) |
| 10 | 3.03 | Revelations — Take Care of Us | - | [YouTube](https://www.youtube.com/results?search_query=Revelations+Take+Care+of+Us) |

### Q4 [랩/힙합(해외)] Drake — Passionfruit

- 쿼리: [Drake — Passionfruit](https://www.youtube.com/results?search_query=Drake+Passionfruit) · 길이 299s
- 후보 100 → 후처리 후 10곡, 10위 거리 3.91 → lowSimilarity **false**

| # | 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|
| 1 | 3.44 | Ta-ku — Color Her Sunshine | 랩/힙합(해외) | [YouTube](https://www.youtube.com/results?search_query=Ta-ku+Color+Her+Sunshine) |
| 2 | 3.56 | Eschaton — Solace | - | [YouTube](https://www.youtube.com/results?search_query=Eschaton+Solace) |
| 3 | 3.72 | Miftah Bravenda — Eglantine | - | [YouTube](https://www.youtube.com/results?search_query=Miftah+Bravenda+Eglantine) |
| 4 | 3.75 | Joji — Time Machine (feat Qi Yama) | - | [YouTube](https://www.youtube.com/results?search_query=Joji+Time+Machine+%28feat+Qi+Yama%29) |
| 5 | 3.77 | Haywyre — Doin Forever | - | [YouTube](https://www.youtube.com/results?search_query=Haywyre+Doin+Forever) |
| 6 | 3.78 | Silvestre — Deptford Bus | - | [YouTube](https://www.youtube.com/results?search_query=Silvestre+Deptford+Bus) |
| 7 | 3.82 | OG Brax — Bouquet de Hoes | - | [YouTube](https://www.youtube.com/results?search_query=OG+Brax+Bouquet+de+Hoes) |
| 8 | 3.87 | Curse — Paralleluniversen | - | [YouTube](https://www.youtube.com/results?search_query=Curse+Paralleluniversen) |
| 9 | 3.90 | Fred again.. — Yasminah (See Your Face Again) | - | [YouTube](https://www.youtube.com/results?search_query=Fred+again..+Yasminah+%28See+Your+Face+Again%29) |
| 10 | 3.91 | H.E.R. — 2 | - | [YouTube](https://www.youtube.com/results?search_query=H.E.R.+2) |

### Q5 [재즈] Wouter Hamel — March, April, May

- 쿼리: [Wouter Hamel — March, April, May](https://www.youtube.com/results?search_query=Wouter+Hamel+March%2C+April%2C+May) · 길이 221s
- 후보 100 → 후처리 후 10곡, 10위 거리 2.51 → lowSimilarity **false**

| # | 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|
| 1 | 2.17 | The O'Jays — Ain't Nothin' Wrong With Good Lovin' | - | [YouTube](https://www.youtube.com/results?search_query=The+O%27Jays+Ain%27t+Nothin%27+Wrong+With+Good+Lovin%27) |
| 2 | 2.30 | Wynton Marsalis — Santa Claus Is Coming to Town | - | [YouTube](https://www.youtube.com/results?search_query=Wynton+Marsalis+Santa+Claus+Is+Coming+to+Town) |
| 3 | 2.41 | Thelonious Monk — Liza (All The Clouds'll Roll Away) | - | [YouTube](https://www.youtube.com/results?search_query=Thelonious+Monk+Liza+%28All+The+Clouds%27ll+Roll+Away%29) |
| 4 | 2.41 | George Gershwin — Liza (All The Clouds'll Roll Away) (from Show Girl) | - | [YouTube](https://www.youtube.com/results?search_query=George+Gershwin+Liza+%28All+The+Clouds%27ll+Roll+Away%29+%28from+Show+Girl%29) |
| 5 | 2.45 | Lloyd Jones — No More Crying | - | [YouTube](https://www.youtube.com/results?search_query=Lloyd+Jones+No+More+Crying) |
| 6 | 2.46 | Shemekia Copeland — Should Have Come Home | - | [YouTube](https://www.youtube.com/results?search_query=Shemekia+Copeland+Should+Have+Come+Home) |
| 7 | 2.47 | Regina Carter — You Took Advantage of Me | - | [YouTube](https://www.youtube.com/results?search_query=Regina+Carter+You+Took+Advantage+of+Me) |
| 8 | 2.48 | Carly Simon — More And More | - | [YouTube](https://www.youtube.com/results?search_query=Carly+Simon+More+And+More) |
| 9 | 2.50 | Bonnie Tyler — Stronger Than a Man | - | [YouTube](https://www.youtube.com/results?search_query=Bonnie+Tyler+Stronger+Than+a+Man) |
| 10 | 2.51 | Dionne Warwick — Make a Little Love to Me | - | [YouTube](https://www.youtube.com/results?search_query=Dionne+Warwick+Make+a+Little+Love+to+Me) |

### Q6 [클래식] Joep Beving — Ab Ovo

- 쿼리: [Joep Beving — Ab Ovo](https://www.youtube.com/results?search_query=Joep+Beving+Ab+Ovo) · 길이 288s
- 후보 100 → 후처리 후 10곡, 10위 거리 2.76 → lowSimilarity **false**

| # | 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|
| 1 | 2.24 | Wear Your Wounds — Invitation | - | [YouTube](https://www.youtube.com/results?search_query=Wear+Your+Wounds+Invitation) |
| 2 | 2.28 | Caleb R.K. Williams — Cripple Crow | - | [YouTube](https://www.youtube.com/results?search_query=Caleb+R.K.+Williams+Cripple+Crow) |
| 3 | 2.38 | Otto A. Totland — Anona | - | [YouTube](https://www.youtube.com/results?search_query=Otto+A.+Totland+Anona) |
| 4 | 2.42 | Lake of Madder — Katsura River | - | [YouTube](https://www.youtube.com/results?search_query=Lake+of+Madder+Katsura+River) |
| 5 | 2.50 | Xu — ghost boy | - | [YouTube](https://www.youtube.com/results?search_query=Xu+ghost+boy) |
| 6 | 2.53 | Cliff Eidelman — Reconcillation | - | [YouTube](https://www.youtube.com/results?search_query=Cliff+Eidelman+Reconcillation) |
| 7 | 2.55 | Jonn Serrie — Century Seasons | - | [YouTube](https://www.youtube.com/results?search_query=Jonn+Serrie+Century+Seasons) |
| 8 | 2.60 | MAINE — I Never Wanted To Write These Words Down For You | - | [YouTube](https://www.youtube.com/results?search_query=MAINE+I+Never+Wanted+To+Write+These+Words+Down+For+You) |
| 9 | 2.67 | Joep Beving — Midwayer | 클래식 | [YouTube](https://www.youtube.com/results?search_query=Joep+Beving+Midwayer) |
| 10 | 2.76 | Otto A. Totland — Neon Dawn | - | [YouTube](https://www.youtube.com/results?search_query=Otto+A.+Totland+Neon+Dawn) |

---

## 2. 출발-도착 여정 (axis 모드)


### 국내 발라드 → 국내 댄스 — 끝점 거리 17.30, far true, 역 17개

- 출발: [성시경 — 거리에서](https://www.youtube.com/results?search_query=%EC%84%B1%EC%8B%9C%EA%B2%BD+%EA%B1%B0%EB%A6%AC%EC%97%90%EC%84%9C)
- 도착: [이정현 — 와](https://www.youtube.com/results?search_query=%EC%9D%B4%EC%A0%95%ED%98%84+%EC%99%80)

| 역 | 진행도 | 앞 곡과 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|---|
| 1 | 0.02 | 2.01 | Pete „Wyoming" Bender — Ich habe diese Frau geliebt | - | [YouTube](https://www.youtube.com/results?search_query=Pete+%E2%80%9EWyoming%22+Bender+Ich+habe+diese+Frau+geliebt) |
| 2 | 0.04 | 2.25 | 玉置浩二 — HAPPY BIRTHDAY～愛が生まれた～ | - | [YouTube](https://www.youtube.com/results?search_query=%E7%8E%89%E7%BD%AE%E6%B5%A9%E4%BA%8C+HAPPY+BIRTHDAY%EF%BD%9E%E6%84%9B%E3%81%8C%E7%94%9F%E3%81%BE%E3%82%8C%E3%81%9F%EF%BD%9E) |
| 3 | 0.05 | 2.21 | Magda Andersson & Helhjärtat — Min bror | - | [YouTube](https://www.youtube.com/results?search_query=Magda+Andersson+%26+Helhj%C3%A4rtat+Min+bror) |
| 4 | 0.11 | 2.59 | Sergio Vallín — Bachata rosa | - | [YouTube](https://www.youtube.com/results?search_query=Sergio+Vall%C3%ADn+Bachata+rosa) |
| 5 | 0.15 | 3.12 | 萧敬腾 — 你 You | - | [YouTube](https://www.youtube.com/results?search_query=%E8%90%A7%E6%95%AC%E8%85%BE+%E4%BD%A0+You) |
| 6 | 0.23 | 3.07 | Lucilla Galeazzi & Peppe Voltarelli — Segreti al chiar di luna (Segredo na luar) | - | [YouTube](https://www.youtube.com/results?search_query=Lucilla+Galeazzi+%26+Peppe+Voltarelli+Segreti+al+chiar+di+luna+%28Segredo+na+luar%29) |
| 7 | 0.25 | 2.87 | Intwine — Happy | - | [YouTube](https://www.youtube.com/results?search_query=Intwine+Happy) |
| 8 | 0.35 | 2.90 | Cama de Gato — Miles | - | [YouTube](https://www.youtube.com/results?search_query=Cama+de+Gato+Miles) |
| 9 | 0.39 | 2.86 | Wombo Orchestra — Like A Buffalo | - | [YouTube](https://www.youtube.com/results?search_query=Wombo+Orchestra+Like+A+Buffalo) |
| 10 | 0.43 | 2.55 | Feist — My Moon My Man | - | [YouTube](https://www.youtube.com/results?search_query=Feist+My+Moon+My+Man) |
| 11 | 0.56 | 3.09 | The Feeling — Mr. Grin | - | [YouTube](https://www.youtube.com/results?search_query=The+Feeling+Mr.+Grin) |
| 12 | 0.59 | 2.56 | Bill Deraime — Il avance | - | [YouTube](https://www.youtube.com/results?search_query=Bill+Deraime+Il+avance) |
| 13 | 0.59 | 2.87 | Master P — Money | - | [YouTube](https://www.youtube.com/results?search_query=Master+P+Money) |
| 14 | 0.69 | 3.49 | Paradime — People Who Died | - | [YouTube](https://www.youtube.com/results?search_query=Paradime+People+Who+Died) |
| 15 | 0.72 | 2.11 | Warren Hill — Deep Pockets | - | [YouTube](https://www.youtube.com/results?search_query=Warren+Hill+Deep+Pockets) |
| 16 | 0.84 | 3.56 | Black Devil Disco Club\\Junior Claristidge\\J — Fuzzy Dream (Junior Claristidge Rework) | - | [YouTube](https://www.youtube.com/results?search_query=Black+Devil+Disco+Club%5C%5CJunior+Claristidge%5C%5CJon+Spencer+Fuzzy+Dream+%28Junior+Claristidge+Rework%29) |
| 17 | 0.90 | 2.79 | M — I'm No Angel | - | [YouTube](https://www.youtube.com/results?search_query=M+I%27m+No+Angel) |

- 도착까지 마지막 걸음 3.09 · 걸음 median 2.86 / 최대 3.56 · 경로 총연장 49.98 (직선 17.30, 우회 ×2.89)

### 재즈 → 해외 힙합 — 끝점 거리 17.05, far true, 역 16개

- 출발: [Wouter Hamel — March, April, May](https://www.youtube.com/results?search_query=Wouter+Hamel+March%2C+April%2C+May)
- 도착: [Drake — Passionfruit](https://www.youtube.com/results?search_query=Drake+Passionfruit)

| 역 | 진행도 | 앞 곡과 거리 | 아티스트 — 제목 | 장르 | 듣기 |
|---|---|---|---|---|---|
| 1 | 0.02 | 2.17 | The O'Jays — Ain't Nothin' Wrong With Good Lovin' | - | [YouTube](https://www.youtube.com/results?search_query=The+O%27Jays+Ain%27t+Nothin%27+Wrong+With+Good+Lovin%27) |
| 2 | 0.03 | 2.73 | Wynton Marsalis — Santa Claus Is Coming to Town | - | [YouTube](https://www.youtube.com/results?search_query=Wynton+Marsalis+Santa+Claus+Is+Coming+to+Town) |
| 3 | 0.06 | 2.34 | Regina Carter — You Took Advantage of Me | - | [YouTube](https://www.youtube.com/results?search_query=Regina+Carter+You+Took+Advantage+of+Me) |
| 4 | 0.13 | 2.58 | O Sister! — Alligator Rag | - | [YouTube](https://www.youtube.com/results?search_query=O+Sister%21+Alligator+Rag) |
| 5 | 0.16 | 2.15 | The Future Sound of London — Dirty Shadows | - | [YouTube](https://www.youtube.com/results?search_query=The+Future+Sound+of+London+Dirty+Shadows) |
| 6 | 0.23 | 2.82 | JDWasabi — Haunted Mansion | - | [YouTube](https://www.youtube.com/results?search_query=JDWasabi+Haunted+Mansion) |
| 7 | 0.26 | 3.05 | Sting — Perfect Love...Gone Wrong | - | [YouTube](https://www.youtube.com/results?search_query=Sting+Perfect+Love...Gone+Wrong) |
| 8 | 0.42 | 3.63 | Anthony Hamilton — Never Love Again | R&B/Soul(해외) | [YouTube](https://www.youtube.com/results?search_query=Anthony+Hamilton+Never+Love+Again) |
| 9 | 0.50 | 2.85 | Naphta — ...and the Consequences | - | [YouTube](https://www.youtube.com/results?search_query=Naphta+...and+the+Consequences) |
| 10 | 0.53 | 2.49 | Color Theory — Playing Favorites | - | [YouTube](https://www.youtube.com/results?search_query=Color+Theory+Playing+Favorites) |
| 11 | 0.58 | 2.42 | Just Muz — A Cold Game | - | [YouTube](https://www.youtube.com/results?search_query=Just+Muz+A+Cold+Game) |
| 12 | 0.59 | 2.13 | Need For Speed — Boys and Girls | - | [YouTube](https://www.youtube.com/results?search_query=Need+For+Speed+Boys+and+Girls) |
| 13 | 0.63 | 2.41 | Roel Funcken — Styx | - | [YouTube](https://www.youtube.com/results?search_query=Roel+Funcken+Styx) |
| 14 | 0.65 | 2.74 | Fjer — Children | - | [YouTube](https://www.youtube.com/results?search_query=Fjer+Children) |
| 15 | 0.68 | 2.51 | DjjD — Experiments of a Fiend (Devil's Lab) | - | [YouTube](https://www.youtube.com/results?search_query=DjjD+Experiments+of+a+Fiend+%28Devil%27s+Lab%29) |
| 16 | 0.76 | 3.12 | Fusedmarc — Easier | - | [YouTube](https://www.youtube.com/results?search_query=Fusedmarc+Easier) |

- 도착까지 마지막 걸음 4.83 · 걸음 median 2.58 / 최대 4.83 · 경로 총연장 46.97 (직선 17.05, 우회 ×2.75)

출처: Kakao Entertainment, melon (www.melon.com) · MusicBrainz canonical dump 2026-08-17
