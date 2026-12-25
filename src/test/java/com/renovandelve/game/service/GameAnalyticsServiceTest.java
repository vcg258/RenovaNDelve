package com.renovandelve.game.service;

import com.renovandelve.catalog.domain.Rarity;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.catalog.repository.ArmorRepository;
import com.renovandelve.catalog.repository.HelmetRepository;
import com.renovandelve.catalog.repository.RelicRepository;
import com.renovandelve.catalog.repository.SkillRepository;
import com.renovandelve.catalog.repository.WeaponRepository;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import com.renovandelve.game.dto.response.analytics.*;
import com.renovandelve.game.mapper.AnalyticsMapper;
import com.renovandelve.game.mapper.AnalyticsMapperImpl;
import com.renovandelve.game.repository.DifficultyCountRow;
import com.renovandelve.game.repository.GameEquipmentRepository;
import com.renovandelve.game.repository.GameRelicInventoryRepository;
import com.renovandelve.game.repository.GameSkillSlotRepository;
import com.renovandelve.game.repository.GameStatRow;
import com.renovandelve.game.repository.GameStateRepository;
import com.renovandelve.game.repository.ItemPickRow;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberActivityRepository;
import com.renovandelve.member.repository.MemberActivityRow;
import com.renovandelve.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 운영 콘솔 통계: 구간 나누기, 원정 현황, 최종 빌드 기준 선택률, 이상 행동 규칙.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GameAnalyticsServiceTest {

    /** 2026-11-29 15:30 (일요일 오후) */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 29, 15, 30);

    @Mock private GameStateRepository gameStateRepository;
    @Mock private GameEquipmentRepository gameEquipmentRepository;
    @Mock private GameSkillSlotRepository gameSkillSlotRepository;
    @Mock private GameRelicInventoryRepository gameRelicInventoryRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private MemberActivityRepository memberActivityRepository;
    @Mock private WeaponRepository weaponRepository;
    @Mock private ArmorRepository armorRepository;
    @Mock private HelmetRepository helmetRepository;
    @Mock private SkillRepository skillRepository;
    @Mock private RelicRepository relicRepository;

    @Spy private AnalyticsMapper analyticsMapper = new AnalyticsMapperImpl();

    @InjectMocks private GameAnalyticsService service;

    private final List<GameStatRow> games = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ZoneId zone = ZoneId.systemDefault();
        service.clock = Clock.fixed(NOW.atZone(zone).toInstant(), zone);
        when(gameStateRepository.findStatRowsSince(any())).thenReturn(games);
        when(gameStateRepository.countActiveByDifficulty()).thenReturn(List.of());
        when(memberActivityRepository.findActivitySince(any())).thenReturn(List.of());
        when(memberRepository.findCreatedAtSince(any())).thenReturn(List.of());
        when(memberRepository.findAllById(any())).thenReturn(List.of(
                MemberEntity.builder().memberId(1L).loginId("alpha").nickname("알파").build()));
    }

    @Test
    @DisplayName("오늘은 0시부터 지금까지 시간 단위, 같은 회원은 구간마다 한 번만 센다")
    void todayIsHourly() {
        when(memberActivityRepository.findActivitySince(any())).thenReturn(List.of(
                activity(1L, NOW.withHour(9).withMinute(0)),
                activity(2L, NOW.withHour(9).withMinute(0)),
                activity(1L, NOW.withHour(14).withMinute(0))));
        games.add(row(10, 1, Difficulty.NORMAL, "CLEAR", NOW.withHour(9), NOW.withHour(14)));

        TrendDTO trend = service.trend(StatsRange.TODAY);

        assertThat(trend.points()).hasSize(16); // 0시 ~ 15시
        assertThat(trend.points().get(9).label()).isEqualTo("9시");
        assertThat(trend.points().get(9).activeMembers()).isEqualTo(2);
        assertThat(trend.points().get(9).gamesStarted()).isEqualTo(1);
        assertThat(trend.points().get(14).cleared()).isEqualTo(1);
        assertThat(trend.activeMembers()).isEqualTo(2); // 기간 전체로는 중복 없이 2명
    }

    @Test
    @DisplayName("7일은 오늘을 포함한 7개의 날짜 구간")
    void weekIsDaily() {
        games.add(row(10, 1, Difficulty.EASY, "ABANDON", NOW.minusDays(6), NOW.minusDays(6)));
        games.add(row(11, 1, Difficulty.EASY, null, NOW.minusDays(8), NOW)); // 기간 전에 시작해 아직 진행 중

        TrendDTO trend = service.trend(StatsRange.WEEK);

        assertThat(trend.points()).hasSize(7);
        assertThat(trend.points().get(0).label()).isEqualTo("11-23");
        assertThat(trend.points().get(0).gamesStarted()).isEqualTo(1);
        assertThat(trend.points().get(0).abandoned()).isEqualTo(1);
        assertThat(trend.gamesStarted()).isEqualTo(1);
    }

    @Test
    @DisplayName("원정 현황: 진행 중은 지금 기준, 클리어율은 클리어 / (클리어 + 패배)")
    void gameStatusByDifficulty() {
        when(gameStateRepository.countActiveByDifficulty()).thenReturn(List.of(active(Difficulty.HARD, 2L)));
        games.add(row(1, 1, Difficulty.NORMAL, "CLEAR", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(2, 1, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(3, 1, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(4, 1, Difficulty.NORMAL, "ABANDON", NOW.minusDays(1), NOW.minusDays(1)));

        GameStatusStatsDTO status = service.gameStatus(StatsRange.WEEK);
        DifficultyStatsDTO normal = status.difficulties().get(1);

        assertThat(normal.started()).isEqualTo(4);
        assertThat(normal.clearRate()).isEqualTo(33.3); // 포기는 분모에 넣지 않는다
        assertThat(status.difficulties().get(2).playing()).isEqualTo(2);
        assertThat(status.total().abandoned()).isEqualTo(1);
    }

    @Test
    @DisplayName("선택률은 끝난 원정(클리어·패배) 대비, 한 번도 안 쓰인 아이템도 0%로 나온다")
    void itemPickRate() {
        games.add(row(1, 1, Difficulty.NORMAL, "CLEAR", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(2, 1, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(3, 1, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(4, 1, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1)));
        games.add(row(5, 1, Difficulty.NORMAL, "ABANDON", NOW.minusDays(1), NOW.minusDays(1)));
        when(weaponRepository.findAll()).thenReturn(List.of(
                WeaponEntity.builder().weaponId(1L).name("낡은 검").rarity(Rarity.COMMON).build(),
                WeaponEntity.builder().weaponId(2L).name("멸망의 지팡이").rarity(Rarity.EPIC).build(),
                WeaponEntity.builder().weaponId(3L).name("전쟁 둔기").rarity(Rarity.RARE).build()));
        when(gameEquipmentRepository.countWeaponPicks(any(), any())).thenReturn(List.of(
                pick(2L, 3L, 1L), pick(1L, 1L, 0L)));

        ItemPickStatsDTO picks = service.itemPicks(StatsRange.WEEK, "ALL");

        assertThat(picks.games()).isEqualTo(4);
        assertThat(picks.clearRate()).isEqualTo(25.0);
        assertThat(picks.weapons()).extracting(ItemPickDTO::name).containsExactly("멸망의 지팡이", "낡은 검", "전쟁 둔기");
        assertThat(picks.weapons().get(0).pickRate()).isEqualTo(75.0);
        assertThat(picks.weapons().get(0).clearRate()).isEqualTo(33.3);
        assertThat(picks.weapons().get(2).picks()).isZero();
    }

    @Test
    @DisplayName("이상 행동: 하루 원정 연속 시작, 포기 반복, 너무 빠른 클리어를 잡고 규칙별 건수를 센다")
    void anomalies() {
        for (int i = 0; i < GameAnalyticsService.BURST_GAMES_PER_DAY; i++) {
            games.add(row(100 + i, 1, Difficulty.EASY, "ABANDON", NOW.minusHours(3), NOW.minusHours(3)));
        }
        games.add(row(200, 1, Difficulty.HARD, "CLEAR", NOW.minusMinutes(20), NOW.minusMinutes(10)));

        AnomalyReportDTO report = service.anomalies(StatsRange.WEEK);

        assertThat(report.rules()).extracting(AnomalyRuleDTO::rule)
                .containsExactly("BURST", "ABANDON_LOOP", "FAST_CLEAR", "OUTLIER");
        assertThat(report.rules()).extracting(AnomalyRuleDTO::count).containsExactly(1L, 1L, 1L, 0L);
        assertThat(report.items()).allSatisfy(a -> assertThat(a.nickname()).isEqualTo("알파"));
        assertThat(report.items()).anySatisfy(a -> assertThat(a.detail()).contains("10분"));
    }

    @Test
    @DisplayName("점수 이상치는 같은 난이도 표본이 충분할 때만 본다")
    void scoreOutlier() {
        for (int i = 0; i < 20; i++) { // 회원 20명이 한 번씩 (하루 연속 시작 규칙에 걸리지 않게)
            games.add(row(i, 10L + i, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1), 100, 50));
        }
        games.add(row(99, 1, Difficulty.NORMAL, "DEFEAT", NOW.minusDays(1), NOW.minusDays(1), 5000, 50));

        AnomalyReportDTO report = service.anomalies(StatsRange.WEEK);

        assertThat(report.items()).singleElement().satisfies(a -> {
            assertThat(a.rule()).isEqualTo("OUTLIER");
            assertThat(a.detail()).contains("#99").contains("점수 5000");
        });
    }

    // 헬퍼 메서드

    private static MemberActivityRow activity(Long memberId, LocalDateTime hour) {
        return new MemberActivityRow() {
            public Long getMemberId() { return memberId; }
            public LocalDateTime getActiveHour() { return hour; }
        };
    }

    private static DifficultyCountRow active(Difficulty difficulty, Long count) {
        return new DifficultyCountRow() {
            public Difficulty getDifficulty() { return difficulty; }
            public Long getCount() { return count; }
        };
    }

    private static ItemPickRow pick(Long itemId, Long games, Long clears) {
        return new ItemPickRow() {
            public Long getItemId() { return itemId; }
            public Long getGames() { return games; }
            public Long getClears() { return clears; }
        };
    }

    private static GameStatRow row(long id, long memberId, Difficulty difficulty, String result,
                                   LocalDateTime created, LocalDateTime updated) {
        return row(id, memberId, difficulty, result, created, updated, 100, 50);
    }

    private static GameStatRow row(long id, long memberId, Difficulty difficulty, String result,
                                   LocalDateTime created, LocalDateTime updated, int score, int gold) {
        return new GameStatRow() {
            public Long getGameStateId() { return id; }
            public Long getMemberId() { return memberId; }
            public Difficulty getDifficulty() { return difficulty; }
            public String getResult() { return result; }
            public Boolean getIsActive() { return result == null; }
            public LocalDateTime getCreatedAt() { return created; }
            public LocalDateTime getUpdatedAt() { return updated; }
            public int getScore() { return score; }
            public int getGold() { return gold; }
        };
    }
}
