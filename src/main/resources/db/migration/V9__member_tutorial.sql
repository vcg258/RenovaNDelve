-- 기본 안내(전투·자원)를 처음 끝까지 본 일시. NULL이면 첫 원정에서 안내를 띄운다.
-- 이미 가입한 계정도 NULL로 시작해 다음 원정에서 한 번 보게 된다.
ALTER TABLE member ADD COLUMN tutorial_seen_at TIMESTAMP(6);
