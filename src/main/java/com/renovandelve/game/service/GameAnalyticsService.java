package com.renovandelve.game.service;

import com.renovandelve.catalog.domain.Rarity;
import com.renovandelve.catalog.repository.ArmorRepository;
import com.renovandelve.catalog.repository.HelmetRepository;
import com.renovandelve.catalog.repository.RelicRepository;
import com.renovandelve.catalog.repository.SkillRepository;
import com.renovandelve.catalog.repository.WeaponRepository;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import com.renovandelve.game.dto.response.analytics.*;
import com.renovandelve.game.repository.GameEquipmentRepository;
import com.renovandelve.game.repository.GameRelicInventoryRepository;
import com.renovandelve.game.repository.GameSkillSlotRepository;
import com.renovandelve.game.repository.GameStatRow;
import com.renovandelve.game.repository.GameStateRepository;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberActivityRepository;
import com.renovandelve.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 운영 콘솔 통계: 이용자 추이, 원정 현황, 아이템 선택률, 살펴볼 행동.
 * 원정 결과와 최종 장비는 이미 DB에 남아 있어 그대로 집계하고, 이용자 수만 접속 시간대 기록(member_activity)을 쓴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GameAnalyticsService {
    /** 하루에 이만큼 이상 원정을 시작하면 살펴본다 (매크로·리롤 의심) */
    static final int BURST_GAMES_PER_DAY = 15;
    /** 포기가 이만큼 이상이고 끝난 원정 중 비율이 아래 이상이면 살펴본다 (좋은 시작만 골라 하는 리롤) */
    static final int ABANDON_MIN = 5;
    static final double ABANDON_RATIO = 0.7;
    /** 50개 노드를 이보다 빨리 클리어하면 살펴본다 (AI 서사 생성만으로도 이보다 오래 걸린다) */
    static final Duration FAST_CLEAR = Duration.ofMinutes(15);
    /** 같은 난이도에서 점수·골드가 평균 + 표준편차 x 이만큼을 넘으면 살펴본다 */
    static final double OUTLIER_SIGMA = 3.0;
    /** 이상치 판정에 필요한 최소 표본 */
    static final int OUTLIER_MIN_SAMPLES = 10;
    /** 화면에 보내는 최대 건수 */
    static final int ANOMALY_LIMIT = 100;

    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("MM-dd");

    private final GameStateRepository gameStateRepository;
    private final GameEquipmentRepository gameEquipmentRepository;
    private final GameSkillSlotRepository gameSkillSlotRepository;
    private final GameRelicInventoryRepository gameRelicInventoryRepository;
    private final MemberRepository memberRepository;
    private final MemberActivityRepository memberActivityRepository;
    private final WeaponRepository weaponRepository;
    private final ArmorRepository armorRepository;
    private final HelmetRepository helmetRepository;
    private final SkillRepository skillRepository;
    private final RelicRepository relicRepository;
    /** 테스트에서 시각을 고정하려고 바꿀 수 있게 둔다 (KingdomService와 같은 방식) */
    Clock clock = Clock.systemDefaultZone();

    /**
     * 기간별 이용자 추이: 구간마다 이용 회원 수, 가입 수, 원정 시작·종료 수.
     *
     * @param range 기간
     * @return 추이
     */
    public TrendDTO trend(StatsRange range) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime start = range.start(now.toLocalDate());
        int buckets = (int) range.bucket().between(start, now) + 1;

        List<Set<Long>> active = new ArrayList<>();
        long[] joined = new long[buckets], started = new long[buckets], cleared = new long[buckets],
                defeated = new long[buckets], abandoned = new long[buckets];
        for (int i = 0; i < buckets; i++) active.add(new HashSet<>());

        Set<Long> activeAll = new HashSet<>();
        for (Object[] row : memberActivityRepository.findActivitySince(start)) {
            int i = index(range, start, (LocalDateTime) row[1], buckets);
            if (i < 0) continue;
            active.get(i).add((Long) row[0]);
            activeAll.add((Long) row[0]);
        }
        for (LocalDateTime at : memberRepository.findCreatedAtSince(start)) {
            int i = index(range, start, at, buckets);
            if (i >= 0) joined[i]++;
        }
        for (GameStatRow game : gameStateRepository.findStatRowsSince(start)) {
            int s = index(range, start, game.getCreatedAt(), buckets);
            if (s >= 0) started[s]++;
            if (game.getResult() == null || Boolean.TRUE.equals(game.getIsActive())) continue;
            int e = index(range, start, game.getUpdatedAt(), buckets);
            if (e < 0) continue;
            switch (game.getResult()) {
                case "CLEAR" -> cleared[e]++;
                case "DEFEAT" -> defeated[e]++;
                case "ABANDON" -> abandoned[e]++;
                default -> { }
            }
        }

        List<TrendPointDTO> points = new ArrayList<>();
        for (int i = 0; i < buckets; i++) {
            LocalDateTime at = start.plus(i, range.bucket());
            String label = range == StatsRange.TODAY ? at.getHour() + "시" : at.format(DAY_LABEL);
            points.add(new TrendPointDTO(label, at, active.get(i).size(), joined[i], started[i],
                    cleared[i], defeated[i], abandoned[i]));
        }
        return new TrendDTO(range.name(), activeAll.size(), Arrays.stream(joined).sum(),
                Arrays.stream(started).sum(), points);
    }

    /**
     * 원정 현황: 진행 중(지금), 기간 안에 시작·클리어·패배·포기한 수를 난이도별로.
     *
     * @param range 기간
     * @return 현황
     */
    public GameStatusStatsDTO gameStatus(StatsRange range) {
        LocalDateTime start = range.start(LocalDate.now(clock));
        Map<Difficulty, long[]> counts = new EnumMap<>(Difficulty.class); // started, playing, clear, defeat, abandon
        for (Difficulty d : Difficulty.values()) counts.put(d, new long[5]);

        for (Object[] row : gameStateRepository.countActiveByDifficulty()) {
            counts.get((Difficulty) row[0])[1] = (Long) row[1];
        }
        for (GameStatRow game : gameStateRepository.findStatRowsSince(start)) {
            long[] c = counts.get(game.getDifficulty());
            if (!game.getCreatedAt().isBefore(start)) c[0]++;
            if (game.getResult() == null || Boolean.TRUE.equals(game.getIsActive()) || game.getUpdatedAt().isBefore(start)) continue;
            switch (game.getResult()) {
                case "CLEAR" -> c[2]++;
                case "DEFEAT" -> c[3]++;
                case "ABANDON" -> c[4]++;
                default -> { }
            }
        }

        long[] total = new long[5];
        List<DifficultyStatsDTO> rows = new ArrayList<>();
        for (Difficulty d : Difficulty.values()) {
            long[] c = counts.get(d);
            for (int i = 0; i < 5; i++) total[i] += c[i];
            rows.add(difficultyRow(d.name(), c));
        }
        return new GameStatusStatsDTO(range.name(), difficultyRow("TOTAL", total), rows);
    }

    /**
     * 아이템 선택률: 기간 안에 끝난 원정(클리어·패배)의 최종 장비·스킬·유물 기준.
     * 포기한 원정은 원정 준비만 하고 그만둔 경우가 많아 분모에서 뺀다.
     *
     * @param range      기간
     * @param difficulty 난이도 이름, 비었거나 ALL이면 전체
     * @return 선택률 표 (선택률 높은 순)
     */
    public ItemPickStatsDTO itemPicks(StatsRange range, String difficulty) {
        LocalDateTime start = range.start(LocalDate.now(clock));
        Difficulty only = parseDifficulty(difficulty);
        List<Difficulty> difficulties = only == null ? List.of(Difficulty.values()) : List.of(only);

        long games = 0, clears = 0;
        for (GameStatRow game : gameStateRepository.findStatRowsSince(start)) {
            if (!difficulties.contains(game.getDifficulty()) || Boolean.TRUE.equals(game.getIsActive())
                    || game.getUpdatedAt().isBefore(start)) continue;
            if ("CLEAR".equals(game.getResult())) { games++; clears++; }
            else if ("DEFEAT".equals(game.getResult())) games++;
        }

        return new ItemPickStatsDTO(range.name(), only == null ? "ALL" : only.name(), games, rate(clears, games),
                picks(gameEquipmentRepository.countWeaponPicks(start, difficulties), games,
                        weaponRepository.findAll(), w -> w.getWeaponId(), w -> w.getName(), w -> w.getRarity()),
                picks(gameEquipmentRepository.countArmorPicks(start, difficulties), games,
                        armorRepository.findAll(), a -> a.getArmorId(), a -> a.getName(), a -> a.getRarity()),
                picks(gameEquipmentRepository.countHelmetPicks(start, difficulties), games,
                        helmetRepository.findAll(), h -> h.getHelmetId(), h -> h.getName(), h -> h.getRarity()),
                picks(gameSkillSlotRepository.countSkillPicks(start, difficulties), games,
                        skillRepository.findAll().stream().filter(s -> !s.isBasic()).toList(),
                        s -> s.getSkillId(), s -> s.getName(), s -> s.getRarity()),
                picks(gameRelicInventoryRepository.countRelicPicks(start, difficulties), games,
                        relicRepository.findAll(), r -> r.getRelicId(), r -> r.getName(), r -> r.getRarity()));
    }

    /**
     * 살펴볼 만한 행동. 서버가 상태를 쥐고 있어 수치 조작은 막혀 있으므로, 여기서는 매크로·리롤·서버 결함의 흔적을 찾는다.
     *
     * @param range 기간
     * @return 규칙별 건수와 걸린 행동
     */
    public AnomalyReportDTO anomalies(StatsRange range) {
        LocalDateTime start = range.start(LocalDate.now(clock));
        List<GameStatRow> games = gameStateRepository.findStatRowsSince(start);
        List<Hit> hits = new ArrayList<>();

        // 하루에 원정을 너무 많이 시작했다
        games.stream()
                .filter(g -> !g.getCreatedAt().isBefore(start))
                .collect(Collectors.groupingBy(g -> Map.entry(g.getMemberId(), g.getCreatedAt().toLocalDate()), Collectors.counting()))
                .forEach((key, count) -> {
                    if (count >= BURST_GAMES_PER_DAY) {
                        hits.add(new Hit("BURST", key.getKey(), key.getValue() + " 하루에 원정 " + count + "번 시작",
                                key.getValue().atStartOfDay()));
                    }
                });

        List<GameStatRow> ended = games.stream()
                .filter(g -> g.getResult() != null && !Boolean.TRUE.equals(g.getIsActive()) && !g.getUpdatedAt().isBefore(start))
                .toList();

        // 포기를 반복한다
        ended.stream().collect(Collectors.groupingBy(GameStatRow::getMemberId)).forEach((memberId, list) -> {
            long abandon = list.stream().filter(g -> "ABANDON".equals(g.getResult())).count();
            if (abandon >= ABANDON_MIN && (double) abandon / list.size() >= ABANDON_RATIO) {
                LocalDateTime last = list.stream().map(GameStatRow::getUpdatedAt).max(Comparator.naturalOrder()).orElse(start);
                hits.add(new Hit("ABANDON_LOOP", memberId,
                        "끝난 원정 " + list.size() + "번 중 포기 " + abandon + "번 (" + Math.round(rate(abandon, list.size())) + "%)", last));
            }
        });

        // 너무 빨리 클리어했다
        for (GameStatRow g : ended) {
            Duration took = Duration.between(g.getCreatedAt(), g.getUpdatedAt());
            if ("CLEAR".equals(g.getResult()) && took.compareTo(FAST_CLEAR) < 0) {
                hits.add(new Hit("FAST_CLEAR", g.getMemberId(),
                        difficultyLabel(g.getDifficulty()) + " 원정 #" + g.getGameStateId() + "을 " + minutes(took) + "에 클리어",
                        g.getUpdatedAt()));
            }
        }

        // 같은 난이도의 다른 원정보다 점수·골드가 크게 높다
        ended.stream().filter(g -> !"ABANDON".equals(g.getResult()))
                .collect(Collectors.groupingBy(GameStatRow::getDifficulty)).forEach((difficulty, list) -> {
                    if (list.size() < OUTLIER_MIN_SAMPLES) return;
                    double scoreLimit = limit(list.stream().mapToDouble(GameStatRow::getScore).toArray());
                    double goldLimit = limit(list.stream().mapToDouble(GameStatRow::getGold).toArray());
                    for (GameStatRow g : list) {
                        List<String> why = new ArrayList<>();
                        if (g.getScore() > scoreLimit) why.add("점수 " + g.getScore() + " (기준 " + Math.round(scoreLimit) + ")");
                        if (g.getGold() > goldLimit) why.add("골드 " + g.getGold() + " (기준 " + Math.round(goldLimit) + ")");
                        if (!why.isEmpty()) {
                            hits.add(new Hit("OUTLIER", g.getMemberId(),
                                    difficultyLabel(difficulty) + " 원정 #" + g.getGameStateId() + ": " + String.join(", ", why),
                                    g.getUpdatedAt()));
                        }
                    }
                });

        Map<Long, MemberEntity> members = memberRepository.findAllById(hits.stream().map(Hit::memberId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(MemberEntity::getMemberId, Function.identity()));
        List<AnomalyDTO> items = hits.stream()
                .sorted(Comparator.comparing(Hit::at).reversed())
                .limit(ANOMALY_LIMIT)
                .map(h -> {
                    MemberEntity m = members.get(h.memberId());
                    return new AnomalyDTO(h.rule(), h.memberId(), m == null ? null : m.displayName(),
                            m == null ? null : m.getLoginId(), h.detail(), h.at());
                })
                .toList();

        Map<String, Long> counts = hits.stream().collect(Collectors.groupingBy(Hit::rule, Collectors.counting()));
        List<AnomalyRuleDTO> rules = List.of(
                new AnomalyRuleDTO("BURST", "원정 연속 시작",
                        "한 회원이 하루에 원정을 " + BURST_GAMES_PER_DAY + "번 이상 시작했다. 매크로나 시작 리롤을 의심할 수 있다.",
                        counts.getOrDefault("BURST", 0L)),
                new AnomalyRuleDTO("ABANDON_LOOP", "포기 반복",
                        "끝난 원정 중 포기가 " + ABANDON_MIN + "번 이상이고 " + Math.round(ABANDON_RATIO * 100) + "% 이상이다. 좋은 시작만 골라 하는 리롤일 수 있다.",
                        counts.getOrDefault("ABANDON_LOOP", 0L)),
                new AnomalyRuleDTO("FAST_CLEAR", "너무 빠른 클리어",
                        "노드 50개를 " + FAST_CLEAR.toMinutes() + "분 안에 클리어했다. AI 서사 생성만으로도 이보다 오래 걸리므로 서버 결함이나 자동화를 의심할 수 있다.",
                        counts.getOrDefault("FAST_CLEAR", 0L)),
                new AnomalyRuleDTO("OUTLIER", "점수·골드 이상치",
                        "같은 난이도에서 끝난 원정의 평균보다 표준편차 " + (int) OUTLIER_SIGMA + "배 넘게 높다(표본 " + OUTLIER_MIN_SAMPLES + "건 이상일 때). 보상 중복 같은 결함이나 밸런스 구멍의 신호다.",
                        counts.getOrDefault("OUTLIER", 0L)));
        return new AnomalyReportDTO(range.name(), rules, items);
    }

    /* HELPER METHODS */

    /** 걸린 행동 하나 (회원 이름은 마지막에 한 번에 붙인다) */
    private record Hit(String rule, Long memberId, String detail, LocalDateTime at) {
    }

    /**
     * 시각이 몇 번째 구간인지. 기간 밖이면 -1.
     */
    private static int index(StatsRange range, LocalDateTime start, LocalDateTime at, int buckets) {
        if (at == null || at.isBefore(start)) return -1;
        int i = (int) range.bucket().between(start, at);
        return i < buckets ? i : -1;
    }

    private static DifficultyStatsDTO difficultyRow(String name, long[] c) {
        return new DifficultyStatsDTO(name, c[0], c[1], c[2], c[3], c[4], rate(c[2], c[2] + c[3]));
    }

    /** 백분율, 소수 첫째 자리까지. 분모가 0이면 0 */
    private static double rate(long part, long whole) {
        return whole == 0 ? 0 : Math.round(part * 1000.0 / whole) / 10.0;
    }

    /** 평균 + 표준편차 x OUTLIER_SIGMA */
    private static double limit(double[] values) {
        double mean = Arrays.stream(values).average().orElse(0);
        double variance = Arrays.stream(values).map(v -> (v - mean) * (v - mean)).average().orElse(0);
        return mean + OUTLIER_SIGMA * Math.sqrt(variance);
    }

    private static String minutes(Duration d) {
        return d.toMinutes() + "분 " + d.toSecondsPart() + "초";
    }

    private static String difficultyLabel(Difficulty d) {
        return switch (d) {
            case EASY -> "쉬움";
            case NORMAL -> "보통";
            case HARD -> "어려움";
            case HELL -> "지옥";
        };
    }

    private static Difficulty parseDifficulty(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value)) return null;
        for (Difficulty d : Difficulty.values()) {
            if (d.name().equalsIgnoreCase(value.trim())) return d;
        }
        return null;
    }

    /**
     * 집계 행 [ID, 원정 수, 클리어 수]를 도감 전체와 합쳐 표로 만든다. 한 번도 쓰이지 않은 아이템도 0%로 넣는다.
     */
    private static <T> List<ItemPickDTO> picks(List<Object[]> rows, long games, List<T> catalog,
                                               Function<T, Long> id, Function<T, String> name, Function<T, Rarity> rarity) {
        Map<Long, long[]> counted = new HashMap<>();
        for (Object[] row : rows) {
            counted.put((Long) row[0], new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue()});
        }
        return catalog.stream()
                .map(item -> {
                    long[] c = counted.getOrDefault(id.apply(item), new long[2]);
                    Rarity r = rarity.apply(item);
                    return new ItemPickDTO(id.apply(item), name.apply(item), r == null ? null : r.name(),
                            c[0], rate(c[0], games), rate(c[1], c[0]));
                })
                .sorted(Comparator.comparingLong(ItemPickDTO::picks).reversed().thenComparing(ItemPickDTO::name))
                .toList();
    }
}
