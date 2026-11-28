package com.renovandelve.member.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 회원이 서비스를 쓴 시간대 (운영 콘솔의 이용자 추이용).
 * 회원마다 한 시간에 한 줄만 남기고, 보관 기간이 지나면 지운다. 무엇을 했는지는 남기지 않는다.
 */
@Getter
@Entity
@Table(name = "member_activity",
        uniqueConstraints = @UniqueConstraint(name = "uk_member_activity_hour", columnNames = {"member_id", "active_hour"}),
        indexes = @Index(name = "idx_member_activity_hour", columnList = "active_hour"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberActivityEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long activityId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "active_hour", nullable = false)
    private LocalDateTime activeHour; // 정각으로 내린 시각

    @Builder
    private MemberActivityEntity(Long memberId, LocalDateTime activeHour) {
        this.memberId = memberId;
        this.activeHour = activeHour;
    }

    /**
     * 이 시간대에 회원이 서비스를 썼다고 기록한다.
     *
     * @param memberId 회원 ID
     * @param at       요청 시각 (정각으로 내려 저장한다)
     * @return 새 기록
     */
    public static MemberActivityEntity record(Long memberId, LocalDateTime at) {
        return MemberActivityEntity.builder()
                .memberId(memberId)
                .activeHour(at.truncatedTo(ChronoUnit.HOURS))
                .build();
    }
}
