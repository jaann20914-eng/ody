#!/usr/bin/env bash
# 파이프라인 끝에서 DB 까지 한 번에 (스펙 18, Jira S15P21A405-385).
#
#   [HDFS 입력 업로드] → [S5 규칙] → S7 CSV → getmerge+헤더 → scp → [DDL] → COPY → [지도 레이어]
#
# master-node(j15a405a)에서 실행한다. app-node(j15a405)에는 SSH 로 붙는다.
# 대괄호 단계는 필요할 때만 돈다 — 이미 돼 있으면 건너뛴다.
#
#   ODY_MUSIC_TABLE=music_v2 ODY_LINK_TABLE=music_genre_v2 #     bash ingest/run_db_load.sh --with-s5 --expect-excluded 2710303 --apply
#
# 사람이 할 일은 이 명령 하나다. 나머지(HDFS put, DDL, 인덱스, map_sample)는 스크립트가 한다.
#
# JDBC 로 바로 INSERT 하지 않는 이유는 spark/jobs/db_load_csv.py 머리말에 있다(5432 미공개 + COPY 66초).
# 각 단계는 앞 단계가 성공해야 돈다. 중간에 실패하면 거기서 멈춘다.
set -euo pipefail

SPARK="${ODY_SPARK_SUBMIT:-/opt/spark/bin/spark-submit}"
# Spark 4.2 + Jetty ee10 에서 YARN 프록시 필터(AmIpFilter)가 javax.servlet 기반이라 UI 부착이 깨진다:
#   java.lang.IllegalStateException: No filter named org.apache.spark.deploy.yarn.AmIpFilter
# UI 는 잡 실행과 무관하므로 끈다. 진행 상황은 YARN ResourceManager(:8088)에서 본다.
SPARK_CONF="${ODY_SPARK_CONF:---conf spark.ui.enabled=false}"
HDFS_IN="${ODY_HDFS_DATA:-hdfs:///ody/data}"
HDFS_OUT="${ODY_HDFS_CSV:-$HDFS_IN/ingest_csv}"
# 입력 경로는 따로 덮어쓸 수 있다. 클러스터가 재계산한 coords 는 로컬 번들과 최대 1.91e-06 다르고
# 스펙 18 AC2 는 비트 단위 일치를 요구한다. 번들 좌표를 올려 그쪽을 가리키는 쓰임이 있다.
HDFS_CATALOG="${ODY_HDFS_CATALOG:-$HDFS_IN/catalog}"
HDFS_COORDS="${ODY_HDFS_COORDS:-$HDFS_IN/coords}"
HDFS_META="${ODY_HDFS_META:-$HDFS_IN/v2_meta}"
HDFS_SONG_META="${ODY_HDFS_SONG_META:-$HDFS_IN/v2_song_meta}"
HDFS_FEATS="${ODY_HDFS_FEATS:-$HDFS_IN/v2_feats $HDFS_IN/v2_feats_pilot}"
STAGE_DIR="${ODY_STAGE_DIR:-/home/ubuntu/stage/ingest_csv}"   # /data 는 root 소유라 못 쓴다
APP_NODE="${ODY_APP_NODE:-ubuntu@j15a405.p.ssafy.io}"
APP_SSH_KEY="${ODY_APP_SSH_KEY:-$HOME/.ssh/J15A405T.pem}"
REMOTE_DIR="${ODY_REMOTE_DIR:-/tmp/ingest}"
MUSIC_TABLE="${ODY_MUSIC_TABLE:-music}"
LINK_TABLE="${ODY_LINK_TABLE:-music_genre}"
GENRE_TABLE="${ODY_GENRE_TABLE:-genre}"
EXPECT_ROWS=""
EXPECT_EXCLUDED=""
SKIP_SPARK=0
WITH_S5=0
APPLY=0
SAMPLE_TABLE="${ODY_SAMPLE_TABLE:-map_sample}"
LOCAL_WORK="${ODY_WORK:-$HOME/stage/work}"      # v2_meta·v2_song_meta 가 있는 곳(master-node)

while [ "$#" -gt 0 ]; do
  case "$1" in
    --expect-rows) EXPECT_ROWS="$2"; shift 2 ;;
    --table) MUSIC_TABLE="$2"; shift 2 ;;
    --link-table) LINK_TABLE="$2"; shift 2 ;;
    --genre-table) GENRE_TABLE="$2"; shift 2 ;;
    --skip-spark) SKIP_SPARK=1; shift ;;          # HDFS 에 CSV 가 이미 있을 때
    --with-s5) WITH_S5=1; shift ;;                # 규칙이 바뀌었으면 S5 부터 다시 돌린다
    --expect-excluded) EXPECT_EXCLUDED="$2"; shift 2 ;;
    --sample-table) SAMPLE_TABLE="$2"; shift 2 ;;
    --apply) APPLY=1; shift ;;                    # 없으면 COPY 직전에 멈춘다
    *) echo "모르는 인자: $1" >&2; exit 2 ;;
  esac
done

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$HERE")"
STAMP="$(date +%Y-%m-%d)"
REPORT="$ROOT/output/spark_run_S7_$STAMP.json"

# SQL 은 stdin 으로 보낸다. -c 로 넘기면 SQL 안의 홑따옴표가 bash -lc '...' 를 끊는다(2026-09-16).
app_psql() {
  printf '%s\n' "$1" | ssh -i "$APP_SSH_KEY" "$APP_NODE" \
    "docker exec -i ${ODY_PG_CONTAINER:-ody-postgres} bash -lc 'psql -tA -v ON_ERROR_STOP=1 -U \$POSTGRES_USER -d \$POSTGRES_DB -f -'"
}
app_psql_file() {   # 로컬 SQL 파일을 컨테이너에서 실행한다
  local file="$1"; shift
  scp -q -i "$APP_SSH_KEY" "$file" "$APP_NODE:$REMOTE_DIR/$(basename "$file")"
  ssh -i "$APP_SSH_KEY" "$APP_NODE"     "docker cp $REMOTE_DIR/$(basename "$file") ${ODY_PG_CONTAINER:-ody-postgres}:/tmp/ &&      docker exec -i ${ODY_PG_CONTAINER:-ody-postgres} bash -lc 'psql -X -v ON_ERROR_STOP=1 $* -U \$POSTGRES_USER -d \$POSTGRES_DB -f /tmp/$(basename "$file")'"
}

echo "== 0. HDFS 입력 확인 — 없는 것만 올린다"
# v2_meta·v2_song_meta 가 없으면 album·release_year·album_mbid·장르가 빈 채로 적재된다.
for pair in "$HDFS_META:v2_meta.parquet" "$HDFS_SONG_META:v2_song_meta.parquet"; do
  path="${pair%:*}"; file="${pair##*:}"
  if hdfs dfs -test -e "$path" 2>/dev/null; then
    echo "  $path 있음"
  elif [ -f "$LOCAL_WORK/$file" ]; then
    echo "  $path 없음 → $LOCAL_WORK/$file 업로드"
    hdfs dfs -put -f "$LOCAL_WORK/$file" "$path"
  else
    echo "!! $path 도 $LOCAL_WORK/$file 도 없다. album·연도·장르가 빈 값으로 나간다." >&2
    echo "   ODY_WORK 로 경로를 주거나 먼저 올려라. 그래도 진행하려면 5초 안에 Ctrl-C 하지 않으면 계속한다." >&2
    sleep 5
  fi
done
for required in "$HDFS_CATALOG" "$HDFS_COORDS" $HDFS_FEATS; do
  hdfs dfs -test -e "$required" || { echo "!! $required 가 없다. 먼저 올리거나 S3·S5 를 돌려라." >&2; exit 1; }
done

if [ "$WITH_S5" = "1" ]; then
  echo "== 0b. S5 카탈로그 규칙 재제출 — 규칙이 바뀌었으면 여기서 다시 판정한다"
  S5_REPORT="$ROOT/output/spark_run_S5_$STAMP.json"
  hdfs dfs -rm -r -f "$HDFS_CATALOG"
  "$SPARK" --master yarn --deploy-mode client $SPARK_CONF     --num-executors 2 --executor-memory 4g --executor-cores 2 --driver-memory 2g     --name ody-S5-catalog "$ROOT/spark/jobs/catalog_rules.py"     --in "$HDFS_IN/catalog_input" --out "$HDFS_CATALOG"     ${EXPECT_EXCLUDED:+--expect-excluded "$EXPECT_EXCLUDED"}     --report "$S5_REPORT"
  echo "실행 증거: $S5_REPORT"
fi

if [ "$SKIP_SPARK" = "0" ]; then
  echo "== 1. S7 제출 — CSV 를 $HDFS_OUT 에 쓴다"
  hdfs dfs -rm -r -f "$HDFS_OUT"        # saveAsTextFile 은 기존 경로가 있으면 실패한다
  "$SPARK" --master yarn --deploy-mode client $SPARK_CONF \
    --num-executors 2 --executor-memory 4g --executor-cores 2 --driver-memory 2g \
    --name ody-S7-ingest-csv \
    --py-files "$ROOT/ingest/build_csv.py" \
    "$ROOT/spark/jobs/db_load_csv.py" \
    --catalog "$HDFS_CATALOG" --coords "$HDFS_COORDS" \
    --meta "$HDFS_META" --song-meta "$HDFS_SONG_META" \
    --feats $HDFS_FEATS \
    --out "$HDFS_OUT" \
    ${EXPECT_ROWS:+--expect-rows "$EXPECT_ROWS"} \
    --report "$REPORT"
  echo "실행 증거: $REPORT"
else
  echo "== 1. S7 건너뜀 (--skip-spark)"
fi

echo "== 2. 파트 파일 합치고 헤더를 붙인다"
# 파트마다 헤더를 넣으면 COPY 가 그 줄을 데이터로 읽는다. 잡은 헤더 없이 쓰고 여기서 한 번만 붙인다.
mkdir -p "$STAGE_DIR"
header_of() { python3 -c "
import json, sys
print(json.load(open(sys.argv[1], encoding='utf-8'))['headers'][sys.argv[2]])
" "$REPORT" "$1"; }

for table in music genre music_genre neo4j_music; do
  target="$STAGE_DIR/$table.csv"
  rm -f "$target" "$target.body"
  hdfs dfs -getmerge "$HDFS_OUT/$table" "$target.body"
  header_of "$table" > "$target"
  cat "$target.body" >> "$target"
  rm -f "$target.body"
  echo "  $table.csv  $(wc -l < "$target") 줄 (헤더 포함)"
done

echo "== 3. app-node 로 전송 — $APP_NODE:$REMOTE_DIR"
ssh -i "$APP_SSH_KEY" "$APP_NODE" "mkdir -p $REMOTE_DIR"
scp -i "$APP_SSH_KEY" "$STAGE_DIR"/music.csv "$STAGE_DIR"/genre.csv "$STAGE_DIR"/music_genre.csv \
    "$APP_NODE:$REMOTE_DIR/"

if [ "$APPLY" = "0" ]; then
  echo
  echo "CSV 까지만 했다. COPY 는 --apply 를 줘야 돈다."
  echo "  ODY_MUSIC_TABLE=$MUSIC_TABLE ODY_LINK_TABLE=$LINK_TABLE bash ingest/run_db_load.sh --skip-spark --apply"
  exit 0
fi

echo "== 4. 테이블 확인 — 없으면 DDL 을 실행한다"
EXISTS=$(app_psql "SELECT to_regclass('$MUSIC_TABLE') IS NOT NULL;" | tr -d '[:space:]')
if [ "$EXISTS" != "t" ]; then
  echo "  $MUSIC_TABLE 없음 → ingest/music_v2.sql 실행"
  app_psql_file "$ROOT/ingest/music_v2.sql"
else
  echo "  $MUSIC_TABLE 있음"
fi

echo "== 5. COPY — app-node 에서 load_postgres.sh"
LINKS=$(python3 -c "
import json, sys
print(json.load(open(sys.argv[1], encoding='utf-8'))['music_genre_rows'])
" "$REPORT")
MUSIC_ROWS=$(python3 -c "
import json, sys
print(json.load(open(sys.argv[1], encoding='utf-8'))['music_rows'])
" "$REPORT")
scp -i "$APP_SSH_KEY" "$ROOT/ingest/load_postgres.sh" "$APP_NODE:$REMOTE_DIR/"
ssh -i "$APP_SSH_KEY" "$APP_NODE" \
  "ODY_MUSIC_TABLE=$MUSIC_TABLE ODY_LINK_TABLE=$LINK_TABLE ODY_GENRE_TABLE=$GENRE_TABLE \
   ODY_EXPECT_MUSIC=$MUSIC_ROWS ODY_EXPECT_LINKS=$LINKS \
   bash $REMOTE_DIR/load_postgres.sh $REMOTE_DIR"

echo "== 6. 지도 레이어 — GiST 2개와 대표 트랙 테이블 (스펙 16)"
# 이것까지 해야 첫 화면이 0.4ms 로 뜬다. 없으면 662만 행 격자 집계로 21초다.
app_psql_file "$ROOT/ingest/build_map_layer.sql"   "-v music_tbl=$MUSIC_TABLE -v sample_tbl=$SAMPLE_TABLE -v l1_idx=${MUSIC_TABLE}_l1_gist -v l2_idx=${MUSIC_TABLE}_l2_gist"

echo
echo "완료. 적재·인덱스·지도 레이어까지 끝났다."
echo "남은 것은 컷오버뿐이다 — BE 가 $MUSIC_TABLE 을 보게 하거나 이름을 바꾼다. 사람이 정한다."
