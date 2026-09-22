#!/usr/bin/env bash
# 대표곡(map_sample) 주간 재생성 — S15P21A405-561
#
# 왜 있나: map_sample 은 data/ingest/build_map_layer.sql 을 사람이 docker cp + psql 로
# 돌려야 갱신됐다. 재생 불가 곡 삭제 배치(S15P21A405-534)가 월요일 03:00 KST 에 대표곡
# 117개를 비우므로, 1시간 뒤 재생성이 자동으로 돌아야 지도에 빈 자리가 남지 않는다.
#
# SQL 은 멱등하다 — 중간에 죽어도 다음 주에 같은 결과로 다시 만든다.
# 설치와 SQL 갱신 방법은 ops/schedule/ody-map-layer.cron 머리말에 있다.
set -euo pipefail

SQL="${ODY_MAP_LAYER_SQL:-/usr/local/share/ody/build_map_layer.sql}"
CONTAINER="${ODY_PG_CONTAINER:-ody-postgres}"

# 저장소 사본과 어긋나 있으면 오래된 SQL 을 조용히 돌리게 된다. 설치 시각을 로그에 남겨
# 사후에 어느 버전이 돌았는지 알 수 있게 한다.
echo "[map-layer] $(date -Is) 시작 — SQL $SQL ($(stat -c %y "$SQL"))"

docker cp "$SQL" "$CONTAINER:/tmp/build_map_layer.sql"
docker exec "$CONTAINER" bash -lc \
	'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/build_map_layer.sql'

echo "[map-layer] $(date -Is) 완료"
