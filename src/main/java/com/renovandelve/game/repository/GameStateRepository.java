package com.renovandelve.game.repository;

import org.springframework.data.domain.Pageable;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import com.renovandelve.game.domain.gamestateentity.GameStateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.time.LocalDateTime;

public interface GameStateRepository extends JpaRepository<GameStateEntity, Long> {
    // 진행 중인 게임 조회
    Optional<GameStateEntity> findByMember_MemberIdAndIsActiveTrue(Long memberId);

    // 모험 기록 (최신순)
    List<GameStateEntity> findByMember_MemberIdOrderByCreatedAtDesc(Long memberId);

    // 게임 이어하기
    Optional<GameStateEntity> findTopByMember_MemberIdOrderByCreatedAtDesc(Long memberId);

    // 관리자: 현재 진행 중인 전체 게임 (회원까지 함께 조회하여 N+1 방지)
    @Query("SELECT g FROM GameStateEntity g JOIN FETCH g.member WHERE g.isActive = true")
    List<GameStateEntity> findByIsActiveTrue();

    /**
     * 회원별 성향 합계 (왕국의 저울). 기준 시각 이후에 시작한 원정만 센다.
     *
     * @param since 기준 시각
     * @return 회원별 성향 합계
     */
    @Query("SELECT g.member.memberId AS memberId, SUM(g.heavenAffinity) AS heaven, SUM(g.abyssAffinity) AS abyss, "
            + "SUM(g.humanAffinity) AS human "
            + "FROM GameStateEntity g WHERE g.createdAt >= :since GROUP BY g.member.memberId")
    List<AffinitySumRow> sumAffinityByMemberSince(@Param("since") LocalDateTime since);

    // 원정 준비의 목표: 이 회원이 클리어한 적 있는 난이도
    @Query("SELECT DISTINCT g.difficulty FROM GameStateEntity g WHERE g.member.memberId = :memberId AND g.result = 'CLEAR'")
    Set<Difficulty> findClearedDifficulties(@Param("memberId") Long memberId);

    // 출신 해금: 이 회원이 클리어한 원정마다 마지막 성향 (어느 세력의 결말을 봤는지)
    @Query("SELECT g.heavenAffinity AS heaven, g.abyssAffinity AS abyss, g.humanAffinity AS human "
            + "FROM GameStateEntity g WHERE g.member.memberId = :memberId AND g.result = 'CLEAR'")
    List<ClearedAffinityRow> findClearedAffinities(@Param("memberId") Long memberId);

    // 메인 화면 배경: 마지막으로 끝난(클리어·패배) 원정의 성향. 한 건만 쓰므로 Pageable.ofSize(1)로 부른다
    @Query("SELECT g.heavenAffinity AS heaven, g.abyssAffinity AS abyss, g.humanAffinity AS human "
            + "FROM GameStateEntity g WHERE g.member.memberId = :memberId AND g.result IN ('CLEAR', 'DEFEAT') "
            + "ORDER BY g.updatedAt DESC")
    List<ClearedAffinityRow> findLastFinishedAffinity(@Param("memberId") Long memberId, Pageable pageable);

    /** 운영 통계: 기간 안에 시작했거나 끝난(마지막으로 저장된) 원정의 집계용 열 */
    @Query("SELECT g.gameStateId AS gameStateId, g.member.memberId AS memberId, g.difficulty AS difficulty, "
            + "g.result AS result, g.isActive AS isActive, g.createdAt AS createdAt, g.updatedAt AS updatedAt, "
            + "g.score AS score, g.gold AS gold "
            + "FROM GameStateEntity g WHERE g.createdAt >= :since OR g.updatedAt >= :since")
    List<GameStatRow> findStatRowsSince(@Param("since") LocalDateTime since);

    /** 결과별 원정 수 (CLEAR / DEFEAT / ABANDON) */
    long countByResult(String result);

    /** 진행 중인 원정 수 */
    long countByIsActiveTrue();

    /** 난이도별 원정 수 (시작한 모든 원정) */
    long countByDifficulty(Difficulty difficulty);

    /** 지금 진행 중인 원정 수를 난이도별로 */
    @Query("SELECT g.difficulty AS difficulty, COUNT(g) AS count FROM GameStateEntity g WHERE g.isActive = true GROUP BY g.difficulty")
    List<DifficultyCountRow> countActiveByDifficulty();
}
