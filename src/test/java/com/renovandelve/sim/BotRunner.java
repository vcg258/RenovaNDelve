package com.renovandelve.sim;

import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.dto.EquipmentTraitDTO;
import com.renovandelve.game.engine.Origin;
import com.renovandelve.catalog.domain.Rarity;

import com.renovandelve.catalog.domain.consumableentity.Type;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.skillentity.Target;
import com.renovandelve.catalog.dto.ArmorDTO;
import com.renovandelve.catalog.dto.HelmetDTO;
import com.renovandelve.catalog.dto.WeaponDTO;
import com.renovandelve.game.dto.GameConsumableInventoryDTO;
import com.renovandelve.game.dto.GameSkillSlotDTO;
import com.renovandelve.game.dto.SkillInfoDTO;
import com.renovandelve.game.dto.request.ConsumableUseRequest;
import com.renovandelve.game.dto.request.EncounterChoiceRequest;
import com.renovandelve.game.dto.request.NewGameRequest;
import com.renovandelve.game.dto.request.PurchaseRequest;
import com.renovandelve.game.dto.request.RewardSelectRequest;
import com.renovandelve.game.dto.request.SkillUseRequest;
import com.renovandelve.game.dto.response.TurnResultDTO;
import com.renovandelve.game.dto.response.BattleMonsterDTO;
import com.renovandelve.game.dto.response.GameSummaryDTO;
import com.renovandelve.game.dto.response.GameViewDTO;
import com.renovandelve.game.dto.response.NodeDTO;
import com.renovandelve.game.dto.response.RewardViewDTO;
import com.renovandelve.game.dto.response.SetupOptionsDTO;
import com.renovandelve.game.dto.response.ShopItemDTO;
import com.renovandelve.game.dto.response.StatusDTO;
import com.renovandelve.game.engine.SkillSynergies;
import com.renovandelve.game.service.GameEngineService;
import com.renovandelve.game.service.GameStateService;
import com.renovandelve.member.domain.MemberEntity;

import java.util.function.Function;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.renovandelve.catalog.dto.SkillDTO;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * 봇 한 판. 게임 엔진의 공개 서비스만 부른다(사람이 화면에서 누르는 것과 같은 행동).
 */
class BotRunner {

    private static final boolean VOW = "true".equals(System.getenv("RD_SIM_VOW"));
    private static final int MAX_ACTIONS = 4000; // 무한 루프 방지

    private final GameEngineService engine;
    private final GameStateService gameStateService;
    private final MemberEntity member;
    private final BotPolicy policy;
    private final String difficulty;
    private final BotBuild build;

    private final RunResult result = new RunResult();
    private Origin origin = Origin.WANDERER;
    private List<BattleMonsterDTO> monsters = List.of();
    private StatusDTO status;
    private boolean guardedLastTurn;

    BotRunner(GameEngineService engine, GameStateService gameStateService, MemberEntity member,
              BotPolicy policy, String difficulty, int runIndex) {
        this(engine, gameStateService, member, policy, difficulty, runIndex, BotBuild.NONE);
    }

    BotRunner(GameEngineService engine, GameStateService gameStateService, MemberEntity member,
              BotPolicy policy, String difficulty, int runIndex, BotBuild build) {
        this.build = build;
        this.result.runIndex = runIndex;
        this.engine = engine;
        this.gameStateService = gameStateService;
        this.member = member;
        this.policy = policy;
        this.difficulty = difficulty;
    }

    RunResult play() {
        try {
            gameStateService.createNewGame(setup(gameStateService.getSetupOptions(member)), member);
            for (int i = 0; i < MAX_ACTIONS; i++) {
                GameViewDTO view = engine.getView(member);
                status = view.status();
                trackAlignment();
                trackSynergies();
                switch (view.phase()) {
                    case "EXPLORE" -> explore();
                    case "BATTLE" -> {
                        monsters = view.node() == null ? List.of() : view.node().monsters();
                        battleTurn();
                    }
                    case "ENCOUNTER" -> encounter(view.node());
                    case "REWARD" -> reward(view.reward());
                    case "SHOP" -> shop();
                    // RD_SIM_VOW=true면 회복이 필요 없을 때 단련 대신 자기 세력에 서원한다 (성향을 한쪽으로 모으는 플레이어)
                    case "REST" -> engine.chooseRest(member, hpRatio() < policy.restHealBelow ? "HEAL" : VOW ? policy.faction : "TRAIN");
                    case "GAMEOVER", "CLEAR", "NONE" -> { return finish(); }
                    default -> throw new IllegalStateException("알 수 없는 단계 " + view.phase());
                }
            }
            result.error = "행동 수 초과";
        } catch (Exception e) {
            result.error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        try {
            gameStateService.abandonGame(member);
        } catch (Exception ignored) {
            // 이미 끝났다
        }
        return result;
    }

    private RunResult finish() {
        GameSummaryDTO summary = engine.getSummary(member);
        result.cleared = summary.cleared();
        result.stage = summary.stage();
        result.node = (int) summary.node();
        result.level = summary.level();
        if (summary.stats() != null) {
            result.turns = summary.stats().turns();
            result.battles = summary.stats().battlesWon() + summary.stats().battlesFled();
        }
        return result;
    }

    /* ==================== 원정 준비 ==================== */

    /** 예산 안에서 무기 → 갑옷 → 투구 → 스킬 순으로 가장 비싼 것을 산다 (비싼 것이 좋다고 본다) */
    private NewGameRequest setup(SetupOptionsDTO options) {
        if (build != BotBuild.NONE) return buildSetup(options);
        int budget = options.budget() + origin.budgetBonus();
        var locked = options.locked();
        WeaponDTO weapon = best(gearFirst(options.weapons().stream().filter(w -> !locked.weapons().contains(w.weaponId())).toList(), WeaponDTO::traits),
                WeaponDTO::scoreCost, (int) (budget * 0.35));
        budget -= weapon == null ? 0 : weapon.scoreCost();
        ArmorDTO armor = best(gearFirst(options.armors().stream().filter(a -> !locked.armors().contains(a.armorId())).toList(), ArmorDTO::traits),
                ArmorDTO::scoreCost, (int) (options.budget() * 0.25));
        budget -= armor == null ? 0 : armor.scoreCost();
        HelmetDTO helmet = best(gearFirst(options.helmets().stream().filter(h -> !locked.helmets().contains(h.helmetId())).toList(), HelmetDTO::traits),
                HelmetDTO::scoreCost, (int) (options.budget() * 0.15));
        budget -= helmet == null ? 0 : helmet.scoreCost();
        List<Long> skills = new ArrayList<>();
        List<SkillInfoDTO> chosen = new ArrayList<>();
        List<SkillInfoDTO> candidates = new ArrayList<>(options.skills().stream()
                .filter(sk -> !locked.skills().contains(sk.skillId())).toList());
        while (chosen.size() < 3) {
            int left = budget;
            SkillInfoDTO pick = candidates.stream()
                    .filter(sk -> sk.cost() > 0 && sk.cost() <= left && !chosen.contains(sk))
                    .max(Comparator.comparingDouble(sk -> skillScore(sk, chosen))).orElse(null);
            if (pick == null) break;
            chosen.add(pick);
            skills.add(pick.skillId());
            budget -= pick.cost();
        }
        return new NewGameRequest(difficulty, weapon == null ? null : weapon.weaponId(),
                armor == null ? null : armor.armorId(), helmet == null ? null : helmet.helmetId(),
                skills, List.of(), List.of(), origin.name());
    }

    /**
     * 갈래 봇의 원정 준비: 갈래 스킬을 먼저(예산의 60%까지) 고르고, 남은 예산으로 무기 → 갑옷 → 투구.
     * "헬파이어 + 강한 무기"처럼 한 갈래에 몰아 준비하는 사람을 흉내 낸다.
     */
    private NewGameRequest buildSetup(SetupOptionsDTO options) {
        var locked = options.locked();
        int budget = options.budget() + origin.budgetBonus();
        int skillBudget = (int) (budget * 0.6);
        List<SkillInfoDTO> chosen = new ArrayList<>();
        List<Long> skills = new ArrayList<>();
        while (chosen.size() < options.maxSkillPicks()) {
            int left = skillBudget;
            SkillInfoDTO pick = options.skills().stream()
                    .filter(sk -> !locked.skills().contains(sk.skillId()) && sk.cost() > 0 && sk.cost() <= left && !chosen.contains(sk))
                    .max(Comparator.comparingDouble(sk -> skillScore(sk, chosen))).orElse(null);
            if (pick == null || (build.bonus(pick) == 0 && !chosen.isEmpty())) break; // 갈래 밖 스킬로 채우지 않는다
            chosen.add(pick);
            skills.add(pick.skillId());
            skillBudget -= pick.cost();
            budget -= pick.cost();
            if (build.weaponFirst) break;
        }
        WeaponDTO weapon = best(gearFirst(options.weapons().stream().filter(w -> !locked.weapons().contains(w.weaponId())).toList(), WeaponDTO::traits),
                WeaponDTO::scoreCost, build.weaponFirst ? budget : (int) (budget * 0.55));
        budget -= weapon == null ? 0 : weapon.scoreCost();
        ArmorDTO armor = best(gearFirst(options.armors().stream().filter(a -> !locked.armors().contains(a.armorId())).toList(), ArmorDTO::traits),
                ArmorDTO::scoreCost, (int) (budget * 0.6));
        budget -= armor == null ? 0 : armor.scoreCost();
        HelmetDTO helmet = best(gearFirst(options.helmets().stream().filter(h -> !locked.helmets().contains(h.helmetId())).toList(), HelmetDTO::traits),
                HelmetDTO::scoreCost, budget);
        return new NewGameRequest(difficulty, weapon == null ? null : weapon.weaponId(),
                armor == null ? null : armor.armorId(), helmet == null ? null : helmet.helmetId(),
                skills, List.of(), List.of(), origin.name());
    }

    private static <T> T best(List<T> items, ToIntFunction<T> cost, int limit) {
        return items.stream().filter(i -> cost.applyAsInt(i) <= limit)
                .max(Comparator.comparingInt(cost)).orElse(null);
    }

    /* ==================== 장비 종류 ==================== */

    /** 고집하는 장비 종류의 특성 (null이면 숫자만 보고 고른다) */
    private EquipmentTrait gear;

    /**
     * 이 종류의 장비만 고집한다 (종류별 특성의 세기를 비교하는 데 쓴다).
     *
     * @param gear 종류 특성, 없으면 null
     * @return 이 봇
     */
    BotRunner withGear(EquipmentTrait gear) {
        this.gear = gear;
        return this;
    }

    /** 고집하는 종류가 후보에 있으면 그 종류만 남긴다 (다른 부위면 그대로) */
    private <T> List<T> gearFirst(List<T> items, Function<T, List<EquipmentTraitDTO>> traits) {
        List<T> matching = items.stream().filter(i -> hasGear(traits.apply(i))).toList();
        return matching.isEmpty() ? items : matching;
    }

    private boolean hasGear(List<EquipmentTraitDTO> traits) {
        return gear != null && traits != null && traits.stream().anyMatch(t -> t.title().equals(gear.title()));
    }

    /** 고집하는 종류를 이미 착용했으면 같은 종류로만 바꾼다 */
    private boolean keepsGear(ShopItemDTO item) {
        return !hasGear(item.currentTraits()) || hasGear(item.traits());
    }

    /* ==================== 탐험 ==================== */

    private void explore() {
        // 체력이 낮으면 탐험 중에 물약을 마신다
        if (hpRatio() < 0.5 && drinkPotion()) return;
        String path = "SAFE";
        if (policy.dangerPath && hpRatio() > 0.6) path = "DANGER";
        else if (policy.ambushWhenHurt && (policy == BotPolicy.AMBUSH_ONLY || hpRatio() < 0.45)) path = "AMBUSH";
        result.nodesVisited++;
        double hpBefore = hpRatio();
        NodeDTO node = engine.nextNode(member, path);
        if ("WRAITH".equals(node.nodeType())) result.wraiths++;
        if ("BOSS".equals(node.nodeType())) {
            result.bossEntryHp += hpBefore;
            result.bossEntries++;
            result.lastBossEntryHp = hpBefore;
        } else if ("BATTLE".equals(node.nodeType()) || "ELITE".equals(node.nodeType())) {
            result.battleEntryHp += hpBefore;
            result.battleEntries++;
        }
    }

    /* ==================== 전투 ==================== */

    private void battleTurn() {
        List<BattleMonsterDTO> alive = monsters.stream().filter(m -> m.currentHp() > 0).toList();
        result.turnsTaken++;

        if (hpRatio() < 0.35 && hasPotion()) {
            drinkPotion();
            return;
        }

        int incoming = expectedIncoming(alive);
        int hp = status.getCharacterDTO().getCurrentHp();
        // 사람처럼 막는다: 위험한 턴에만, 그리고 두 턴 연속으로는 막지 않는다 (막기만 하면 전투가 끝나지 않는다)
        boolean danger = incoming >= hp * policy.guardIfIncomingOver && !guardedLastTurn;
        GameSkillSlotDTO skill = bestReadySkill(alive.size());

        // 마계화: 체력이 넉넉하면 쿨타임이 남은 더 센 스킬을 피의 대가로 쓴다
        GameSkillSlotDTO bloodSkill = danger ? null : bloodPriceSkill(alive.size(), skill);
        if (bloodSkill != null) skill = bloodSkill;

        if (danger || skill == null) {
            if (skill == null && allCooling()) {
                countForm(engine.passTurn(member));
                guardedLastTurn = false;
            } else {
                countForm(engine.guard(member));
                guardedLastTurn = true;
            }
            return;
        }
        guardedLastTurn = false;
        BattleMonsterDTO target = alive.stream()
                .filter(m -> !"GUARD".equals(m.intent()))
                .min(Comparator.comparingInt(BattleMonsterDTO::currentHp))
                .orElse(alive.get(0));
        countForm(engine.useSkill(member, new SkillUseRequest(skill.getSlotId(), List.of(target.key()))));
    }

    /**
     * 마계화일 때 피의 대가로 쓸 스킬. 대가를 치르고도 HP가 절반 넘게 남고,
     * 쿨타임 스킬이 지금 쓸 수 있는 스킬보다 1.5배 이상 셀 때만 쓴다.
     */
    private GameSkillSlotDTO bloodPriceSkill(int aliveCount, GameSkillSlotDTO ready) {
        Integer price = status.getBloodPrice();
        if (price == null) return null;
        int hp = status.getCharacterDTO().getCurrentHp();
        if (hp - price <= status.getCharacterDTO().getMaxHp() * 0.5) return null;
        GameSkillSlotDTO cooling = status.getSkillSlotDTO().stream()
                .filter(s -> s.getSkill() != null && s.getCoolTime() > 0)
                .max(Comparator.comparingDouble(s -> slotPower(s, aliveCount)))
                .orElse(null);
        if (cooling == null) return null;
        if (ready != null && slotPower(cooling, aliveCount) < slotPower(ready, aliveCount) * 1.5) return null;
        return cooling;
    }

    /** 변신 규칙이 발동한 횟수를 전투 기록에서 센다 */
    private void countForm(TurnResultDTO turn) {
        if (turn == null || turn.log() == null) return;
        for (String line : turn.log()) {
            if (line.startsWith("천상의 방패") || line.startsWith("피의 대가") || line.startsWith("각성!")) result.formActions++;
        }
    }

    /** 이번 턴 예상 피해 (방어 무시, 강공 1.6배, 기절·방어 태세 제외) */
    private int expectedIncoming(List<BattleMonsterDTO> alive) {
        int defense = status.getCharacterDTO().getDefense();
        int total = 0;
        for (BattleMonsterDTO m : alive) {
            if (m.buffs() != null && m.buffs().getOrDefault("STUN", 0) > 0) continue;
            if ("GUARD".equals(m.intent())) continue;
            int atk = "HEAVY".equals(m.intent()) ? (int) Math.round(m.atk() * 1.6) : m.atk();
            total += Math.max((int) Math.ceil(atk * 0.15), atk - defense);
        }
        return total;
    }

    private GameSkillSlotDTO bestReadySkill(int aliveCount) {
        return status.getSkillSlotDTO().stream()
                .filter(s -> s.getSkill() != null && s.getCoolTime() <= 0)
                .max(Comparator.comparingDouble(s -> slotPower(s, aliveCount)))
                .orElse(null);
    }

    private boolean allCooling() {
        return status.getSkillSlotDTO().stream().allMatch(s -> s.getCoolTime() > 0);
    }

    private static double slotPower(GameSkillSlotDTO slot, int aliveCount) {
        double coefficient = slot.getSkill().coefficient() == null ? 1 : slot.getSkill().coefficient().doubleValue();
        double hits = Math.max(1, slot.getSkill().attackCount());
        double targets = slot.getSkill().target() == Target.EnemyAll ? aliveCount : 1;
        return coefficient * hits * targets + slot.getSkill().effectStack() * 0.2;
    }

    static double skillPower(SkillInfoDTO skill) {
        double coefficient = skill.coefficient() == null ? 1 : skill.coefficient().doubleValue();
        double hits = Math.max(1, skill.attackCount());
        double targets = skill.target() == Target.EnemyAll ? 1.8 : 1;
        return coefficient * hits * targets / Math.max(1, skill.cooldown() * 0.5 + 0.5) + skill.effectStack() * 0.2;
    }

    /* ==================== 스킬 조합 ==================== */

    /** 시너지 하나의 값. 스킬 위력(대개 1~3)과 같은 단위로 본다 */
    private static final double SYNERGY_WEIGHT = 1.5;

    /** 스킬 점수: 위력 + (조합을 보는 봇이면) 이 스킬로 새로 켜지는 시너지 */
    private double skillScore(SkillInfoDTO skill, List<SkillInfoDTO> owned) {
        double power = skillPower(skill) + build.bonus(skill);
        if (!policy.seekSynergy) return power;
        List<SkillInfoDTO> after = new ArrayList<>(owned);
        after.add(skill);
        return power + SYNERGY_WEIGHT * (synergyCount(after) - synergyCount(owned));
    }

    private double loadoutValue(List<SkillInfoDTO> skills) {
        return skills.stream().mapToDouble(BotRunner::skillPower).sum() + SYNERGY_WEIGHT * synergyCount(skills);
    }

    /** 실제 엔진의 판정({@link SkillSynergies})으로 센다 */
    private static int synergyCount(List<SkillInfoDTO> skills) {
        return SkillSynergies.of(skills.stream().map(BotRunner::toEntity).toList()).getActiveSynergies().size();
    }

    private static SkillEntity toEntity(SkillInfoDTO dto) {
        return SkillEntity.builder().skillId(dto.skillId()).name(dto.name()).target(dto.target())
                .attackCount(dto.attackCount()).coefficient(dto.coefficient()).statusEffect(dto.statusEffect())
                .effectStack(dto.effectStack()).build();
    }

    private List<SkillInfoDTO> ownedSkills() {
        return status.getSkillSlotDTO().stream().map(GameSkillSlotDTO::getSkill).filter(Objects::nonNull)
                .map(BotRunner::toInfo).toList();
    }

    private static SkillInfoDTO toInfo(SkillDTO sk) {
        return new SkillInfoDTO(null, sk.name(), sk.target(), sk.attackCount(), sk.coefficient(), sk.cost(),
                sk.cooldown(), sk.statusEffect(), sk.effectStack(), sk.description(), sk.basic(), sk.rarity());
    }

    /* ==================== 가호 ==================== */

    /** 원정 중 한 번이라도 켜진 스킬 시너지를 모은다 (끝난 뒤의 상태에는 스킬 정보가 없다) */
    private void trackSynergies() {
        if (status == null || status.getSkillSynergies() == null || status.getSkillSynergies().isEmpty()) return;
        List<String> names = status.getSkillSynergies().stream().map(s -> s.split(" — ")[0]).toList();
        Set<String> seen = new LinkedHashSet<>(result.skillSynergies);
        seen.addAll(names);
        result.skillSynergies = List.copyOf(seen);
        if (names.contains("빈틈 찌르기") && names.contains("재앙의 조율")) result.heavyAndAfflictedTogether = true;
    }

    private void trackAlignment() {
        if (status == null || status.getAlignment() == null) return;
        if (result.formAtNode < 0 && status.getAlignment().form() != null) result.formAtNode = result.nodesVisited;
        if (result.tier3AtNode < 0 && status.getAlignment().tier() >= 3) result.tier3AtNode = result.nodesVisited;
    }

    /* ==================== 조우 ==================== */

    private void encounter(NodeDTO node) {
        List<String> factions = node.encounter() == null ? List.of() : node.encounter().factions();
        int choice;
        if ("CONTRACT".equals(node.nodeType())) {
            boolean sign = policy.signContracts;
            choice = sign ? 0 : 1;
            if (sign) result.contracts++;
        } else {
            // 자기 세력의 선택지가 없으면(특수 노드) 마지막 선택지(떠나기)를 고른다
            int own = factions.indexOf(policy.faction);
            choice = own >= 0 ? own : Math.max(0, factions.size() - 1);
            if (result.tier3AtNode >= 0) result.encountersAfterTier3++;
        }
        engine.chooseEncounter(member, new EncounterChoiceRequest(choice));
    }

    /* ==================== 보상 / 상점 ==================== */

    private void reward(RewardViewDTO reward) {
        if (reward == null) {
            engine.selectReward(member, new RewardSelectRequest("SKIP", null, null));
            return;
        }
        if (!reward.relics().isEmpty()) {
            var relic = reward.relics().stream().max(Comparator.comparingInt(r -> rarityRank(r.rarity()))).orElseThrow();
            engine.selectReward(member, new RewardSelectRequest("RELIC", relic.relicId(), null));
            return;
        }
        List<SkillInfoDTO> owned = ownedSkills();
        SkillInfoDTO bestSkill = reward.skills().stream().max(Comparator.comparingDouble(sk -> skillScore(sk, owned))).orElse(null);
        if (bestSkill != null && tryLearn(bestSkill, "SKILL", false)) return;
        var potion = reward.consumables().stream().filter(c -> c.effectType() == Type.RECOVERY).findFirst();
        if (potion.isPresent()) {
            engine.selectReward(member, new RewardSelectRequest("CONSUMABLE", potion.get().consumableId(), null));
            return;
        }
        engine.selectReward(member, new RewardSelectRequest("SKIP", null, null));
    }

    /** 스킬을 배운다. 가득 찼으면 가장 약한 스킬과 바꾸되, 더 약하면 배우지 않는다 */
    private boolean tryLearn(SkillInfoDTO skill, String type, boolean shop) {
        List<GameSkillSlotDTO> slots = status.getSkillSlotDTO();
        Long replace = null;
        int max = status.getMaxSkillSlots() == 0 ? 8 : status.getMaxSkillSlots();
        if (slots.size() >= max && policy.seekSynergy) {
            // 조합을 보는 봇: 바꾼 뒤의 (스킬 위력 합 + 시너지) 가 가장 큰 칸과 바꾸고, 나아지지 않으면 배우지 않는다
            List<SkillInfoDTO> owned = ownedSkills();
            double before = loadoutValue(owned);
            GameSkillSlotDTO bestSlot = null;
            double bestValue = before;
            for (GameSkillSlotDTO slot : slots) {
                if (slot.getSkill() == null || slot.getSkill().cost() == 0) continue;
                List<SkillInfoDTO> after = new ArrayList<>(owned);
                after.remove(toInfo(slot.getSkill()));
                after.add(skill);
                double value = loadoutValue(after);
                if (value > bestValue) {
                    bestValue = value;
                    bestSlot = slot;
                }
            }
            if (bestSlot == null) return false;
            replace = bestSlot.getSlotId();
        } else if (slots.size() >= max) {
            GameSkillSlotDTO weakest = slots.stream().filter(s -> s.getSkill() != null && s.getSkill().cost() > 0)
                    .min(Comparator.comparingDouble(s -> slotPower(s, 1) + build.bonus(toInfo(s.getSkill())))).orElse(null);
            if (weakest == null || slotPower(weakest, 1) + build.bonus(toInfo(weakest.getSkill())) >= skillPower(skill) + build.bonus(skill)) return false;
            replace = weakest.getSlotId();
        }
        if (shop) {
            engine.buyItem(member, new PurchaseRequest(type, skill.skillId(), replace));
        } else {
            engine.selectReward(member, new RewardSelectRequest(type, skill.skillId(), replace));
        }
        return true;
    }

    /**
     * 상점: 사람처럼 쓸모 있는 것부터 산다.
     * 1) 지금 장비보다 보너스가 큰 장비 (오르는 폭이 큰 것부터) 2) 유물 (등급이 높은 것부터)
     * 3) 지금 가진 가장 약한 스킬보다 센 스킬 4) 회복 물약 (2개까지). 물약 하나 값은 끝까지 남긴다
     */
    private void shop() {
        List<ShopItemDTO> items = new ArrayList<>(engine.getShop(member));
        items.sort(Comparator.comparingInt(this::shopPriority));
        int reserve = items.stream().filter(BotRunner::isPotionName).mapToInt(ShopItemDTO::price).min().orElse(0);
        for (ShopItemDTO item : items) {
            if (item.sold()) continue;
            int gold = status.getStateDTO().getGold();
            boolean affordable = item.price() <= gold - (isPotionName(item) ? 0 : reserve);
            boolean buy = affordable && switch (item.itemType()) {
                case "WEAPON", "ARMOR", "HELMET" -> item.bonus() != null && item.bonus() > nullToZero(item.currentBonus()) && keepsGear(item);
                case "RELIC" -> true;
                case "CONSUMABLE" -> potionCount() < 2 && isPotionName(item);
                default -> false;
            };
            try {
                if ("SKILL".equals(item.itemType()) && affordable) {
                    SkillInfoDTO skill = skillOf(item);
                    if (skill != null && tryLearn(skill, "SKILL", true)) status = engine.getView(member).status();
                } else if (buy) {
                    status = engine.buyItem(member, new PurchaseRequest(item.itemType(), item.itemId(), null));
                }
            } catch (Exception ignored) {
                // 살 수 없었다 (골드 부족 등)
            }
        }
        engine.leaveShop(member);
    }

    private int shopPriority(ShopItemDTO item) {
        return switch (item.itemType()) {
            case "WEAPON", "ARMOR", "HELMET" -> -(nullToZero(item.bonus()) - nullToZero(item.currentBonus())) * 10;
            case "RELIC" -> 1000 - rarityRank(item.rarity()) * 10;
            case "SKILL" -> 2000;
            default -> 3000;
        };
    }

    /** 상점의 스킬 진열품을 카탈로그 스킬로 (능력 비교용) */
    private SkillInfoDTO skillOf(ShopItemDTO item) {
        if (skillCatalog == null) skillCatalog = gameStateService.getSetupOptions(member).skills(); // 잠긴 스킬은 가려져 있다
        return skillCatalog.stream().filter(sk -> sk.skillId().equals(item.itemId())).findFirst().orElse(null);
    }

    private List<SkillInfoDTO> skillCatalog;

    /**
     * 상점 스킬 비교에 쓸 전체 스킬 목록. 원정 준비 응답은 잠긴 스킬을 가리므로 시뮬레이션이 카탈로그를 따로 넘긴다.
     *
     * @param catalog 전체 스킬
     * @return 이 봇
     */
    BotRunner withSkillCatalog(List<SkillInfoDTO> catalog) {
        this.skillCatalog = catalog;
        return this;
    }

    /**
     * 이 출신으로 원정을 시작한다 (회원에게 열려 있어야 한다).
     *
     * @param origin 출신
     * @return 이 봇
     */
    BotRunner withOrigin(Origin origin) {
        this.origin = origin;
        return this;
    }

    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static int rarityRank(Rarity rarity) {
        return rarity == null ? 0 : rarity.ordinal();
    }

    private static boolean isPotionName(ShopItemDTO item) {
        return item.name() != null && item.name().contains("회복");
    }

    /* ==================== 소모품 ==================== */

    private boolean hasPotion() {
        return potionCount() > 0;
    }

    private int potionCount() {
        return (int) status.getConsumableInventoryDTO().stream()
                .filter(c -> c.getConsumable() != null && c.getConsumable().effectType() == Type.RECOVERY).count();
    }

    private boolean drinkPotion() {
        GameConsumableInventoryDTO potion = status.getConsumableInventoryDTO().stream()
                .filter(c -> c.getConsumable() != null && c.getConsumable().effectType() == Type.RECOVERY)
                .findFirst().orElse(null);
        if (potion == null) return false;
        engine.useConsumable(member, new ConsumableUseRequest(potion.getSlotId()));
        result.potions++;
        return true;
    }

    private double hpRatio() {
        var c = status.getCharacterDTO();
        return c == null || c.getMaxHp() == 0 ? 1 : (double) c.getCurrentHp() / c.getMaxHp();
    }
}
