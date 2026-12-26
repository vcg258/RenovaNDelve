package com.renovandelve.sim;

import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.game.engine.Alignment;
import com.renovandelve.game.engine.Origin;
import com.renovandelve.game.dto.request.NewGameRequest;
import com.renovandelve.game.repository.GameStateRepository;
import com.renovandelve.ai.service.AsyncPrefetchService;
import com.renovandelve.ai.service.GameDataEtlService;
import com.renovandelve.ai.service.MonsterRagService;
import com.renovandelve.ai.service.RunReviewService;
import com.renovandelve.ai.service.WraithVoiceService;
import com.renovandelve.game.engine.KingdomState;
import com.renovandelve.game.service.GameEngineService;
import com.renovandelve.game.service.GameStateService;
import com.renovandelve.game.service.KingdomService;
import com.renovandelve.game.dto.SkillInfoDTO;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import com.renovandelve.catalog.mapper.CatalogMapper;
import com.renovandelve.catalog.repository.ArmorRepository;
import com.renovandelve.catalog.repository.HelmetRepository;
import com.renovandelve.catalog.repository.RelicRepository;
import com.renovandelve.catalog.repository.SkillRepository;
import com.renovandelve.catalog.repository.WeaponRepository;
import com.renovandelve.collection.domain.CollectionArmorEntity;
import com.renovandelve.collection.domain.CollectionHelmetEntity;
import com.renovandelve.collection.domain.CollectionRelicEntity;
import com.renovandelve.collection.domain.CollectionSkillEntity;
import com.renovandelve.collection.domain.CollectionWeaponEntity;
import com.renovandelve.collection.repository.CollectionArmorRepository;
import com.renovandelve.collection.repository.CollectionHelmetRepository;
import com.renovandelve.collection.repository.CollectionRelicRepository;
import com.renovandelve.collection.repository.CollectionSkillRepository;
import com.renovandelve.collection.repository.CollectionWeaponRepository;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * 밸런스 시뮬레이션. 실제 게임 엔진(서비스·저장소·Redis 세션)을 그대로 쓰고, AI만 서버 폴백으로 대체한다.
 *
 * - 노드 생성: MonsterRagService가 실패하면 엔진이 쓰는 폴백(랜덤 몬스터 / 기본 조우)을 그대로 쓴다
 * - 회고·망령 대사·프리페치·대화 기록·임베딩 동기화는 목 (LLM·임베딩 비용 없음)
 * - 왕국 정세는 균형으로 고정 (시뮬레이션 자체의 선택이 정세를 바꾸지 않게)
 *
 * 별도 DB와 Redis를 쓴다. 실행:
 * <pre>
 * RD_SIM=true RD_SIM_DB_URL=jdbc:postgresql://localhost:5433/renova_sim RD_SIM_DB_PASSWORD=... \
 *   RD_SIM_REDIS_PORT=6380 RD_SIM_RUNS=100 ./gradlew test --tests '*BalanceSimulation'
 * </pre>
 * 결과는 RD_SIM_OUT(기본 build/balance-report.md)에 표로 남는다.
 */
@EnabledIfEnvironmentVariable(named = "RD_SIM", matches = "true")
@SpringBootTest(properties = {
        "spring.datasource.url=${RD_SIM_DB_URL}",
        "spring.datasource.password=${RD_SIM_DB_PASSWORD}",
        "spring.data.redis.port=${RD_SIM_REDIS_PORT:6380}",
        "renovaNDelve.ai.daily-limit=0", // 시뮬레이션이 상한을 써 버리면 정해 둔 노드 대신 폴백이 나온다
        "spring.datasource.hikari.maximum-pool-size=16",
        "renovaNDelve.game.special-node-chance=${RD_SIM_SPECIAL_CHANCE:0.30}", // 0이면 특수 노드 없이 비교
        "logging.level.root=WARN",
        "logging.level.com.renovandelve=ERROR",
        "logging.level.org.hibernate.SQL=OFF",
        "spring.jpa.show-sql=false",
})
class BalanceSimulation {

    @MockitoBean private MonsterRagService monsterRagService;
    @MockitoBean private RunReviewService runReviewService;
    @MockitoBean private WraithVoiceService wraithVoiceService;
    @MockitoBean private AsyncPrefetchService asyncPrefetchService;
    @MockitoBean private ChatMemory chatMemory;
    @MockitoBean private GameDataEtlService gameDataEtlService;
    @MockitoBean private KingdomService kingdomService;

    @Autowired private GameEngineService engine;
    @Autowired private GameStateService gameStateService;
    @Autowired private MemberRepository memberRepository;
    @Autowired private GameStateRepository gameStateRepository;
    @Autowired private CatalogMapper catalogMapper;

    @Test
    void simulate() throws Exception {
        when(monsterRagService.chat(anyInt(), anyInt(), anyString())).thenThrow(new IllegalStateException("simulation"));
        when(wraithVoiceService.appearance(any())).thenReturn("망령");
        when(kingdomService.currentState()).thenReturn(KingdomState.BALANCE);

        int runs = Integer.parseInt(System.getenv().getOrDefault("RD_SIM_RUNS", "100"));
        int threads = Integer.parseInt(System.getenv().getOrDefault("RD_SIM_THREADS", "8"));
        List<String> difficulties = List.of(System.getenv().getOrDefault("RD_SIM_DIFFICULTIES", "EASY,NORMAL,HARD,HELL").split(","));
        List<BotPolicy> policies = new ArrayList<>();
        for (String p : System.getenv().getOrDefault("RD_SIM_POLICIES", "CAUTIOUS,BALANCED,GREEDY").split(",")) {
            policies.add(BotPolicy.valueOf(p));
        }
        List<BotBuild> builds = new ArrayList<>();
        for (String b : System.getenv().getOrDefault("RD_SIM_BUILDS", "NONE").split(",")) {
            builds.add(BotBuild.valueOf(b));
        }
        // 고집할 장비 종류 (EquipmentTrait 이름, 예: RD_SIM_GEARS=FLOW,VITAL). 비우면 숫자만 보고 고른다
        List<EquipmentTrait> gears = new ArrayList<>();
        for (String g : System.getenv().getOrDefault("RD_SIM_GEARS", "").split(",")) {
            gears.add(g.isBlank() ? null : EquipmentTrait.valueOf(g.trim()));
        }
        // 도감을 모두 채운 회원으로 돌린다 (해금이 끝난 후반 플레이어: 희귀·영웅을 원정 준비에서 고르고 예산도 최대)
        boolean unlockAll = "true".equals(System.getenv("RD_SIM_UNLOCK_ALL"));
        // 출신 (결말로 여는 시작 캐릭터). 방랑자가 아니면 그 결말을 본 회원으로 만든다
        Origin origin = Origin.from(System.getenv("RD_SIM_ORIGIN"));
        // 가호 단계 기준을 바꿔서 잰다 (예: RD_SIM_TIERS=4,9,16). 이 JVM 안에서만 바뀌고 코드의 값은 그대로다
        String tiers = System.getenv("RD_SIM_TIERS");
        if (tiers != null && !tiers.isBlank()) {
            String[] parts = tiers.split(",");
            for (int i = 0; i < Alignment.MAX_TIER; i++) Alignment.TIER_THRESHOLDS[i] = Integer.parseInt(parts[i].trim());
        }
        String tag = String.valueOf(System.currentTimeMillis() % 100000);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        // 원정 준비 응답은 잠긴 스킬을 가리므로, 상점 스킬 비교용 전체 목록은 카탈로그에서 바로 만든다
        List<SkillInfoDTO> skillCatalog = catalogMapper.toSkillInfoDTOs(skillRepository.findAll());
        Map<String, List<Future<List<RunResult>>>> futures = new TreeMap<>();
        for (String difficulty : difficulties) {
            for (BotPolicy policy : policies) {
              for (BotBuild build : builds) {
               for (EquipmentTrait gear : gears) {
                List<Future<List<RunResult>>> list = new ArrayList<>();
                // 망령은 회원별로 이어지므로 봇 하나가 여러 판을 연달아 플레이한다. 한 회원의 판은 한 작업 안에서 차례로 돈다
                int members = Math.min(threads, runs);
                for (int m = 0; m < members; m++) {
                    MemberEntity member = memberRepository.save(MemberEntity.builder()
                            .loginId("sim_%s_%s_%s_%s_%s_%d".formatted(tag, difficulty, policy, build, gear, m).toLowerCase())
                            .passwordHash("x").nickname("sim").build());
                    if (unlockAll) unlockAll(member);
                    if (origin != Origin.WANDERER) unlockOrigin(member, origin);
                    int count = runs / members + (m < runs % members ? 1 : 0);
                    list.add(pool.submit(() -> {
                        List<RunResult> results = new ArrayList<>();
                        for (int i = 0; i < count; i++) {
                            results.add(new BotRunner(engine, gameStateService, member, policy, difficulty, i + 1, build)
                                    .withSkillCatalog(skillCatalog).withOrigin(origin).withGear(gear).play());
                        }
                        return results;
                    }));
                }
                futures.put(difficulty + "/" + policy + (build == BotBuild.NONE ? "" : "/" + build)
                        + (gear == null ? "" : "/" + gear.getTitle()), list);
               }
              }
            }
        }

        StringBuilder report = new StringBuilder();
        StringBuilder extra = new StringBuilder();
        StringBuilder growth = new StringBuilder();
        StringBuilder pace = new StringBuilder();
        report.append(Summary.HEADER);
        extra.append(System.lineSeparator()).append(Summary.EXTRA_HEADER);
        growth.append(System.lineSeparator()).append(Summary.GROWTH_HEADER);
        pace.append(System.lineSeparator()).append(Summary.PACE_HEADER);
        for (var entry : futures.entrySet()) {
            List<RunResult> results = new ArrayList<>();
            for (Future<List<RunResult>> f : entry.getValue()) results.addAll(f.get());
            Summary summary = Summary.of(entry.getKey(), results);
            report.append(summary.row()).append(System.lineSeparator());
            extra.append(summary.extraRow()).append(System.lineSeparator());
            growth.append(summary.growthRow()).append(System.lineSeparator());
            pace.append(summary.paceRow()).append(System.lineSeparator());
        }
        report.append(extra).append(growth).append(pace);
        pool.shutdown();

        String out = System.getenv().getOrDefault("RD_SIM_OUT", "build/balance-report.md");
        Files.writeString(Path.of(out), report.toString(), StandardCharsets.UTF_8);
        System.out.println(report);
    }

    @Autowired private WeaponRepository weaponRepository;
    @Autowired private ArmorRepository armorRepository;
    @Autowired private HelmetRepository helmetRepository;
    @Autowired private SkillRepository skillRepository;
    @Autowired private RelicRepository relicRepository;
    @Autowired private CollectionWeaponRepository collectionWeaponRepository;
    @Autowired private CollectionArmorRepository collectionArmorRepository;
    @Autowired private CollectionHelmetRepository collectionHelmetRepository;
    @Autowired private CollectionSkillRepository collectionSkillRepository;
    @Autowired private CollectionRelicRepository collectionRelicRepository;

    // 헬퍼 메서드

    /** 회원의 도감에 장비·스킬·유물을 모두 올린다 (원정 준비 해금 + 예산 최대) */
    /** 그 출신을 여는 결말을 본 것처럼, 성향을 맞춘 클리어 기록 하나를 남긴다 */
    private void unlockOrigin(MemberEntity member, Origin origin) {
        var game = gameStateService.createNewGame(new NewGameRequest("EASY", null, null, null, List.of(), List.of(), List.of(), null), member);
        if (origin.getFaction() != null) {
            // 결말 세력은 단독 1위이면서 성향 3 이상이어야 한다(Alignment.dominant). 한 번만 올리면 중립 결말로 잡힌다
            for (int i = 0; i < 3; i++) game.gainAffinity(origin.getFaction());
        }
        game.finish(true);
        gameStateRepository.save(game);
    }

    private void unlockAll(MemberEntity member) {
        weaponRepository.findAll().forEach(w -> collectionWeaponRepository.save(CollectionWeaponEntity.of(member, w)));
        armorRepository.findAll().forEach(a -> collectionArmorRepository.save(CollectionArmorEntity.of(member, a)));
        helmetRepository.findAll().forEach(h -> collectionHelmetRepository.save(CollectionHelmetEntity.of(member, h)));
        skillRepository.findAll().forEach(s -> collectionSkillRepository.save(CollectionSkillEntity.of(member, s)));
        relicRepository.findAll().forEach(r -> collectionRelicRepository.save(CollectionRelicEntity.of(member, r)));
    }
}
