#!/usr/bin/env bash
# HNSW 빌드가 끝나기를 기다렸다가 finish_music_v2.sql 을 돌린다 (Jira S15P21A405-385).
#
#   app-node 에서:
#   nohup bash /tmp/ingest/finish_music_v2.sh > ~/finish.log 2>&1 &
#
# 왜 기다리나: HNSW 가 도는 동안 music_v2 는 락이 잡혀 ALTER·UPDATE 가 뒤에서 멈춘다.
# 사람이 끝나는 시점을 지키고 있을 이유가 없어서 스크립트가 지킨다.
set -euo pipefail

CONTAINER="${ODY_PG_CONTAINER:-ody-postgres}"
SQL="${1:-$(dirname "$0")/finish_music_v2.sql}"
INDEX="music_v2_location_hnsw_idx"
POLL=60

psql_value() { docker exec -i "$CONTAINER" bash -lc "psql -tA -U \$POSTGRES_USER -d \$POSTGRES_DB -f -" <<< "$1" | tr -d '[:space:]'; }

echo "$(date +%H:%M:%S) HNSW 대기 시작 ($INDEX)"
while :; do
  building=$(psql_value "SELECT count(*) FROM pg_stat_activity WHERE state = 'active' AND query ILIKE '%CREATE INDEX%hnsw%' AND pid <> pg_backend_pid();")
  exists=$(psql_value "SELECT count(*) FROM pg_indexes WHERE indexname = '$INDEX';")
  if [ "$building" = "0" ] && [ "$exists" = "1" ]; then
    echo "$(date +%H:%M:%S) HNSW 완료 — 인덱스 존재, 빌드 세션 없음"
    break
  fi
  if [ "$building" = "0" ] && [ "$exists" = "0" ]; then
    echo "!! HNSW 세션이 없는데 인덱스도 없다. 빌드가 실패했거나 아직 시작 전이다. 멈춘다." >&2
    exit 1
  fi
  echo "$(date +%H:%M:%S) 빌드 중… (60초 후 재확인)"
  sleep "$POLL"
done

echo "$(date +%H:%M:%S) 마무리 SQL 실행"
docker cp "$SQL" "$CONTAINER:/tmp/finish_music_v2.sql"
docker exec -i "$CONTAINER" bash -lc 'psql -X -v ON_ERROR_STOP=1 -U $POSTGRES_USER -d $POSTGRES_DB -f /tmp/finish_music_v2.sql'
echo "$(date +%H:%M:%S) 완료"
