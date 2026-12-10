#!/usr/bin/env bash
# DB 백업. 서버의 compose 폴더(~/renova)에 두고 cron으로 하루 한 번 돌린다.
#   30 4 * * * /home/ubuntu/renova/backup.sh >> /home/ubuntu/renova/backups/backup.log 2>&1   # 서버 시간대 KST, 새벽 4시 30분
#
# - pg_dump 사용자 지정 형식(-Fc, 압축됨)으로 rd_db 컨테이너 안에서 덤프한다. 계정·DB 이름은 컨테이너의 환경변수를 쓴다.
# - 보관 기간(KEEP_DAYS)이 지난 파일은 지운다.
# - 복원: docs/deploy.md의 "백업과 복원" 참고.
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)/backups"
KEEP_DAYS="${KEEP_DAYS:-7}"
STAMP="$(date -u +%Y%m%dT%H%MZ)"
FILE="$DIR/renova-$STAMP.dump"

mkdir -p "$DIR"
chmod 700 "$DIR"

# 실패해도 반쯤 쓴 파일이 남지 않게 임시 이름으로 쓰고 끝나면 옮긴다
docker exec rd_db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$FILE.part"
mv "$FILE.part" "$FILE"
chmod 600 "$FILE"

find "$DIR" -name 'renova-*.dump' -mtime +"$KEEP_DAYS" -delete
echo "$(date -u +%FT%TZ) 백업 완료 $(basename "$FILE") $(du -h "$FILE" | cut -f1)"
