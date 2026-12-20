package com.renovandelve.sim;

import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** 난이도·봇 조합 하나의 결과 요약 (보고서 한 줄) */
record Summary(String key, List<RunResult> runs) {

    static final String HEADER = """
            | 난이도/봇 | 판 | 클리어율 | 평균 도달 스테이지 | 사망 스테이지 1/2/3/4/5 | 보스에서 사망 | 평균 레벨 | 전투당 턴 | 망령 조우 | 계약 서명 | 오류 |
            |---|---|---|---|---|---|---|---|---|---|---|
            """;

    static Summary of(String key, List<RunResult> runs) {
        return new Summary(key, runs);
    }

    String row() {
        List<RunResult> ok = runs.stream().filter(r -> r.error == null).toList();
        int n = ok.size();
        long clears = ok.stream().filter(r -> r.cleared).count();
        int[] deaths = new int[6];
        long bossDeaths = 0;
        for (RunResult r : ok) {
            if (r.cleared) continue;
            deaths[Math.max(1, Math.min(5, r.stage))]++;
            if (r.node >= 10) bossDeaths++;
        }
        long losses = n - clears;
        double avgStage = ok.stream().mapToInt(r -> r.stage).average().orElse(0);
        double avgLevel = ok.stream().mapToInt(r -> r.level).average().orElse(0);
        int battles = ok.stream().mapToInt(r -> r.battles).sum();
        int turns = ok.stream().mapToInt(r -> r.turns).sum();
        String firstError = runs.stream().map(r -> r.error).filter(Objects::nonNull).findFirst().orElse("");
        return "| %s | %d | **%.0f%%** | %.2f | %d/%d/%d/%d/%d | %s | %.1f | %.1f | %d | %d | %d %s |".formatted(
                key, n, n == 0 ? 0 : 100.0 * clears / n, avgStage,
                deaths[1], deaths[2], deaths[3], deaths[4], deaths[5],
                losses == 0 ? "-" : "%.0f%%".formatted(100.0 * bossDeaths / losses),
                avgLevel, battles == 0 ? 0 : (double) turns / battles,
                ok.stream().mapToInt(r -> r.wraiths).sum(), ok.stream().mapToInt(r -> r.contracts).sum(),
                runs.size() - n, firstError.length() > 60 ? firstError.substring(0, 60) : firstError);
    }

    static final String EXTRA_HEADER = """
            | 난이도/봇 | 판 | 켜 본 스킬 시너지 수 | 빈틈 찌르기 + 재앙의 조율 | 시너지별 보유율 | 가호 3단계 도달 | 도달 노드(평균) | 지나온 노드(평균) | 3단계 뒤 조우(평균) | 변신 도달 | 변신 노드(평균) | 변신 규칙 발동(판당) |
            |---|---|---|---|---|---|---|---|---|---|---|---|
            """;

    private static final List<String> SYNERGIES = List.of("피의 연계", "번지는 불길", "상처에 스민 독", "휩쓸기", "빈틈 찌르기", "재앙의 조율");

    /** 스킬 조합과 가호 단계 지표 */
    String extraRow() {
        List<RunResult> ok = runs.stream().filter(r -> r.error == null).toList();
        int n = Math.max(1, ok.size());
        double avgSynergies = ok.stream().mapToInt(r -> r.skillSynergies.size()).average().orElse(0);
        long both = ok.stream().filter(r -> r.heavyAndAfflictedTogether).count();
        StringBuilder each = new StringBuilder();
        for (String name : SYNERGIES) {
            long c = ok.stream().filter(r -> r.skillSynergies.contains(name)).count();
            if (!each.isEmpty()) each.append(", ");
            each.append("%s %.0f%%".formatted(name, 100.0 * c / n));
        }
        List<RunResult> reached = ok.stream().filter(r -> r.tier3AtNode >= 0).toList();
        List<RunResult> formed = ok.stream().filter(r -> r.formAtNode >= 0).toList();
        return "| %s | %d | %.2f | %.0f%% | %s | %.0f%% | %.1f | %.1f | %.1f | %.0f%% | %.1f | %.1f |".formatted(
                key, ok.size(), avgSynergies, 100.0 * both / n, each,
                100.0 * reached.size() / n,
                reached.stream().mapToInt(r -> r.tier3AtNode).average().orElse(0),
                ok.stream().mapToInt(r -> r.nodesVisited).average().orElse(0),
                reached.stream().mapToInt(r -> r.encountersAfterTier3).average().orElse(0),
                100.0 * formed.size() / n,
                formed.stream().mapToInt(r -> r.formAtNode).average().orElse(0),
                formed.stream().mapToInt(r -> r.formActions).average().orElse(0));
    }

    static final String PACE_HEADER = """
            | 난이도/봇 | 판 | 3단계 도달 | 도달 노드 p10 / p25 / p50 (전체 판) | 같은 값 (스테이지 5까지 간 판) | 변신 노드 p50 |
            |---|---|---|---|---|---|
            """;

    /**
     * 가호 3단계에 닿는 노드의 분포. 닿지 못한 판(도중 사망 포함)은 끝없이 늦은 것으로 센다.
     * 노드 1~10이 스테이지 1이므로 21~30이면 스테이지 3, 41~50이면 스테이지 5다.
     */
    String paceRow() {
        List<RunResult> ok = runs.stream().filter(r -> r.error == null).toList();
        List<RunResult> deep = ok.stream().filter(r -> r.nodesVisited > 40).toList();
        long reached = ok.stream().filter(r -> r.tier3AtNode >= 0).count();
        return "| %s | %d | %.0f%% | %s | %s (%d판) | %s |".formatted(key, ok.size(), 100.0 * reached / Math.max(1, ok.size()),
                percentiles(ok, r -> r.tier3AtNode), percentiles(deep, r -> r.tier3AtNode), deep.size(),
                percentile(ok, r -> r.formAtNode, 0.5));
    }

    private static String percentiles(List<RunResult> runs, ToIntFunction<RunResult> node) {
        return "%s / %s / %s".formatted(percentile(runs, node, 0.1), percentile(runs, node, 0.25), percentile(runs, node, 0.5));
    }

    /** 닿지 않은 판(-1)은 가장 늦은 쪽에 둔다. 그 자리에 걸리면 "-" */
    private static String percentile(List<RunResult> runs, ToIntFunction<RunResult> node, double q) {
        if (runs.isEmpty()) return "-";
        int[] sorted = runs.stream().mapToInt(node).map(v -> v < 0 ? Integer.MAX_VALUE : v).sorted().toArray();
        int v = sorted[(int) Math.min(sorted.length - 1, Math.floor(q * sorted.length))];
        return v == Integer.MAX_VALUE ? "-" : String.valueOf(v);
    }

    static final String GROWTH_HEADER = """
            | 난이도/봇 | 판 | 보스 진입 HP | 전투 진입 HP | 판당 물약 | 1~3판 클리어 | 4~10판 | 11판~ | 보스 사망 중 보스 진입 HP 50% 미만 |
            |---|---|---|---|---|---|---|---|---|
            """;

    /** 회복 여유(전투에 들어갈 때 남은 HP)와 판 순서별 클리어율 (도감이 쌓일수록 강해지는지) */
    String growthRow() {
        List<RunResult> ok = runs.stream().filter(r -> r.error == null).toList();
        double boss = ok.stream().mapToDouble(r -> r.bossEntryHp).sum() / Math.max(1, ok.stream().mapToInt(r -> r.bossEntries).sum());
        double battle = ok.stream().mapToDouble(r -> r.battleEntryHp).sum() / Math.max(1, ok.stream().mapToInt(r -> r.battleEntries).sum());
        List<RunResult> bossDeaths = ok.stream().filter(r -> !r.cleared && r.node >= 10 && r.bossEntries > 0).toList();
        long lowEntry = bossDeaths.stream().filter(r -> r.lastBossEntryHp < 0.5).count();
        return "| %s | %d | %.0f%% | %.0f%% | %.1f | %s | %s | %s | %s |".formatted(
                key, ok.size(), 100 * boss, 100 * battle, ok.stream().mapToInt(r -> r.potions).average().orElse(0),
                clearRate(ok, 1, 3), clearRate(ok, 4, 10), clearRate(ok, 11, Integer.MAX_VALUE),
                bossDeaths.isEmpty() ? "-" : "%.0f%%".formatted(100.0 * lowEntry / bossDeaths.size()));
    }

    private static String clearRate(List<RunResult> runs, int from, int to) {
        List<RunResult> part = runs.stream().filter(r -> r.runIndex >= from && r.runIndex <= to).toList();
        if (part.isEmpty()) return "-";
        return "%.0f%% (%d)".formatted(100.0 * part.stream().filter(r -> r.cleared).count() / part.size(), part.size());
    }
}
