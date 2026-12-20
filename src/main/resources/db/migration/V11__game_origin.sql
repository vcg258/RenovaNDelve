-- 원정을 시작한 출신 (Origin 이름). NULL이면 방랑자다(출신이 생기기 전의 원정 포함).
ALTER TABLE game_state ADD COLUMN origin VARCHAR(20);
