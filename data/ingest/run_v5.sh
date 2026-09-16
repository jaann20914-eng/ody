#!/usr/bin/env bash
# v5 재적재 실행 묶음 (Jira S15P21A405-385). master-node 에서 돌린다.
#
#   bash ~/S15P21A405/data/ingest/run_v5.sh            # CSV 까지만, DB 안 건드림
#   bash ~/S15P21A405/data/ingest/run_v5.sh --apply    # COPY·인덱스·지도 레이어까지
#   bash ~/S15P21A405/data/ingest/run_v5.sh --skip-spark --apply   # CSV 는 이미 만든 상태
#
# 왜 이 파일이 있나: 환경변수 한 줄이 길어 PowerShell 에서 따옴표가 깨진다(2026-09-16).
# 값을 여기 고정해 두고 명령은 짧게 친다.
#
# 입력 경로가 기본값과 다른 이유
#   catalog_v5  로컬에서 v5 규칙을 적용한 카탈로그. 클러스터에는 catalog_input 이 없어 S5 를 못 돌린다
#   coords_v22  서빙 번들 좌표. 클러스터가 재계산한 /ody/data/coords 는 최대 1.91e-06 달라
#               스펙 18 AC2(좌표 비트 단위 일치)가 깨진다
#   v2_bpm      v2_feats 9.8GB 에서 mbid·rhythm.bpm 만 뽑은 176MB
set -euo pipefail

export ODY_HDFS_CATALOG="${ODY_HDFS_CATALOG:-hdfs:///ody/data/catalog_v5}"
export ODY_HDFS_COORDS="${ODY_HDFS_COORDS:-hdfs:///ody/data/coords_v22}"
export ODY_HDFS_FEATS="${ODY_HDFS_FEATS:-hdfs:///ody/data/v2_bpm}"
export ODY_HDFS_META="${ODY_HDFS_META:-hdfs:///ody/data/v2_meta}"
export ODY_HDFS_SONG_META="${ODY_HDFS_SONG_META:-hdfs:///ody/data/v2_song_meta}"
export ODY_WORK="${ODY_WORK:-$HOME/stage/work}"
export ODY_MUSIC_TABLE="${ODY_MUSIC_TABLE:-music_v2}"
export ODY_LINK_TABLE="${ODY_LINK_TABLE:-music_genre_v2}"
export ODY_SAMPLE_TABLE="${ODY_SAMPLE_TABLE:-map_sample_v2}"

HERE="$(cd "$(dirname "$0")" && pwd)"
LOG="${ODY_LOG:-$HOME/s7.log}"

# 같은 잡이 돌고 있으면 멈춘다. 겹쳐 돌리면 한쪽이 출력을 지우고 다른 쪽이 다시 만들어 깨진다.
if yarn application -list 2>/dev/null | grep -q ody-S7-ingest-csv; then
  echo "!! ody-S7-ingest-csv 가 이미 돌고 있다. 끝나기를 기다리거나 yarn application -kill 로 죽여라." >&2
  yarn application -list 2>/dev/null | grep ody-S7 >&2
  exit 1
fi

echo "로그: $LOG"
set +e
bash "$HERE/run_db_load.sh" "$@" > "$LOG" 2>&1
STATUS=$?
set -e
echo "EXIT=$STATUS"
grep -E '^(==|  [a-z_]+\.csv|실행 증거|완료)' "$LOG" || true
if [ "$STATUS" != "0" ]; then
  echo "--- 실패 지점 ---"
  grep -nE 'Exception|Error:|error occurred' "$LOG" | head -5
  tail -15 "$LOG"
fi
exit "$STATUS"
