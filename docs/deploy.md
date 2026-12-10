# 배포 (Docker Compose + Nginx)

ARM(aarch64) 리눅스 서버 한 대에 다른 서비스와 함께 올리는 기준이다. 서버에서는 빌드하지 않고, 로컬에서 만든 이미지를 받아 실행만 한다.

| 컨테이너 | 이미지 | 바깥에 여는 포트 | 메모리 상한 |
|---|---|---|---|
| `rd_app` | `vcg258/renova-delve` | `127.0.0.1:8083` (Nginx만 접근) | 1GB (힙은 75%) |
| `rd_db` | `pgvector/pgvector:pg16` | 없음 | 512MB |
| `rd_redis` | `redis:7-alpine` (AOF) | 없음 | 128MB |

DB와 Redis는 compose 내부 네트워크에서만 보인다. 스키마는 첫 기동 때 Flyway가 만들고, VectorStore 테이블과 임베딩은 Spring AI와 기동 시 ETL이 채운다.

## 자동 배포 (GitHub Actions)

| 워크플로 | 언제 | 하는 일 |
|---|---|---|
| `CI` (두 저장소) | `dev`·`main`으로 가는 PR, `dev` 푸시 | 백엔드: pgvector·Redis 서비스 컨테이너를 띄우고 전체 테스트. 프론트: `npm test`, `npm run build` |
| `Deploy` (백엔드) | 백엔드 `main` 푸시, 프론트 `main` 푸시(프론트의 `Trigger backend deploy`가 호출), Actions 탭에서 수동 실행 | 프론트 `main`을 받아 화면까지 묶은 jar → arm64 이미지 → Docker Hub → 서버에서 이미지 교체 후 헬스 체크 |

배포 순서: 프론트 `dev` → `main` 병합, 그다음 백엔드 `dev` → `main` 병합. 프론트만 바뀌었으면 프론트 `main` 병합만으로 배포된다. 두 배포가 겹치면 차례로 실행된다(같은 동시 실행 그룹).

이미지 태그는 `버전-백엔드커밋-프론트커밋`(예: `0.11.0-839834e-a1b2c3d`), `버전`, `latest` 세 개다. 서버 `.env`의 `APP_TAG`에는 첫 번째 태그가 들어가므로, 되돌릴 때는 `APP_TAG`를 이전 태그로 바꾸고 `docker compose up -d app`.

| 등록 위치 | 이름 |
|---|---|
| 시크릿 | `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN`, `SERVER_HOST`, `SERVER_USERNAME`, `SERVER_KEY`, `FRONT_DEPLOY_KEY`(프론트 저장소 읽기 전용 배포 키) |
| 변수 | `VITE_OPERATOR_NAME`, `VITE_OPERATOR_CONTACT`, `VITE_PRIVACY_OFFICER_NAME` |
| 프론트 저장소 시크릿 | `BACKEND_DEPLOY_TOKEN` (fine-grained 토큰, 이 저장소만, Actions 읽기·쓰기) |

앱 비밀값(OpenAI 키, DB 비밀번호 등)은 Actions에 두지 않는다. 서버 `~/renova/.env`에만 있다.

아래 1~5는 수동으로 배포하거나 서버를 처음 준비할 때의 순서다.

## 1. 이미지 만들기 (로컬)

화면에 박히는 값(`VITE_`)은 빌드할 때 정해진다. 운영자 이름과 문의처를 넣고 jar를 만든다.

```powershell
$env:VITE_OPERATOR_NAME = "운영자 이름"
$env:VITE_OPERATOR_CONTACT = "문의 이메일"
./gradlew bootJar -PwithFrontend
```

ARM 서버용 이미지를 만들어 올린다. `VERSION`은 `build.gradle`의 version과 같아야 한다.

```powershell
docker buildx build --platform linux/arm64 --build-arg VERSION=0.11.0 -t vcg258/renova-delve:0.11.0 -t vcg258/renova-delve:latest --push .
```

## 2. 서버 준비 (처음 한 번)

`deploy/docker-compose.yml`과 `deploy/.env.example`을 서버의 `~/renova`로 복사하고, `.env.example`을 `.env`로 바꿔 값을 채운다.

```powershell
scp deploy/docker-compose.yml deploy/.env.example ubuntu@서버:~/renova/
```

- `DB_PASSWORD`, `JWT_SECRET_KEY`, `ADMIN_PASSWORD`는 서로 다른 긴 임의 문자열로 채운다(`openssl rand -base64 48`).
- `APP_BASE_URL`은 실제 접속 주소(https)다. 비밀번호 재설정 메일의 링크가 이 주소로 만들어진다.

메모리가 바닥났을 때 다른 서비스까지 강제 종료되지 않도록 스왑을 둔다.

```powershell
sudo fallocate -l 2G /swapfile; sudo chmod 600 /swapfile; sudo mkswap /swapfile; sudo swapon /swapfile; echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 3. 실행

```powershell
cd ~/renova; docker compose pull; docker compose up -d
```

기동 확인: `docker logs -f rd_app`에서 `Started RenovaNDelveApplication`과 `[GameDataETL] RDB 동기화 완료`가 보이면 된다. 첫 기동의 ETL은 게임 데이터 전체를 임베딩하므로 OpenAI 임베딩 호출이 한 번 일어난다(2회차부터는 바뀐 행만).

관리자 계정은 `.env`의 `ADMIN_LOGIN_ID` / `ADMIN_PASSWORD`로 만들어진다.

## 4. Nginx와 HTTPS

운영 프로파일의 로그인 유지 쿠키는 HTTPS 전용(`Secure`)이라 HTTPS 없이는 새로고침마다 로그아웃된다.

`/etc/nginx/sites-available/renova`:

요청 제한 구역은 `http` 블록에서만 정의할 수 있어 따로 둔다. `/etc/nginx/conf.d/renova-ratelimit.conf`:

```nginx
limit_req_zone  $binary_remote_addr zone=rd_req:10m rate=20r/s;
limit_conn_zone $binary_remote_addr zone=rd_conn:10m;
```

```nginx
server {
    server_name 도메인;
    server_tokens off;
    client_max_body_size 10m;

    # 요청 제한: IP당 초당 20회(순간 60회까지 허용), 동시 연결 30개. 넘으면 429
    limit_req zone=rd_req burst=60 nodelay;
    limit_conn rd_conn 30;
    limit_req_status 429;
    limit_conn_status 429;
    error_page 429 = @rd_too_many;
    location @rd_too_many {
        default_type "application/json; charset=utf-8";
        return 429 '{"error":"요청이 너무 많습니다. 잠시 후 다시 시도해주세요."}';
    }

    location / {
        proxy_pass http://127.0.0.1:8083;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        # AI 노드 생성은 최대 75초 걸린다 (Nginx 기본값 60초로는 끊긴다)
        proxy_read_timeout 120s;
    }

    listen 80;
}
```

```powershell
sudo ln -s /etc/nginx/sites-available/renova /etc/nginx/sites-enabled/; sudo nginx -t; sudo systemctl reload nginx; sudo certbot --nginx -d 도메인
```

`X-Forwarded-For`·`X-Forwarded-Proto`는 빠뜨리면 안 된다. 서버가 이 헤더로 실제 접속 IP(요청 제한)와 HTTPS 여부를 판단한다.

요청 제한은 두 겹이다. Nginx는 IP 단위로 요청이 앱에 닿기 전에 거르고, 앱은 계정·기능 단위로 센다(로그인·가입·메일은 IP, AI 호출과 게임 행동은 회원, AI 전체 하루 상한 `AI_DAILY_LIMIT`). 앱이 돌려준 429는 앱의 문구 그대로 전달된다(`proxy_intercept_errors`가 꺼져 있어서).

## 5. 업데이트

1의 순서로 새 이미지를 올린 뒤 서버에서:

```powershell
cd ~/renova; docker compose pull app; docker compose up -d app
```

엔티티가 바뀐 버전이면 Flyway가 기동 때 새 마이그레이션을 적용한다. DB 볼륨(`rd_pgdata`)은 그대로 유지된다.

## 백업과 복원

`deploy/backup.sh`를 서버의 compose 폴더에 두고 cron으로 하루 한 번 돌린다. `pg_dump` 사용자 지정 형식(압축됨)으로 `backups/`에 쌓고 7일이 지난 파일은 지운다.

```powershell
chmod 700 ~/renova/backup.sh; ~/renova/backup.sh
```

```powershell
(crontab -l 2>/dev/null; echo '30 4 * * * /home/ubuntu/renova/backup.sh >> /home/ubuntu/renova/backups/backup.log 2>&1') | crontab -
```

백업은 같은 서버의 디스크에 있다. 서버가 통째로 망가지는 경우까지 대비하려면 `backups/`를 서버 밖(Object Storage, 다른 PC)으로도 옮긴다.

복원 시험(운영 DB는 건드리지 않고 임시 컨테이너에 풀어 본다):

```powershell
docker run -d --name rd_restore_test -e POSTGRES_PASSWORD=t -e POSTGRES_DB=restore pgvector/pgvector:pg16
docker exec -i rd_restore_test pg_restore -U postgres -d restore --no-owner < ~/renova/backups/파일이름.dump
docker exec rd_restore_test psql -U postgres -d restore -tAc "select count(*) from member"
docker rm -f rd_restore_test
```

실제 복원은 앱을 멈춘 뒤 운영 DB에 `pg_restore --clean --if-exists`로 푼다.

```powershell
cd ~/renova; docker compose stop app
docker exec -i rd_db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner' < backups/파일이름.dump
docker compose start app
```
