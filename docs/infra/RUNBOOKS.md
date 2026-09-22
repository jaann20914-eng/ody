# Infrastructure Runbooks

이 문서는 현재 운영 환경의 반복 점검과 복구만 다룬다. 서버 최초 설치나 configuration apply 절차는
Repository에서 제거했다.

## 상태 확인

```bash
# master-node
sudo python3 scripts/verify.py --master

# app-node
sudo python3 scripts/verify.py --app
```

개별 확인은 `ops/verify`의 backend, database, monitoring, cluster, CI/CD 스크립트를 사용한다.

## Backend rollback

```bash
docker image inspect backend:<previous-build>
./backend/deploy.sh backend:<previous-build>
sudo bash ops/verify/backend.sh
```

## Backup / restore drill

```bash
sudo bash ops/backup/postgres.sh
sudo bash ops/restore/postgres.sh <ody.dump> ody_restore_<name>
sudo bash ops/backup/neo4j.sh --offline
sudo bash ops/restore/neo4j.sh <neo4j.dump> ody-neo4j-restore-<name>
```

restore는 격리된 DB/volume만 생성한다. 운영 대상 overwrite, volume 삭제, `down -v`를 실행하지 않는다.

## Performance regression

```bash
sudo bash ops/performance/run.sh smoke
sudo bash ops/performance/run.sh baseline
sudo bash ops/performance/run.sh load
sudo bash ops/performance/run.sh zero-downtime backend:<tested-tag>
```

## 대표곡 재생성 스케줄 (map_sample)

매주 월요일 04:00 KST(일요일 19:00 UTC)에 `/etc/cron.d/ody-map-layer` 가 자동 실행한다.
재생 불가 곡 삭제 배치(Backend, 월요일 03:00 KST)가 대표곡을 비운 1시간 뒤다. **두 시각의 순서가
뒤집히면 재생성이 삭제 예정 곡을 다시 표본에 넣는다** — 한쪽만 옮기지 않는다.

```bash
# 설치·재설치 (저장소 master 체크아웃에서)
sudo install -d -m 0755 -o ubuntu -g ubuntu /var/log/ody
sudo install -d -m 0755 /usr/local/share/ody
sudo install -m 0644 data/ingest/build_map_layer.sql /usr/local/share/ody/
sudo install -m 0755 ops/schedule/map-layer-refresh.sh /usr/local/bin/ody-map-layer-refresh
sudo install -m 0644 ops/schedule/ody-map-layer.cron /etc/cron.d/ody-map-layer

# 수동 실행과 결과 확인
sudo -u ubuntu /usr/local/bin/ody-map-layer-refresh
tail -20 /var/log/ody/map-layer.log
```

`build_map_layer.sql` 이 바뀌면 SQL 설치 줄을 다시 실행한다. 스크립트가 매 실행마다 설치본의
수정 시각을 로그에 남기므로 저장소와 어긋났는지는 로그로 확인한다.

## Reboot

두 node를 동시에 reboot하지 않는다. 실행 중 Spark/YARN job이 없는지 확인하고 app-node를 먼저 재부팅한 뒤
Backend/DB/DN/NM을 검증한다. 그 다음 master-node를 재부팅해 NN/DN/SNN/RM/NM, Jenkins, Nginx,
Prometheus/Grafana/Exporter와 전체 cluster를 검증한다. 서비스의 실제 unit/config 변경은 서버 운영
절차로 별도 관리한다.
