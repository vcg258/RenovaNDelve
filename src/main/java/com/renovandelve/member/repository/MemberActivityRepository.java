package com.renovandelve.member.repository;

import com.renovandelve.member.domain.MemberActivityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MemberActivityRepository extends JpaRepository<MemberActivityEntity, Long> {

    /** 이 시간대 기록이 이미 있는지 */
    boolean existsByMemberIdAndActiveHour(Long memberId, LocalDateTime activeHour);

    /** 기간 안의 기록 (회원 ID, 시간대). 추이 그래프에서 구간별 고유 회원 수를 센다 */
    @Query("SELECT a.memberId, a.activeHour FROM MemberActivityEntity a WHERE a.activeHour >= :since")
    List<Object[]> findActivitySince(@Param("since") LocalDateTime since);

    /** 보관 기간이 지난 기록을 지운다 */
    @Modifying
    @Query("DELETE FROM MemberActivityEntity a WHERE a.activeHour < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);
}
