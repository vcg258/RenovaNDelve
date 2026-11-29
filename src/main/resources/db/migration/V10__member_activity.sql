-- 이용자 추이(운영 콘솔): 회원이 API를 쓴 시각을 한 시간 단위로 한 줄씩 남긴다.
-- 같은 시간대의 두 번째 요청부터는 남기지 않는다(유니크 제약). 90일이 지나면 매일 04시에 지운다.
CREATE TABLE member_activity (
    activity_id BIGSERIAL PRIMARY KEY,
    member_id   BIGINT       NOT NULL REFERENCES member (member_id),
    active_hour TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_member_activity_hour UNIQUE (member_id, active_hour)
);
CREATE INDEX idx_member_activity_hour ON member_activity (active_hour);
