package com.renovandelve.game.service;

import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.global.exception.ErrorCode;
import com.renovandelve.ai.service.AiCallRunner;
import com.renovandelve.ai.service.AiDailyBudget;
import org.mockito.Spy;
import com.renovandelve.catalog.mapper.CatalogMapperImpl;
import com.renovandelve.catalog.mapper.CatalogMapper;
import com.renovandelve.catalog.service.MonsterService;

import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.anyDouble;
import com.renovandelve.game.dto.request.SkillDiscardRequest;
import com.renovandelve.catalog.domain.EquipmentSet;
import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.weaponentity.Type;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.game.domain.GameEquipmentEntity;
import com.renovandelve.game.domain.GameCharacterEntity;
import com.renovandelve.game.domain.GameSkillSlotEntity;
import com.renovandelve.catalog.domain.relicentity.RelicEntity;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.skillentity.Target;
import com.renovandelve.game.dto.request.RewardSelectRequest;
import com.renovandelve.game.dto.request.SkillUseRequest;
import com.renovandelve.game.dto.response.TurnResultDTO;
import com.renovandelve.game.engine.Pact;
import com.renovandelve.game.engine.RewardOptions;
import com.renovandelve.game.engine.SessionMonster;
import com.renovandelve.game.engine.ShopStockItem;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.game.domain.gamestateentity.GameStateEntity;
import com.renovandelve.catalog.dto.MonsterDTO;
import com.renovandelve.game.dto.request.EncounterChoiceRequest;
import com.renovandelve.ai.dto.response.AsyncStageResponseDTO;
import com.renovandelve.ai.dto.response.Encounter;
import com.renovandelve.game.dto.response.GameSummaryDTO;
import com.renovandelve.game.dto.response.NodeDTO;
import com.renovandelve.game.dto.response.RewardViewDTO;
import com.renovandelve.game.dto.response.ShopItemDTO;
import com.renovandelve.collection.service.CollectionService;
import com.renovandelve.game.engine.EncounterChoice;
import com.renovandelve.game.engine.GameSession;
import com.renovandelve.game.engine.SpecialNode;
import com.renovandelve.game.engine.DemonContract;
import com.renovandelve.game.engine.FactionForm;
import com.renovandelve.catalog.repository.ConsumableRepository;
import com.renovandelve.game.repository.GameConsumableInventoryRepository;
import com.renovandelve.game.repository.GameRelicInventoryRepository;
import com.renovandelve.game.repository.GameStateRepository;
import com.renovandelve.catalog.repository.MonsterBaseStatusRepository;
import com.renovandelve.catalog.repository.RelicRepository;
import com.renovandelve.catalog.repository.SkillRepository;
import com.renovandelve.ai.service.AsyncPrefetchService;
import com.renovandelve.ai.service.MonsterRagService;
import com.renovandelve.ai.service.WraithVoiceService;
import com.renovandelve.game.domain.WraithEntity;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.test.util.ReflectionTestUtils;
import com.renovandelve.ai.service.RunReviewService;
import com.renovandelve.ai.dto.response.RunReviewDTO;
import com.renovandelve.game.service.redis.GameSessionService;
import com.renovandelve.ai.service.StageCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.renovandelve.game.mapper.GameMapper;
import com.renovandelve.game.mapper.GameMapperImpl;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import com.renovandelve.game.engine.Alignment;
import com.renovandelve.game.engine.Faction;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 게임 엔진의 노드 진행 규칙 테스트.
 *
 * 검증 대상은 "AI가 무엇을 돌려주든 서버가 지키는 규칙"이다.
 * AI(MonsterRagService)와 저장소는 모두 목으로 대체하므로 DB / Redis / OpenAI 없이 돈다.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GameEngineServiceImplTest {

    private static final long GAME_ID = 7L;
    private static final String CONVERSATION_ID = "game-7";
    /** 변신 기준(2단계)과 3단계 기준. 기준을 바꿔도 테스트가 따라가게 상수에서 읽는다 */
    private static final int FORM = Alignment.TIER_THRESHOLDS[FactionForm.FORM_TIER - 1];
    private static final int TIER3 = Alignment.TIER_THRESHOLDS[2];

    @Mock private GameStateRepository gameStateRepository;
    @Mock private MonsterBaseStatusRepository monsterBaseStatusRepository;
    @Mock private SkillRepository skillRepository;
    @Mock private RelicRepository relicRepository;
    @Mock private ConsumableRepository consumableRepository;
    @Mock private GameRelicInventoryRepository gameRelicInventoryRepository;
    @Mock private GameConsumableInventoryRepository gameConsumableInventoryRepository;
    @Mock private MonsterService monsterService;
    @Mock private MonsterRagService monsterRagService;
    @Mock private BattleService battleService;
    @Mock private BattleResultService battleResultService;
    @Mock private ShopService shopService;
    @Mock private GameSessionService gameSessionService;
    @Mock private StatusAssembler statusAssembler;
    @Spy private CatalogMapper catalogMapper = new CatalogMapperImpl();
    @Spy private GameMapper gameMapper = new GameMapperImpl(new CatalogMapperImpl());
    @Spy private AiCallRunner aiCallRunner = new AiCallRunner();
    @Mock private AiDailyBudget aiDailyBudget;
    @Mock private RunReviewService runReviewService;
    @Mock private ChatMemory chatMemory;
    @Mock private StageCacheService stageCacheService;
    @Mock private SkillSlotService skillSlotService;
    @Mock private CollectionService collectionService;
    @Mock private WraithService wraithService;
    @Mock private WraithVoiceService wraithVoiceService;
    @Mock private AsyncPrefetchService asyncPrefetchService;
    @Mock private ChronicleService chronicleService;

    @InjectMocks private GameEngineServiceImpl engine;

    private MemberEntity member;
    private GameSession session;

    @BeforeEach
    void setUp() {
        when(aiDailyBudget.tryAcquire(anyString(), anyLong())).thenReturn(true);
        member = mock(MemberEntity.class);
        when(member.getMemberId()).thenReturn(1L);

        session = new GameSession();
        session.setGameStateId(GAME_ID);
        when(gameSessionService.getOrCreate(GAME_ID)).thenReturn(session);
        when(gameSessionService.get(GAME_ID)).thenReturn(session);
        when(monsterBaseStatusRepository.findByStageAndDifficulty(any(Short.class), any(Short.class)))
                .thenReturn(Optional.empty());
        engine.contractOfferChance = 0; // 계약 제안은 계약 테스트에서만 켠다
        engine.specialNodeChance = 0;   // 특수 노드도 특수 노드 테스트에서만 켠다
    }

    // 보스 노드

    @Test
    @DisplayName("보스 노드에서는 AI가 조우를 돌려줘도 보스전으로 강제 전환한다")
    void bossNodeForcesBossBattle() {
        activeGame(1, 9); // 다음이 10번째 노드
        when(monsterRagService.chat(1, 10, CONVERSATION_ID))
                .thenReturn(AsyncStageResponseDTO.encounter("AI가 쓴 서사", new Encounter("상황", List.of("a", "b", "c"))));
        when(monsterService.getRandomMonsterBoss()).thenReturn(List.of(monster("악마화된 왕", 2)));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("BOSS");
        assertThat(node.story()).isEqualTo("AI가 쓴 서사"); // 서사는 살리고 종류만 바꾼다
        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_BATTLE);
        assertThat(session.getMonsters()).hasSize(1);
        assertThat(session.getMonsters().get(0).getMonsterType()).isEqualTo((short) 2);
    }

    // AI 폴백

    @Test
    @DisplayName("AI 호출이 실패해도 랜덤 몬스터와 기본 서사로 노드가 만들어진다")
    void aiFailureFallsBackToRandomMonsters() {
        activeGame(1, 9);
        when(monsterRagService.chat(anyInt(), anyInt(), anyString())).thenThrow(new RuntimeException("OpenAI 502"));
        when(monsterService.getRandomMonsterBoss()).thenReturn(List.of(monster("유혹의 마왕", 2)));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("BOSS");
        assertThat(node.story()).isNotBlank();
        assertThat(session.getMonsters()).extracting("name").containsExactly("유혹의 마왕");
    }

    @Test
    @DisplayName("서비스 전체의 하루 AI 상한을 넘으면 AI를 부르지 않고 폴백으로 노드를 만든다")
    void dailyAiBudgetExhaustedSkipsAi() {
        activeGame(1, 9);
        when(aiDailyBudget.tryAcquire(anyString(), anyLong())).thenReturn(false);
        when(monsterService.getRandomMonsterBoss()).thenReturn(List.of(monster("유혹의 마왕", 2)));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("BOSS");
        assertThat(node.story()).isNotBlank();
        verify(monsterRagService, never()).chat(anyInt(), anyInt(), anyString());
    }

    @Test
    @DisplayName("AI 응답이 시간 상한을 넘기면 기다리지 않고 폴백한다")
    void aiTimeoutFallsBack() {
        activeGame(1, 9);
        engine.aiNodeBudgetSeconds = 1;
        when(monsterRagService.chat(anyInt(), anyInt(), anyString())).thenAnswer(invocation -> {
            Thread.sleep(20_000);
            return AsyncStageResponseDTO.battle("늦게 도착한 서사", List.of(monster("늦은 몬스터", 2)));
        });
        when(monsterService.getRandomMonsterBoss()).thenReturn(List.of(monster("뼈의 군주", 2)));

        long started = System.currentTimeMillis();
        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(System.currentTimeMillis() - started).isLessThan(10_000);
        assertThat(node.story()).isNotEqualTo("늦게 도착한 서사");
        assertThat(session.getMonsters()).extracting("name").containsExactly("뼈의 군주");
    }

    // 멱등 / 단계 검증

    @Test
    @DisplayName("이미 전투 중이면 AI를 다시 부르지 않고 현재 노드를 그대로 돌려준다")
    void nextNodeIsIdempotentDuringBattle() {
        GameStateEntity gameState = activeGame(1, 3);
        session.setPhase(GameSession.PHASE_BATTLE);
        session.setNodeType("BATTLE");
        session.setStory("진행 중인 전투의 서사");

        NodeDTO node = engine.nextNode(member, "DANGER");

        assertThat(node.nodeType()).isEqualTo("BATTLE");
        assertThat(node.story()).isEqualTo("진행 중인 전투의 서사");
        assertThat(gameState.getCurrentNodeId()).isEqualTo(3L); // 노드가 전진하지 않는다
        verify(monsterRagService, never()).chat(anyInt(), anyInt(), anyString());
    }

    @Test
    @DisplayName("보상을 고르는 중에는 다음 노드로 갈 수 없다")
    void nextNodeRejectedOutsideExplorePhase() {
        activeGame(1, 3);
        session.setPhase(GameSession.PHASE_REWARD);

        assertThatThrownBy(() -> engine.nextNode(member, "SAFE"))
                .isInstanceOf(BusinessException.class);
        verify(monsterRagService, never()).chat(anyInt(), anyInt(), anyString());
    }

    // 난이도는 서버 책임

    @Test
    @DisplayName("스테이지 1에서는 AI가 엘리트를 여럿 골라도 한 마리만 나온다")
    void elitesAreLimitedInEarlyStages() {
        activeGame(1, 1);
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.battle("서사",
                List.of(monster("기사단장", 1), monster("망령 기사", 1), monster("고블린", 0))));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("ELITE");
        assertThat(session.getMonsters()).extracting("name").containsExactly("기사단장", "고블린");
    }

    @Test
    @DisplayName("몬스터 능력치는 AI가 아니라 서버가 정한다: 등급이 높을수록 강하다")
    void monsterStatsComeFromServer() {
        activeGame(3, 1);
        when(monsterRagService.chat(3, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.battle("서사",
                List.of(monster("고블린", 0), monster("기사단장", 1))));

        engine.nextNode(member, "SAFE");

        var normal = session.getMonsters().get(0);
        var elite = session.getMonsters().get(1);
        assertThat(normal.getAtk()).isPositive();
        assertThat(elite.getAtk()).isGreaterThan(normal.getAtk());
        assertThat(elite.getDef()).isGreaterThanOrEqualTo(normal.getDef());
        assertThat(normal.getCurrentHp()).isEqualTo(normal.getMaxHp());
    }

    // 조우

    @Test
    @DisplayName("조우 선택지는 항상 [천상, 마계, 인간] 순서의 3개이고 문구만 AI의 것이다")
    void encounterChoicesFollowFactionOrder() {
        activeGame(1, 1);
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.encounter("서사",
                new Encounter("상황", List.of("빛에 맡긴다", "손을 잡는다", "스스로 연다"))));

        NodeDTO node = engine.nextNode(member, "DANGER");

        assertThat(node.nodeType()).isEqualTo("ENCOUNTER");
        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_ENCOUNTER);
        assertThat(session.getChoices()).extracting("faction").containsExactly("HEAVEN", "ABYSS", "HUMAN");
        assertThat(session.getChoices()).extracting("label").containsExactly("빛에 맡긴다", "손을 잡는다", "스스로 연다");
        assertThat(session.getPath()).isEqualTo("SAFE"); // 조우에는 갈림길이 영향을 주지 않는다
    }

    @Test
    @DisplayName("AI가 선택지 문구를 주지 못해도 기본 문구로 3개가 만들어진다")
    void encounterWithoutSelectionsStillHasThreeChoices() {
        activeGame(1, 1);
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.encounter("서사",
                new Encounter("상황", List.of())));

        engine.nextNode(member, "SAFE");

        assertThat(session.getChoices()).hasSize(3);
        assertThat(session.getChoices()).allSatisfy(choice -> assertThat(choice.getLabel()).isNotBlank());
    }

    @Test
    @DisplayName("범위를 벗어난 선택지 번호는 거부한다")
    void invalidEncounterChoiceIsRejected() {
        activeGame(1, 2);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setChoices(new ArrayList<>(List.of(choice("HEAVEN", "NOTHING"))));

        assertThatThrownBy(() -> engine.chooseEncounter(member, new EncounterChoiceRequest(5)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("조우에서 고른 세력이 성향으로 쌓이고, 선택이 AI 대화 기록에 남고, 미리 만든 다음 노드는 버려진다")
    void encounterChoiceIsRememberedAndInvalidatesPrefetch() {
        GameStateEntity gameState = activeGame(1, 2);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("갈라진 제단 앞");
        session.setChoices(new ArrayList<>(List.of(choice("HEAVEN", "NOTHING"), choice("ABYSS", "NOTHING"))));

        engine.chooseEncounter(member, new EncounterChoiceRequest(1));

        assertThat(gameState.getAbyssAffinity()).isEqualTo(1);
        assertThat(gameState.getHeavenAffinity()).isZero();
        verify(chatMemory).add(eq(CONVERSATION_ID), any(Message.class));
        verify(stageCacheService).delete(CONVERSATION_ID, 1, 3);
    }

    @Test
    @DisplayName("3단계를 넘긴 세력을 또 고르면 헌신 보상을 받고, 결과 문구에 드러난다")
    void devotionBeyondThirdTier() {
        GameStateEntity gameState = activeGame(1, 2);
        for (int i = 0; i < TIER3; i++) gameState.gainAffinity(Faction.ABYSS);
        GameCharacterEntity character = gameState.getGameCharacter().get(0);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setChoices(new ArrayList<>(List.of(choice("HEAVEN", "NOTHING"), choice("ABYSS", "NOTHING"))));

        var outcome = engine.chooseEncounter(member, new EncounterChoiceRequest(1));

        assertThat(gameState.getAbyssAffinity()).isEqualTo(TIER3 + 1);
        assertThat(character.getAttack()).isEqualTo(10 + Alignment.DEVOTION_ATTACK);
        assertThat(outcome.text()).contains("마계").contains("헌신");
    }

    @Test
    @DisplayName("3단계에 막 닿는 선택이나 다른 세력을 고른 선택에는 헌신 보상이 없다")
    void noDevotionAtThresholdOrOtherFaction() {
        GameStateEntity gameState = activeGame(1, 2);
        for (int i = 0; i < TIER3 - 1; i++) gameState.gainAffinity(Faction.ABYSS);
        GameCharacterEntity character = gameState.getGameCharacter().get(0);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setChoices(new ArrayList<>(List.of(choice("HEAVEN", "NOTHING"), choice("ABYSS", "NOTHING"))));

        var reached = engine.chooseEncounter(member, new EncounterChoiceRequest(1)); // 3단계에 막 닿는 선택

        assertThat(character.getAttack()).isEqualTo(10);
        assertThat(reached.text()).doesNotContain("헌신");

        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setChoices(new ArrayList<>(List.of(choice("HEAVEN", "NOTHING"), choice("ABYSS", "NOTHING"))));
        var other = engine.chooseEncounter(member, new EncounterChoiceRequest(0)); // 천상을 고름

        assertThat(character.getMaxHp()).isEqualTo(50);
        assertThat(other.text()).doesNotContain("헌신");
    }

    // 갈림길

    @Test
    @DisplayName("위험한 길: 적 공격력과 HP가 25% 오르고, 무엇이 적용됐는지 노드에 실려 나간다")
    void dangerPathStrengthensEnemies() {
        enterBattle("SAFE");
        int safeAtk = session.getMonsters().get(0).getAtk();
        assertThat(session.getPathNote()).isNull();

        NodeDTO node = enterBattle("DANGER");
        var danger = session.getMonsters().get(0);

        assertThat(danger.getAtk()).isEqualTo((int) Math.round(safeAtk * 1.10));
        // HP는 개체마다 +-10% 편차가 있으므로 범위로 본다: 기본 65 x 0.9 x 1.10 ~ 65 x 1.1 x 1.10
        assertThat(danger.getMaxHp()).isBetween(63, 80).isEqualTo(danger.getCurrentHp());
        assertThat(session.getPath()).isEqualTo("DANGER");
        assertThat(node.path()).isEqualTo("DANGER");
        assertThat(node.pathNote()).contains("위험한 길").contains("+10%");
    }

    @Test
    @DisplayName("은밀한 길: 적 전원이 기절 1스택으로 시작하고 능력치는 그대로다")
    void ambushPathStunsEveryEnemy() {
        enterBattle("SAFE");
        int safeAtk = session.getMonsters().get(0).getAtk();

        NodeDTO node = enterBattle("AMBUSH");

        assertThat(session.getMonsters()).hasSize(2).allSatisfy(monster -> {
            assertThat(monster.getBuffs()).containsEntry(BattleServiceImpl.BUFF_STUN, 1);
            assertThat(monster.getAtk()).isEqualTo(safeAtk);
        });
        assertThat(node.monsters()).allSatisfy(monster -> assertThat(monster.buffs()).containsKey("STUN"));
        assertThat(node.pathNote()).contains("첫 턴에 움직이지 못한다").contains("20%");
    }

    @Test
    @DisplayName("알 수 없는 길 값은 기본 길로 처리한다")
    void unknownPathFallsBackToSafe() {
        NodeDTO node = enterBattle("TELEPORT");

        assertThat(session.getPath()).isEqualTo("SAFE");
        assertThat(node.pathNote()).isNull();
    }

    @Test
    @DisplayName("조우 노드에서는 길 효과가 없고, 고른 길이 무시됐다는 안내가 나간다")
    void encounterTellsPathWasIgnored() {
        activeGame(1, 1);
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.encounter("서사",
                new Encounter("상황", List.of("a", "b", "c"))));

        NodeDTO node = engine.nextNode(member, "DANGER");

        assertThat(node.path()).isNull();
        assertThat(node.pathNote()).contains("위험한 길").contains("적용되지 않는다");
    }

    @Test
    @DisplayName("새로고침(재진입)해도 적용된 길과 안내가 그대로 복원된다")
    void pathNoteSurvivesReentry() {
        enterBattle("DANGER");

        NodeDTO again = engine.nextNode(member, "SAFE"); // 전투 중 재진입: 멱등

        assertThat(again.path()).isEqualTo("DANGER");
        assertThat(again.pathNote()).contains("위험한 길");
    }

    private GameStateEntity lastGame;

    @Test
    @DisplayName("갈림길의 보상 배율이 점수·골드·경험치에 실제로 반영되고, 승리 로그에 드러난다")
    void pathRewardMultiplierIsApplied() {
        // 몬스터 점수 30 + 스테이지 1 보정 10 = 40, 골드는 그 1/3 = 13 (보통 난이도 배율 1.0)
        TurnResultDTO safe = winBattleOn("SAFE");
        assertThat(lastGame.getScore()).isEqualTo(40);
        assertThat(lastGame.getGold()).isEqualTo(13);
        assertThat(lastGame.getGameCharacter().get(0).getExp()).isEqualTo(30); // 일반 몬스터 경험치
        assertThat(safe.log()).noneMatch(line -> line.contains("길"));

        TurnResultDTO danger = winBattleOn("DANGER");
        assertThat(lastGame.getScore()).isEqualTo(60);
        assertThat(lastGame.getGold()).isEqualTo(19);
        assertThat(lastGame.getGameCharacter().get(0).getExp()).isEqualTo(45); // v0.9.0: 경험치에도 +50%
        assertThat(danger.log()).anyMatch(line -> line.contains("위험한 길") && line.contains("+50%"));

        TurnResultDTO ambush = winBattleOn("AMBUSH");
        assertThat(lastGame.getScore()).isEqualTo(32); // 은밀한 길 -20%
        assertThat(lastGame.getGameCharacter().get(0).getExp()).isEqualTo(24);
        assertThat(ambush.log()).anyMatch(line -> line.contains("전리품 일부를 두고 왔다") && line.contains("-20%"));
    }

    @Test
    @DisplayName("위험한 길로 이기면 유물 후보가 하나 더 나온다")
    void dangerPathAddsRelicOption() {
        List<RelicEntity> pool = List.of(
                RelicEntity.builder().relicId(1L).name("a").build(),
                RelicEntity.builder().relicId(2L).name("b").build(),
                RelicEntity.builder().relicId(3L).name("c").build());
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(pool);

        winBattleOn("SAFE");
        assertThat(session.getReward().getRelicIds()).hasSize(1);

        winBattleOn("DANGER");
        assertThat(session.getReward().getRelicIds()).hasSize(2);
    }

    // 단계별 가호의 보상

    @Test
    @DisplayName("마계 가호 3단계: 전투 보상의 유물 후보가 하나 늘어난다")
    void thirdTierBlessingAddsRewardOption() {
        List<RelicEntity> pool = List.of(
                RelicEntity.builder().relicId(1L).name("a").build(),
                RelicEntity.builder().relicId(2L).name("b").build(),
                RelicEntity.builder().relicId(3L).name("c").build());
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(pool);

        winBattleOn("SAFE");
        assertThat(session.getReward().getRelicIds()).hasSize(1);

        // 같은 전투를 마계 3단계로 다시 치른다
        GameCharacterEntity character = GameCharacterEntity.builder().currentHp(50).maxHp(50).attack(10).defense(3).build();
        SkillEntity skill = SkillEntity.builder().skillId(1L).name("기본 공격").target(Target.EnemySingle).build();
        GameStateEntity abyss = GameStateEntity.builder()
                .gameStateId(GAME_ID).currentStage(1).currentNodeId(3L).abyssAffinity(TIER3)
                .gameCharacter(new ArrayList<>(List.of(character)))
                .gameSkillSlot(new ArrayList<>(List.of(
                        GameSkillSlotEntity.builder().slotId(1L).slotIndex(0).skill(skill).build())))
                .build();
        when(gameStateRepository.findByMember_MemberIdAndIsActiveTrue(1L)).thenReturn(Optional.of(abyss));
        session.setPhase(GameSession.PHASE_BATTLE);

        engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(session.getReward().getRelicIds()).hasSize(2);
    }

    // 스킬 교체

    @Test
    @DisplayName("스킬 보상을 고르면 버릴 슬롯이 그대로 슬롯 규칙에 전달되고 상점 단계로 넘어간다")
    void skillRewardPassesReplaceSlot() {
        GameStateEntity gameState = activeGame(1, 3);
        session.setPhase(GameSession.PHASE_REWARD);
        RewardOptions options = new RewardOptions();
        options.setSkillIds(new ArrayList<>(List.of(42L)));
        session.setReward(options);

        engine.selectReward(member, new RewardSelectRequest("SKILL", 42L, 5L));

        verify(skillSlotService).learn(gameState, 42L, 5L);
        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_SHOP);
    }

    @Test
    @DisplayName("슬롯이 가득 차 스킬을 배우지 못하면 보상 단계에 그대로 머문다 (버릴 스킬을 고른 뒤 다시 요청할 수 있다)")
    void fullSlotsKeepRewardPhase() {
        GameStateEntity gameState = activeGame(1, 3);
        session.setPhase(GameSession.PHASE_REWARD);
        RewardOptions options = new RewardOptions();
        options.setSkillIds(new ArrayList<>(List.of(42L)));
        session.setReward(options);
        when(skillSlotService.learn(gameState, 42L, null))
                .thenThrow(new BusinessException(ErrorCode.SKILL_SLOT_FULL, SkillSlotService.MAX_SLOTS));

        assertThatThrownBy(() -> engine.selectReward(member, new RewardSelectRequest("SKILL", 42L, null)))
                .isInstanceOf(BusinessException.class);

        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_REWARD);
        assertThat(session.getReward()).isNotNull();
    }

    @Test
    @DisplayName("보상 후보에 없는 스킬은 교체 요청으로도 얻을 수 없다")
    void rewardSkillMustBeOffered() {
        activeGame(1, 3);
        session.setPhase(GameSession.PHASE_REWARD);
        session.setReward(new RewardOptions());

        assertThatThrownBy(() -> engine.selectReward(member, new RewardSelectRequest("SKILL", 42L, 5L)))
                .isInstanceOf(BusinessException.class);
        verify(skillSlotService, never()).learn(any(), any(), any());
    }

    // 숨 고르기 / 도망치기 / 스킬 버리기

    @Test
    @DisplayName("쓸 수 있는 스킬이 하나라도 있으면 숨 고르기를 할 수 없다")
    void passIsRejectedWhileASkillIsReady() {
        battleGame("BATTLE", 2, 0, 1);

        assertThatThrownBy(() -> engine.passTurn(member)).isInstanceOf(BusinessException.class);
        verify(battleService, never()).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
    }

    @Test
    @DisplayName("모든 스킬이 쿨타임이면 숨 고르기로 턴을 넘기고, 적은 방어 없이 공격한다")
    void passEndsTheTurnWhenEverySkillIsCooling() {
        GameStateEntity gameState = battleGame("BATTLE", 2, 3);
        when(battleService.monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any())).thenReturn(7);

        TurnResultDTO result = engine.passTurn(member);

        assertThat(result.result()).isEqualTo("CONTINUE");
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(43);
        // 쿨타임을 두 턴 진행시킨다 (방어 태세는 한 턴)
        verify(battleService).tickCooldowns(any(), eq(2));
        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), eq(1.0), any());
    }

    @Test
    @DisplayName("보스전에서는 달아날 수 없다")
    void cannotFleeFromBoss() {
        battleGame("BOSS", 0);

        assertThatThrownBy(() -> engine.flee(member)).isInstanceOf(BusinessException.class);
        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_BATTLE);
    }

    @Test
    @DisplayName("달아나면 적이 한 번 공격하고, 보상 없이 탐험 단계로 돌아가며, 그 사실이 대화 기록에 남는다")
    void fleeEndsBattleWithoutReward() {
        GameStateEntity gameState = battleGame("ELITE", 2, 1);
        when(battleService.monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any())).thenReturn(10);

        TurnResultDTO result = engine.flee(member);

        assertThat(result.result()).isEqualTo("FLED");
        assertThat(result.reward()).isNull();
        assertThat(result.phase()).isEqualTo(GameSession.PHASE_EXPLORE);
        assertThat(session.getMonsters()).isEmpty();
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(40);
        assertThat(gameState.getScore()).isZero();
        assertThat(gameState.getGameSkillSlot()).allSatisfy(slot -> assertThat(slot.getCoolTime()).isZero());
        verify(chatMemory).add(eq(CONVERSATION_ID), any(Message.class));
    }

    @Test
    @DisplayName("달아나다 쓰러지면 패배다")
    void fleeingCanBeFatal() {
        battleGame("BATTLE", 0);
        when(battleService.monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any())).thenReturn(999);

        TurnResultDTO result = engine.flee(member);

        assertThat(result.result()).isEqualTo("LOSE");
        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_GAMEOVER);
    }

    @Test
    @DisplayName("전투 중에는 스킬을 버릴 수 없다")
    void cannotDiscardSkillDuringBattle() {
        battleGame("BATTLE", 0, 0, 0);

        assertThatThrownBy(() -> engine.discardSkill(member, new SkillDiscardRequest(2L)))
                .isInstanceOf(BusinessException.class);
        verify(skillSlotService, never()).discard(any(), any());
    }

    @Test
    @DisplayName("탐험 중에는 스킬 버리기를 슬롯 규칙에 맡긴다")
    void discardSkillDelegatesOutsideBattle() {
        GameStateEntity gameState = activeGame(1, 3);

        engine.discardSkill(member, new SkillDiscardRequest(2L));

        verify(skillSlotService).discard(gameState, 2L);
    }

    @Test
    @DisplayName("스킬 교체: 슬롯마다 이 스킬과 바꾸면 꺼지는 조합을 알려 준다")
    void swapLossesPerSlot() {
        GameStateEntity gameState = activeGame(1, 3);
        SkillEntity cut = SkillEntity.builder().skillId(41L).name("출혈 베기").target(Target.EnemySingle).statusEffect((short) 1).build();
        SkillEntity flurry = SkillEntity.builder().skillId(42L).name("연속 베기").target(Target.EnemySingle).statusEffect((short) 1).build();
        SkillEntity stun = SkillEntity.builder().skillId(43L).name("기절 타격").target(Target.EnemySingle).statusEffect((short) 4).build();
        ReflectionTestUtils.setField(gameState, "gameSkillSlot", new ArrayList<>(List.of(
                GameSkillSlotEntity.builder().slotId(1L).skill(cut).build(), GameSkillSlotEntity.builder().slotId(2L).skill(flurry).build())));
        when(skillRepository.findById(43L)).thenReturn(Optional.of(stun));

        Map<Long, List<String>> losses = engine.skillSwapLosses(member, 43L);

        assertThat(losses.get(1L)).singleElement().asString().startsWith("피의 연계");
        assertThat(losses.get(2L)).hasSize(1);
        verify(gameSessionService, never()).save(any());
    }

    @Test
    @DisplayName("스킬 교체: 없는 스킬이면 거절한다")
    void swapLossesRejectsUnknownSkill() {
        activeGame(1, 3);
        when(skillRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> engine.skillSwapLosses(member, 99L)).isInstanceOf(BusinessException.class);
    }

    // 전생의 망령

    @Test
    @DisplayName("망령이 기다리는 자리에 오면 AI가 고른 적 대신 망령이 나타나고, 능력치는 서버의 강적 기준치를 따른다")
    void wraithReplacesTheNodeWhereYouFell() {
        activeGame(2, 4); // 다음이 5번째 노드
        when(wraithService.waitingAt(1L, GAME_ID, 2, 5)).thenReturn(Optional.of(wraith(99L, 2, 5)));
        when(wraithVoiceService.appearance(any())).thenReturn("안개 속의 당신이 말한다.");

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("WRAITH");
        assertThat(node.story()).isEqualTo("안개 속의 당신이 말한다.");
        assertThat(session.getWraithId()).isEqualTo(99L);
        SessionMonster foe = session.getMonsters().get(0);
        assertThat(foe.getName()).isEqualTo(WraithService.WRAITH_NAME);
        assertThat(foe.getMonsterType()).isEqualTo((short) 1);
        assertThat(foe.getMoves()).containsExactly("화염구", "출혈 베기");
        // 기준 능력치가 없을 때의 계산: (40 + 2 * 25) = 90, 강적 1.6배(편차 ±10%) 뒤 망령 1.25배
        assertThat(foe.getMaxHp()).isBetween((int) (90 * 1.6 * 0.9 * 1.25) - 1, (int) (90 * 1.6 * 1.1 * 1.25) + 1);
        verify(monsterRagService, never()).chat(anyInt(), anyInt(), anyString());
        verify(asyncPrefetchService).prefetchNextStage(2, 6, CONVERSATION_ID);
    }

    @Test
    @DisplayName("보스 노드에서는 망령을 찾지 않는다")
    void wraithNeverTakesTheBossNode() {
        activeGame(1, 9);
        when(monsterRagService.chat(1, 10, CONVERSATION_ID))
                .thenReturn(AsyncStageResponseDTO.battle("서사", List.of(monster("악마화된 왕", 2))));

        engine.nextNode(member, "SAFE");

        verify(wraithService, never()).waitingAt(any(), any(), anyInt(), anyInt());
        assertThat(session.getNodeType()).isEqualTo("BOSS");
    }

    @Test
    @DisplayName("망령을 쓰러뜨리면 처치로 기록되고, 그 원정의 유물이 보상 후보 맨 앞에 돌아온다")
    void slainWraithReturnsARelic() {
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(
                RelicEntity.builder().relicId(1L).name("a").build(),
                RelicEntity.builder().relicId(2L).name("b").build(),
                RelicEntity.builder().relicId(3L).name("c").build()));
        when(wraithService.slay(eq(99L), any())).thenReturn(Optional.of(77L));

        TurnResultDTO result = winBattleOnWraith(99L);

        assertThat(session.getReward().getRelicIds()).hasSize(3).first().isEqualTo(77L); // 강적 2개 + 돌아온 1개
        assertThat(session.getWraithId()).isNull();
        assertThat(result.log()).anyMatch(line -> line.contains("망령이 흩어진다"));
    }

    @Test
    @DisplayName("망령에게서 달아나면 도주 횟수가 쌓이고, 이번 전투의 망령 표시는 지워진다")
    void fleeingFromWraithCountsAnEscape() {
        battleGame("WRAITH", 1);
        session.setWraithId(99L);
        when(battleService.monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any())).thenReturn(5);
        when(wraithService.escape(99L)).thenReturn(false);

        TurnResultDTO result = engine.flee(member);

        assertThat(result.result()).isEqualTo("FLED");
        verify(wraithService).escape(99L);
        assertThat(session.getWraithId()).isNull();
        assertThat(result.log()).anyMatch(line -> line.contains("같은 자리에서 기다릴 것"));
    }

    @Test
    @DisplayName("쓰러지면 쓰러뜨린 적과 최근 선택 3줄을 담아 망령을 남긴다")
    void defeatLeavesAWraith() {
        GameStateEntity gameState = battleGame("BATTLE", 0);
        when(battleService.monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any())).thenReturn(999);
        when(chatMemory.get(CONVERSATION_ID)).thenReturn(List.of(
                new UserMessage("[플레이어의 선택] 첫째"),
                new UserMessage("서사 요청"),
                new UserMessage("[플레이어의 선택] 둘째"),
                new UserMessage("[플레이어의 선택] 셋째"),
                new UserMessage("[플레이어의 선택] 넷째")));

        engine.flee(member);

        verify(wraithService).recordDeath(gameState, "광증의 기사", List.of("둘째", "셋째", "넷째"));
    }

    @Test
    @DisplayName("망령 기록이 실패해도 원정은 정상적으로 끝난다")
    void wraithFailureDoesNotBlockGameOver() {
        battleGame("BATTLE", 0);
        when(battleService.monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any())).thenReturn(999);
        when(wraithService.recordDeath(any(), any(), any())).thenThrow(new RuntimeException("DB down"));

        TurnResultDTO result = engine.flee(member);

        assertThat(result.result()).isEqualTo("LOSE");
        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_GAMEOVER);
    }

    // 단계 되감기와 건너뛰기 막기

    @Test
    @DisplayName("진행 중인 원정의 요약은 거부하고 세션을 건드리지 않는다 (옛 세션을 다시 저장하면 받은 전리품을 또 받을 수 있다)")
    void summaryOfRunningGameIsRejected() {
        GameStateEntity gameState = activeGame(1, 3);
        when(gameStateRepository.findTopByMember_MemberIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(gameState));
        session.setPhase(GameSession.PHASE_REWARD);

        assertThatThrownBy(() -> engine.getSummary(member)).isInstanceOf(BusinessException.class);

        verify(monsterRagService, never()).genarateGameOverStory(anyString());
        verify(gameSessionService, never()).save(any());
    }

    @Test
    @DisplayName("끝난 원정의 요약은 저장된 결과로 만들고 AI를 부르거나 세션을 저장하지 않는다")
    void summaryOfFinishedGameOnlyReads() {
        GameStateEntity gameState = activeGame(5, 10);
        gameState.finish(true);
        when(gameStateRepository.findTopByMember_MemberIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(gameState));
        // 하루가 지나 세션이 사라진 상태: getOrCreate는 빈 세션을 준다

        GameSummaryDTO summary = engine.getSummary(member);

        assertThat(summary.cleared()).isTrue();
        assertThat(summary.narrative()).isNotBlank();
        verify(monsterRagService, never()).genarateGameOverStory(anyString());
        verify(gameSessionService, never()).save(any());
    }

    @Test
    @DisplayName("보스 노드에서 세션이 사라졌으면 다음 스테이지로 넘어가지 않고 보스전을 다시 연다")
    void lostSessionDoesNotSkipTheBoss() {
        GameStateEntity gameState = activeGame(5, 10);
        when(gameSessionService.get(GAME_ID)).thenReturn(null);
        when(monsterService.getRandomMonsterBoss()).thenReturn(List.of(monster("악마화된 왕", 2)));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("BOSS");
        assertThat(gameState.getCurrentStage()).isEqualTo(5);
        assertThat(gameState.getCurrentNodeId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("보스를 쓰러뜨리고 세션이 남아 있으면 다음 스테이지로 내려간다")
    void keptSessionMovesOnAfterTheBoss() {
        GameStateEntity gameState = activeGame(1, 10);
        when(monsterService.getRandomMonsterNormal()).thenReturn(List.of(monster("고블린", 0)));

        engine.nextNode(member, "SAFE");

        assertThat(gameState.getCurrentStage()).isEqualTo(2);
        assertThat(gameState.getCurrentNodeId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("상점 조회는 세션을 저장하지 않는다")
    void readingShopDoesNotWrite() {
        activeGame(1, 3);
        session.setPhase(GameSession.PHASE_SHOP);

        assertThat(engine.getShop(member)).isEmpty();

        verify(gameSessionService, never()).save(any());
    }

    // 레노바 연대기

    @Test
    @DisplayName("회고를 만들 때 앞선 장과 이번 원정의 선택을 넘기고, 받은 회고로 연대기의 장을 남긴다")
    void reviewWritesTheNextChapter() {
        GameStateEntity gameState = GameStateEntity.builder().gameStateId(GAME_ID).member(member).build();
        when(gameStateRepository.findTopByMember_MemberIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(gameState));
        session.setPhase(GameSession.PHASE_GAMEOVER);
        when(gameSessionService.get(GAME_ID)).thenReturn(session);
        when(chronicleService.previousChapters(1L)).thenReturn(List.of("제1장 「첫」 시작"));
        when(chatMemory.get(CONVERSATION_ID)).thenReturn(List.of(new UserMessage("[플레이어의 선택] 마계의 손을 잡았다")));
        RunReviewDTO review = new RunReviewDTO("칭호", "묘비", "분석", List.of(), "둘째 장", "그는 내려갔다.");
        when(runReviewService.review(gameState, session, false, List.of("제1장 「첫」 시작"), List.of("마계의 손을 잡았다")))
                .thenReturn(review);

        assertThat(engine.getRunReview(member)).isSameAs(review);
        verify(chronicleService).record(gameState, false, review);

        engine.getRunReview(member); // 두 번째 조회는 세션에 남은 회고를 돌려준다
        verify(runReviewService, times(1)).review(any(), any(), anyBoolean(), any(), any());
    }

    @Test
    @DisplayName("연대기 기록이 실패해도 회고는 그대로 돌려준다")
    void chronicleFailureDoesNotHideTheReview() {
        GameStateEntity gameState = GameStateEntity.builder().gameStateId(GAME_ID).member(member).build();
        when(gameStateRepository.findTopByMember_MemberIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(gameState));
        session.setPhase(GameSession.PHASE_CLEAR);
        when(gameSessionService.get(GAME_ID)).thenReturn(session);
        RunReviewDTO review = new RunReviewDTO("칭호", "묘비", "분석", List.of(), null, null);
        when(runReviewService.review(any(), any(), anyBoolean(), any(), any())).thenReturn(review);
        when(chronicleService.record(any(), anyBoolean(), any())).thenThrow(new RuntimeException("DB down"));

        assertThat(engine.getRunReview(member)).isSameAs(review);
    }

    // 악마의 계약서

    @Test
    @DisplayName("계약 제안: 서명(마계)과 거절(인간) 두 선택지, 문구에는 혜택과 작은 글씨만 있고 조항 이름은 없다")
    void contractOfferHidesTheClause() {
        activeGame(1, 1);
        engine.contractOfferChance = 1;
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.encounter("서사",
                new Encounter("상황", List.of("a", "b", "c"))));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("CONTRACT");
        assertThat(session.getChoices()).extracting("faction").containsExactly("ABYSS", "HUMAN");
        EncounterChoice sign = session.getChoices().get(0);
        DemonContract contract = DemonContract.parse(sign.getContract());
        assertThat(contract).isNotNull();
        assertThat(node.encounter().choices().get(0)).contains(contract.clause().getHint())
                .doesNotContain(contract.clause().name());
    }

    @Test
    @DisplayName("이미 계약이 걸려 있으면 계약을 제안하지 않는다")
    void noSecondContract() {
        withContract(1, 1, DemonContract.of(DemonContract.Boon.GOLD, DemonContract.Clause.SPOILS_CLAIM));
        engine.contractOfferChance = 1;
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.encounter("서사",
                new Encounter("상황", List.of("a", "b", "c"))));

        assertThat(engine.nextNode(member, "SAFE").nodeType()).isEqualTo("ENCOUNTER");
        assertThat(session.getChoices()).hasSize(3);
    }

    @Test
    @DisplayName("서명하면 혜택을 바로 받고 계약이 걸리며, 마계 성향이 오른다")
    void signingGivesTheBoonAndBindsTheClause() {
        GameStateEntity gameState = activeGame(2, 3);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("계약서");
        EncounterChoice sign = choice("ABYSS", "CONTRACT_SIGN");
        sign.setContract(DemonContract.of(DemonContract.Boon.GOLD, DemonContract.Clause.GOLD_DEBT).serialize());
        session.setChoices(new ArrayList<>(List.of(sign, choice("HUMAN", "CONTRACT_REFUSE"))));

        engine.chooseEncounter(member, new EncounterChoiceRequest(0));

        assertThat(gameState.getGold()).isEqualTo(DemonContract.Boon.goldAmount(2));
        assertThat(gameState.demonContract().clause()).isEqualTo(DemonContract.Clause.GOLD_DEBT);
        assertThat(gameState.getAbyssAffinity()).isEqualTo(1);
    }

    @Test
    @DisplayName("빚 조항: 세 노드를 더 나아가면 골드의 60%를 가져가고 계약이 끝난다")
    void goldDebtComesDueAfterThreeNodes() {
        GameStateEntity gameState = withContract(1, 1, DemonContract.of(DemonContract.Boon.GOLD, DemonContract.Clause.GOLD_DEBT));
        gameState.gainGold(100);
        when(monsterRagService.chat(anyInt(), anyInt(), anyString()))
                .thenReturn(AsyncStageResponseDTO.encounter("서사", new Encounter("상황", List.of("a", "b", "c"))));

        for (int i = 0; i < 2; i++) {
            NodeDTO node = engine.nextNode(member, "SAFE");
            assertThat(node.contractNote()).isNull();
            session.setPhase(GameSession.PHASE_EXPLORE);
        }
        NodeDTO third = engine.nextNode(member, "SAFE");

        assertThat(third.contractNote()).contains("빚을 받으러", "-60");
        assertThat(gameState.getGold()).isEqualTo(40);
        assertThat(gameState.demonContract()).isNull();
    }

    @Test
    @DisplayName("그림자 조항: 두 번의 전투에서 적 공격력이 25% 오른다")
    void shadowPactStrengthensTwoBattles() {
        GameStateEntity gameState = withContract(1, 1, DemonContract.of(DemonContract.Boon.POWER, DemonContract.Clause.SHADOW_PACT));
        when(monsterRagService.chat(anyInt(), anyInt(), anyString()))
                .thenReturn(AsyncStageResponseDTO.battle("서사", List.of(monster("고블린", 0))));

        NodeDTO first = engine.nextNode(member, "SAFE");
        // 기준 능력치가 없을 때 스테이지 1 일반 공격력 = 7 + 4 = 11 -> 1.25배 = 14
        assertThat(session.getMonsters().get(0).getAtk()).isEqualTo(14);
        assertThat(first.contractNote()).contains("한 번 더");
        assertThat(gameState.demonContract().remaining()).isEqualTo(1);

        session.setPhase(GameSession.PHASE_EXPLORE);
        NodeDTO second = engine.nextNode(member, "SAFE");
        assertThat(second.contractNote()).contains("계약 종료");
        assertThat(gameState.demonContract()).isNull();
    }

    @Test
    @DisplayName("피의 십일조: 보스전이 시작될 때 지금 HP의 30%를 잃는다 (일반 전투에서는 발동하지 않는다)")
    void bloodTitheWaitsForTheBoss() {
        GameStateEntity gameState = withContract(1, 9, DemonContract.of(DemonContract.Boon.VIGOR, DemonContract.Clause.BLOOD_TITHE));
        when(monsterRagService.chat(1, 10, CONVERSATION_ID))
                .thenReturn(AsyncStageResponseDTO.battle("서사", List.of(monster("뼈의 군주", 2))));

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.contractNote()).contains("피로 값을", "HP -15");
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(35);
        assertThat(gameState.demonContract()).isNull();
    }

    @Test
    @DisplayName("전리품 조항: 다음 승리에서 보상 단계를 건너뛰고 바로 상점으로 간다")
    void spoilsClaimSkipsTheReward() {
        GameStateEntity gameState = activeGame(1, 3);
        session.setPhase(GameSession.PHASE_BATTLE);
        when(shopService.generateStock(any())).thenReturn(new ArrayList<>());
        // winBattleOn이 게임을 새로 만들므로 직접 세운다
        TurnResultDTO first = winBattleOn("SAFE");
        assertThat(first.phase()).isEqualTo(GameSession.PHASE_REWARD);

        lastGame.bindContract(DemonContract.of(DemonContract.Boon.GOLD, DemonContract.Clause.SPOILS_CLAIM));
        session.setPhase(GameSession.PHASE_BATTLE);
        SessionMonster foe = new SessionMonster();
        foe.setName("고블린");
        foe.setMaxHp(10);
        foe.setCurrentHp(10);
        session.setMonsters(new ArrayList<>(List.of(foe)));

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(result.result()).isEqualTo("WIN");
        assertThat(result.reward()).isNull();
        assertThat(result.phase()).isEqualTo(GameSession.PHASE_SHOP);
        assertThat(result.log()).anyMatch(line -> line.contains("전리품은 그의 몫"));
        assertThat(lastGame.demonContract()).isNull();
        assertThat(lastGame.getGold()).isPositive(); // 골드·경험치는 그대로 받는다
    }

    @Test
    @DisplayName("파기: 천상 성향 3 이상이면 골드를 바치고 계약을 없앤다. 모자라면 거부한다")
    void breakingNeedsHeaven() {
        GameStateEntity gameState = withContract(2, 3, DemonContract.of(DemonContract.Boon.GOLD, DemonContract.Clause.GOLD_DEBT));
        gameState.gainGold(500);
        session.setPhase(GameSession.PHASE_EXPLORE);

        assertThatThrownBy(() -> engine.breakContract(member)).isInstanceOf(BusinessException.class);

        for (int i = 0; i < 3; i++) gameState.gainAffinity(Faction.HEAVEN);
        engine.breakContract(member);

        assertThat(gameState.demonContract()).isNull();
        assertThat(gameState.getGold()).isEqualTo(500 - DemonContract.breakCost(2));
    }

    @Test
    @DisplayName("저장 형식이 깨졌으면 계약이 없는 것으로 본다")
    void brokenContractValueIsIgnored() {
        assertThat(DemonContract.parse("GOLD:NOPE:1")).isNull();
        assertThat(DemonContract.parse("GOLD")).isNull();
        assertThat(DemonContract.parse(null)).isNull();
        DemonContract c = DemonContract.of(DemonContract.Boon.RELIC, DemonContract.Clause.SHADOW_PACT);
        assertThat(DemonContract.parse(c.serialize())).isEqualTo(c);
    }

    // 왕국의 저울

    @Test
    @DisplayName("정세 '넓어지는 문': 적 공격력 +10%, 첫 노드에서 정세가 대화 기록에 남는다")
    void abyssKingdomStrengthensEnemies() {
        GameStateEntity gameState = GameStateEntity.builder()
                .gameStateId(GAME_ID).currentStage(1).currentNodeId(0L).kingdom("ABYSS_WIDENING")
                .gameCharacter(new ArrayList<>(List.of(GameCharacterEntity.builder()
                        .currentHp(50).maxHp(50).attack(10).defense(3).build())))
                .build();
        when(gameStateRepository.findByMember_MemberIdAndIsActiveTrue(1L)).thenReturn(Optional.of(gameState));
        when(monsterRagService.chat(1, 1, CONVERSATION_ID))
                .thenReturn(AsyncStageResponseDTO.battle("서사", List.of(monster("고블린", 0))));

        engine.nextNode(member, "SAFE");

        // 기준 능력치가 없을 때 스테이지 1 일반 공격력 11 -> 1.1배 = 12
        assertThat(session.getMonsters().get(0).getAtk()).isEqualTo(12);
        verify(chatMemory).add(eq(CONVERSATION_ID), any(Message.class));
    }

    @Test
    @DisplayName("정세가 없는 예전 원정은 그대로다")
    void noKingdomNoEffect() {
        activeGame(1, 1);
        when(monsterRagService.chat(1, 2, CONVERSATION_ID))
                .thenReturn(AsyncStageResponseDTO.battle("서사", List.of(monster("고블린", 0))));

        engine.nextNode(member, "SAFE");

        assertThat(session.getMonsters().get(0).getAtk()).isEqualTo(11);
    }

    // 마계의 흡혈

    @Test
    @DisplayName("마계의 낙인: 준 피해의 일부를 HP로 되돌린다 (천상이면 흡혈 없음)")
    void abyssLifesteal() {
        GameCharacterEntity character = GameCharacterEntity.builder().currentHp(20).maxHp(50).attack(10).defense(3).build();
        SkillEntity skill = SkillEntity.builder().skillId(1L).name("기본 공격").target(Target.EnemySingle).build();
        GameStateEntity abyss = GameStateEntity.builder()
                .gameStateId(GAME_ID).currentStage(1).currentNodeId(3L).abyssAffinity(TIER3) // 3단계: 4%
                .gameCharacter(new ArrayList<>(List.of(character)))
                .gameSkillSlot(new ArrayList<>(List.of(GameSkillSlotEntity.builder().slotId(1L).slotIndex(0).skill(skill).build())))
                .build();
        when(gameStateRepository.findByMember_MemberIdAndIsActiveTrue(1L)).thenReturn(Optional.of(abyss));
        SessionMonster foe = new SessionMonster();
        foe.setName("고블린");
        foe.setMaxHp(200);
        foe.setCurrentHp(200);
        session.setPhase(GameSession.PHASE_BATTLE);
        session.setMonsters(new ArrayList<>(List.of(foe)));
        // 공격 대신 피해 100을 그대로 준다
        Mockito.doAnswer(inv -> { foe.damage(100); return null; })
                .when(battleService).applyPlayerAttack(any(), anyInt(), anyDouble(), anyDouble(), anyDouble(), any(), any(), any(), any(), any());

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(character.getCurrentHp()).isEqualTo(24); // 100 x 4%
        assertThat(result.log()).anyMatch(line -> line.contains("피를 들이킨다"));
    }

    // 세력 변신

    @Test
    @DisplayName("천상화: 방어 태세에서 공격해 오는 적에게 피해를 되돌린 뒤 공격을 받는다")
    void seraphGuardReflects() {
        formBattle(FORM, 0, 0, 0);

        engine.guard(member);

        verify(battleService).reflectGuardedAttacks(any(), anyInt(), anyInt(), eq(FactionForm.SERAPH_REFLECT_RATIO), any());
        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
    }

    @Test
    @DisplayName("천상화가 아니면 방어 태세는 되돌리지 않는다")
    void guardWithoutSeraphDoesNotReflect() {
        formBattle(FORM - 1, 0, 0, 0);

        engine.guard(member);

        verify(battleService, never()).reflectGuardedAttacks(any(), anyInt(), anyInt(), anyDouble(), any());
    }

    @Test
    @DisplayName("천상화 반사로 적이 모두 쓰러지면 공격을 받지 않고 승리한다")
    void seraphReflectCanWin() {
        formBattle(FORM, 0, 0, 0);
        when(battleService.isAllMonsterDead(any())).thenReturn(false, true);

        TurnResultDTO result = engine.guard(member);

        assertThat(result.result()).isEqualTo("WIN");
        verify(battleService, never()).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
    }

    @Test
    @DisplayName("마계화: 쿨타임이 남은 스킬도 최대 HP의 10%를 치르고 쓴다")
    void fiendPaysBloodPrice() {
        GameStateEntity gameState = formBattle(0, FORM, 0, 2);

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(result.result()).isEqualTo("CONTINUE");
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(47); // 50 - 3
        assertThat(result.log()).anyMatch(line -> line.contains("피의 대가"));
        verify(battleService).applyPlayerAttack(any(), anyInt(), anyDouble(), anyDouble(), anyDouble(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("마계화라도 HP가 대가보다 적거나 같으면 쿨타임 스킬을 쓸 수 없다")
    void fiendCannotPayWithLastBlood() {
        GameStateEntity gameState = formBattle(0, FORM, 0, 2);
        gameState.getGameCharacter().get(0).takeDamage(47); // HP 3 = 대가 3

        assertThatThrownBy(() -> engine.useSkill(member, new SkillUseRequest(1L, List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.BLOOD_PRICE_HP_SHORT);
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(3);
    }

    @Test
    @DisplayName("마계화가 아니면 쿨타임 스킬은 예전처럼 거부된다")
    void cooldownStillBlocksOthers() {
        formBattle(0, FORM - 1, 0, 2);

        assertThatThrownBy(() -> engine.useSkill(member, new SkillUseRequest(1L, List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SKILL_ON_COOLDOWN);
    }

    @Test
    @DisplayName("각성: HP가 절반 이하일 때 적을 쓰러뜨리면 적이 반격하기 전에 한 번 더 행동한다")
    void awakenedActsAgainAfterKill() {
        GameStateEntity gameState = formBattle(0, 0, FORM, 0);
        gameState.getGameCharacter().get(0).takeDamage(25); // HP 25/50 = 절반
        killOnHit();

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(result.result()).isEqualTo("CONTINUE");
        assertThat(result.log()).anyMatch(line -> line.contains("각성"));
        assertThat(session.isExtraActionUsed()).isTrue();
        verify(battleService, never()).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
        verify(battleService, never()).rollIntents(any());
    }

    @Test
    @DisplayName("각성이라도 HP가 절반보다 많으면 한 번 더는 없다 (2026-12-18: 어려움에서 클리어율이 16%p 올랐다)")
    void awakenedNeedsHalfHp() {
        GameStateEntity gameState = formBattle(0, 0, FORM, 0);
        gameState.getGameCharacter().get(0).takeDamage(24); // HP 26/50
        killOnHit();

        engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
        assertThat(session.isExtraActionUsed()).isFalse(); // 기회는 남는다
    }

    @Test
    @DisplayName("각성의 한 번 더는 전투마다 한 번이다 (2026-12-18: 턴마다 한 번이면 클리어율이 10%p 넘게 올랐다)")
    void awakenedOncePerBattle() {
        GameStateEntity gameState = formBattle(0, 0, FORM, 0);
        gameState.getGameCharacter().get(0).takeDamage(25);
        killOnHit();
        session.setExtraActionUsed(true);

        engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
        assertThat(session.isExtraActionUsed()).isTrue(); // 반격을 받아도 이 전투에서는 다시 열리지 않는다
    }

    @Test
    @DisplayName("새 전투에 들어가면 각성의 한 번 더가 다시 열린다")
    void newBattleReopensAwakening() {
        activeGame(1, 9);
        session.setExtraActionUsed(true);
        when(monsterRagService.chat(1, 10, CONVERSATION_ID))
                .thenReturn(AsyncStageResponseDTO.encounter("서사", new Encounter("상황", List.of("a", "b", "c"))));
        when(monsterService.getRandomMonsterBoss()).thenReturn(List.of(monster("악마화된 왕", 2)));

        engine.nextNode(member, "SAFE");

        assertThat(session.isExtraActionUsed()).isFalse();
    }

    @Test
    @DisplayName("각성이 아니면 적을 쓰러뜨려도 반격을 받는다")
    void killWithoutAwakeningIsCountered() {
        formBattle(0, 0, FORM - 1, 0);
        killOnHit();

        engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), anyDouble(), any());
    }

    // 특수 노드

    private static final String SPECIAL_STORY = "서사";

    @Test
    @DisplayName("도박장: 골드가 있고 얻을 유물이 있으면 금화 걸기, 피 걸기(마계)와 떠나기(인간)")
    void gambleOffersGoldBloodAndLeave() {
        GameStateEntity gameState = activeGame(2, 1);
        gameState.gainGold(50); // 제단 비용(60)보다 적어 도박장만 열린다
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a")));
        specialEncounterAhead();

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("GAMBLE");
        assertThat(session.getChoices()).extracting("faction").containsExactly("ABYSS", "ABYSS", "HUMAN");
        assertThat(session.getChoices()).extracting("effect").containsExactly("GAMBLE_GOLD", "GAMBLE_BLOOD", "NOTHING");
        assertThat(SpecialNode.gambleBet(2, 200)).isEqualTo(70);
        int bet = SpecialNode.gambleBet(2, 50);
        assertThat(bet).isEqualTo(50);
        assertThat(Math.abs(session.getChoices().get(0).getValue())).isEqualTo(bet);
        assertThat(node.encounter().choices().get(0)).contains(String.valueOf(bet));
        assertThat(session.getChoices().get(1).getValue()).isEqualTo(SpecialNode.bloodBet(50)); // 최대 HP 50의 15%, 올림
        assertThat(node.encounter().text()).isEqualTo(SpecialNode.GAMBLE.getScene());
    }

    @Test
    @DisplayName("도박장: 판돈은 가진 골드를 넘지 않고, 골드가 10 미만이면 금화 걸기가 빠진다")
    void gambleBetIsCappedAndNeedsGold() {
        assertThat(SpecialNode.gambleBet(2, 40)).isEqualTo(40);
        GameStateEntity gameState = activeGame(1, 1);
        gameState.gainGold(5);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a")));
        specialEncounterAhead();

        engine.nextNode(member, "SAFE");

        assertThat(session.getChoices()).extracting("effect").containsExactly("GAMBLE_BLOOD", "NOTHING");
    }

    @Test
    @DisplayName("도박장: 금화를 이기면 판돈만큼 더 받고, 지면 판돈을 잃는다")
    void gambleGoldWinsOrLoses() {
        GameStateEntity gameState = activeGame(1, 1);
        gameState.gainGold(100);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("도박장");
        EncounterChoice win = choice("ABYSS", "GAMBLE_GOLD");
        win.setValue(50);
        session.setChoices(new ArrayList<>(List.of(win)));

        String outcome = engine.chooseEncounter(member, new EncounterChoiceRequest(0)).text();

        assertThat(gameState.getGold()).isEqualTo(150);
        assertThat(outcome).contains("+50");

        session.setPhase(GameSession.PHASE_ENCOUNTER);
        EncounterChoice lose = choice("ABYSS", "GAMBLE_GOLD");
        lose.setValue(-50);
        session.setChoices(new ArrayList<>(List.of(lose)));

        engine.chooseEncounter(member, new EncounterChoiceRequest(0));

        assertThat(gameState.getGold()).isEqualTo(100);
    }

    @Test
    @DisplayName("도박장: 피를 걸면 HP는 반드시 잃고, 이기면 유물을 얻는다")
    void gambleBloodAlwaysCostsHp() {
        GameStateEntity gameState = activeGame(1, 1);
        when(relicRepository.findById(7L)).thenReturn(Optional.of(relic(7L, "피의 성배")));
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("도박장");
        EncounterChoice win = choice("ABYSS", "GAMBLE_BLOOD");
        win.setValue(8);
        win.setRefId(7L);
        session.setChoices(new ArrayList<>(List.of(win)));

        String outcome = engine.chooseEncounter(member, new EncounterChoiceRequest(0)).text();

        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(42);
        assertThat(gameState.ownsRelic(7L)).isTrue();
        assertThat(outcome).contains("피의 성배");

        session.setPhase(GameSession.PHASE_ENCOUNTER);
        EncounterChoice lose = choice("ABYSS", "GAMBLE_BLOOD");
        lose.setValue(8);
        session.setChoices(new ArrayList<>(List.of(lose)));

        engine.chooseEncounter(member, new EncounterChoiceRequest(0));

        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(34);
    }

    @Test
    @DisplayName("제단: 걸 것이 없어 도박장이 열리지 않으면 제단이 나온다. 바칠 유물의 이름을 보여 준다")
    void altarOffersGoldRelicAndLeave() {
        GameStateEntity gameState = activeGame(2, 1);
        gameState.addRelic(relic(3L, "낡은 성표"));
        gameState.gainGold(5);                                                     // 금화를 걸 수도 바칠 수도 없다
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of()); // 피를 걸어 얻을 유물도 없다
        specialEncounterAhead();

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("ALTAR");
        assertThat(session.getChoices()).extracting("effect").containsExactly("ALTAR_RELIC", "NOTHING");
        assertThat(session.getChoices()).extracting("faction").containsExactly("HEAVEN", "HUMAN");
        assertThat(node.encounter().choices().get(0)).contains("낡은 성표");
    }

    @Test
    @DisplayName("제단: 금화를 바치면 HP를 모두 회복한다")
    void altarGoldHealsFully() {
        GameStateEntity gameState = activeGame(2, 1);
        gameState.gainGold(100);
        gameState.getGameCharacter().get(0).takeDamage(30);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("제단");
        EncounterChoice offer = choice("HEAVEN", "ALTAR_GOLD");
        offer.setValue(60);
        session.setChoices(new ArrayList<>(List.of(offer)));

        engine.chooseEncounter(member, new EncounterChoiceRequest(0));

        assertThat(gameState.getGold()).isEqualTo(40);
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(50);
        assertThat(gameState.getHeavenAffinity()).isEqualTo(1);
    }

    @Test
    @DisplayName("제단: 유물을 바치면 유물을 잃고 최대 HP +15, HP 모두 회복, 천상 성향이 하나 더 오른다")
    void altarRelicTradesRelicForVitality() {
        GameStateEntity gameState = activeGame(2, 1);
        gameState.addRelic(relic(3L, "낡은 성표"));
        gameState.getGameCharacter().get(0).takeDamage(30);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("제단");
        EncounterChoice offer = choice("HEAVEN", "ALTAR_RELIC");
        offer.setRefId(3L);
        session.setChoices(new ArrayList<>(List.of(offer)));

        String outcome = engine.chooseEncounter(member, new EncounterChoiceRequest(0)).text();

        assertThat(gameState.ownsRelic(3L)).isFalse();
        assertThat(gameState.getGameCharacter().get(0).getMaxHp()).isEqualTo(50 + SpecialNode.ALTAR_MAX_HP);
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(50 + SpecialNode.ALTAR_MAX_HP);
        assertThat(gameState.getHeavenAffinity()).isEqualTo(2);
        assertThat(outcome).contains("낡은 성표");
    }

    @Test
    @DisplayName("숨겨진 방: 변신한 상태면 먼저 열리고, 안 가진 유물 두 개 중 하나를 변신한 세력으로 고른다")
    void hiddenRoomOpensForTheTransformed() {
        GameStateEntity gameState = activeGame(2, 1);
        for (int i = 0; i < FORM; i++) gameState.gainAffinity(Faction.ABYSS);
        gameState.gainGold(200);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a"), relic(2L, "b"), relic(3L, "c")));
        specialEncounterAhead();

        NodeDTO node = engine.nextNode(member, "SAFE");

        assertThat(node.nodeType()).isEqualTo("HIDDEN_ROOM");
        assertThat(session.getChoices()).extracting("effect").containsExactly("RELIC", "RELIC", "NOTHING");
        assertThat(session.getChoices()).extracting("faction").containsExactly("ABYSS", "ABYSS", null);
        assertThat(session.getChoices().get(0).getRefId()).isNotEqualTo(session.getChoices().get(1).getRefId());
        assertThat(node.encounter().choices().get(0)).contains("효과");
        assertThat(session.getHiddenRoomStage()).isEqualTo(2);
    }

    @Test
    @DisplayName("숨겨진 방에서 떠나면 어떤 세력의 성향도 오르지 않는다")
    void hiddenRoomLeaveGainsNoAffinity() {
        GameStateEntity gameState = activeGame(2, 1);
        for (int i = 0; i < FORM; i++) gameState.gainAffinity(Faction.ABYSS);
        gameState.gainGold(200);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a"), relic(2L, "b"), relic(3L, "c")));
        specialEncounterAhead();
        engine.nextNode(member, "SAFE");

        engine.chooseEncounter(member, new EncounterChoiceRequest(2));

        assertThat(gameState.getAbyssAffinity()).isEqualTo(FORM);
        assertThat(gameState.getHeavenAffinity()).isZero();
        assertThat(gameState.getHumanAffinity()).isZero();
    }

    @Test
    @DisplayName("숨겨진 방은 스테이지마다 한 번만 열린다")
    void hiddenRoomOncePerStage() {
        GameStateEntity gameState = activeGame(2, 1);
        for (int i = 0; i < FORM; i++) gameState.gainAffinity(Faction.ABYSS);
        gameState.gainGold(200);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a"), relic(2L, "b")));
        session.setHiddenRoomStage(2);
        specialEncounterAhead();

        assertThat(engine.nextNode(member, "SAFE").nodeType()).isIn("GAMBLE", "ALTAR");
    }

    @Test
    @DisplayName("변신하지 않았으면 숨겨진 방은 열리지 않는다")
    void noHiddenRoomWithoutForm() {
        GameStateEntity gameState = activeGame(2, 1);
        gameState.gainGold(200);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a"), relic(2L, "b")));
        specialEncounterAhead();

        assertThat(engine.nextNode(member, "SAFE").nodeType()).isIn("GAMBLE", "ALTAR");
    }

    @Test
    @DisplayName("계약서가 특수 노드보다 먼저다")
    void contractComesBeforeSpecialNodes() {
        GameStateEntity gameState = activeGame(1, 1);
        gameState.gainGold(200);
        engine.contractOfferChance = 1;
        specialEncounterAhead();

        assertThat(engine.nextNode(member, "SAFE").nodeType()).isEqualTo("CONTRACT");
    }

    @Test
    @DisplayName("걸 것도 바칠 것도 없으면 평범한 조우가 나온다")
    void plainEncounterWhenNothingToStake() {
        activeGame(1, 1);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of());
        specialEncounterAhead();

        assertThat(engine.nextNode(member, "SAFE").nodeType()).isEqualTo("ENCOUNTER");
    }

    @Test
    @DisplayName("특수 노드는 다시 불러와도(새로고침) 장면 문구를 그대로 보낸다")
    void specialSceneSurvivesReload() {
        activeGame(1, 1);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setNodeType("ALTAR");
        session.setStory("AI가 쓴 서사");
        session.setChoices(new ArrayList<>(List.of(choice("HUMAN", "NOTHING"))));

        assertThat(engine.getView(member).node().encounter().text()).isEqualTo(SpecialNode.ALTAR.getScene());
    }

    // 장비 특성

    @Test
    @DisplayName("정화의 대검: 적을 쓰러뜨리면 HP를 회복한다")
    void purgeHealsOnKill() {
        GameStateEntity gameState = gearBattle(WeaponEntity.builder().type(Type.SWORD)
                .specialEffect((short) EquipmentTrait.PURGE.getCode()).build(), null, null);
        gameState.getGameCharacter().get(0).takeDamage(20); // 30/50
        killOnHit();

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isGreaterThan(30);
        assertThat(result.log()).anyMatch(line -> line.contains(EquipmentTrait.PURGE.getTitle()));
    }

    @Test
    @DisplayName("심연의 철퇴: 단일 공격 피해의 일부가 다른 적에게 번진다")
    void aftershockSpreads() {
        gearBattle(WeaponEntity.builder().type(Type.BLUNT).specialEffect((short) EquipmentTrait.AFTERSHOCK.getCode()).build(), null, null);
        hitFirst(10);

        engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        verify(battleService).applyAftershock(any(), any(), eq(10), eq(EquipmentTrait.AFTERSHOCK.getValue()), any());
    }

    @Test
    @DisplayName("천옷: 방어 태세에서 쿨타임이 한 턴 더 줄어든다")
    void clothFocusTicksOnGuard() {
        gearBattle(null, ArmorEntity.builder().type(com.renovandelve.catalog.domain.armorentity.Type.CLOTH).build(), null);

        engine.guard(member);

        verify(battleService).tickCooldowns(any(), eq(1));
    }

    @Test
    @DisplayName("천상의 판금 갑옷: 방어 태세를 취하면 HP를 회복한다")
    void veilHealsOnGuard() {
        GameStateEntity gameState = gearBattle(null, ArmorEntity.builder()
                .type(com.renovandelve.catalog.domain.armorentity.Type.METAL).specialEffect((short) EquipmentTrait.VEIL.getCode()).build(), null);
        gameState.getGameCharacter().get(0).takeDamage(20);

        engine.guard(member);

        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isGreaterThan(30);
    }

    @Test
    @DisplayName("철모: 전투 첫 턴에만 받는 피해 배율이 낮고, 턴이 지나면 돌아온다")
    void braceOnlyOnFirstTurn() {
        gearBattle(null, null, HelmetEntity.builder().type(com.renovandelve.catalog.domain.helmetentity.Type.METAL).build());

        engine.useSkill(member, new SkillUseRequest(1L, List.of()));
        engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), eq(1 - EquipmentTrait.BRACE.getValue()), any());
        verify(battleService).monsterAttackDamage(any(), anyInt(), anyInt(), any(), eq(1.0), any());
    }

    @Test
    @DisplayName("두건: 전투에서 이기면 HP를 회복한다")
    void hoodHealsOnVictory() {
        GameStateEntity gameState = gearBattle(null, null,
                HelmetEntity.builder().type(com.renovandelve.catalog.domain.helmetentity.Type.CLOTH).build());
        gameState.getGameCharacter().get(0).takeDamage(20);
        when(battleService.isAllMonsterDead(any())).thenReturn(true);

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(result.result()).isEqualTo("WIN");
        assertThat(result.log()).anyMatch(line -> line.contains(EquipmentTrait.MEDITATION.getTitle()));
    }

    @Test
    @DisplayName("서약 '옅은 피'는 유물의 승리 시 회복도 절반으로 줄인다")
    void thinBloodHalvesRelicVictoryHeal() {
        GameStateEntity gameState = gearBattle(null, null, null);
        ReflectionTestUtils.setField(gameState, "pacts", Pact.THIN_BLOOD.name());
        gameState.addRelic(RelicEntity.builder().relicId(1L).name("순례자의 묵주").build()); // 승리 시 HP 6 회복
        gameState.getGameCharacter().get(0).takeDamage(20); // 30/50
        when(battleService.isAllMonsterDead(any())).thenReturn(true);

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));

        assertThat(result.log()).anyMatch(line -> line.contains("HP 3 회복"));
        assertThat(gameState.getGameCharacter().get(0).getCurrentHp()).isEqualTo(33);
    }

    // 미획득 표시

    @Test
    @DisplayName("전리품: 도감에 없는 스킬과 유물만 미획득으로 알려 준다")
    void rewardMarksUncollected() {
        activeGame(1, 3);
        session.setPhase(GameSession.PHASE_REWARD);
        RewardOptions options = new RewardOptions();
        options.setSkillIds(new ArrayList<>(List.of(41L, 42L)));
        options.setRelicIds(new ArrayList<>(List.of(7L, 8L)));
        session.setReward(options);
        when(collectionService.collectedIds(any(), eq("SKILL"))).thenReturn(Set.of(41L));
        when(collectionService.collectedIds(any(), eq("RELIC"))).thenReturn(Set.of(8L));

        RewardViewDTO reward = engine.getView(member).reward();

        assertThat(reward.uncollectedSkillIds()).containsExactly(42L);
        assertThat(reward.uncollectedRelicIds()).containsExactly(7L);
    }

    @Test
    @DisplayName("상점과 전리품: 고르면 새로 켜지는 스킬 조합과 유물 조합을 미리 알려 준다")
    void offersTellWhichSynergyTurnsOn() {
        GameStateEntity gameState = activeGame(1, 3);
        SkillEntity owned = SkillEntity.builder().skillId(41L).name("출혈 베기").target(Target.EnemySingle).statusEffect((short) 1).build();
        SkillEntity offered = SkillEntity.builder().skillId(42L).name("연속 베기").target(Target.EnemySingle).statusEffect((short) 1).build();
        gameState.learnSkill(owned);
        gameState.addRelic(relic(7L, "핏빛 반지"));
        when(skillRepository.findAllById(List.of(42L))).thenReturn(List.of(offered));
        when(relicRepository.findAllById(List.of(8L))).thenReturn(List.of(relic(8L, "사냥꾼의 눈")));
        session.setPhase(GameSession.PHASE_SHOP);
        session.setShop(new ArrayList<>(List.of(stock("SKILL", 42L), stock("RELIC", 8L), stock("CONSUMABLE", 3L))));

        List<ShopItemDTO> shop = engine.getView(member).shop();

        assertThat(shop.get(0).synergyGains()).singleElement().asString().startsWith("피의 연계");
        assertThat(shop.get(1).synergyGains()).singleElement().asString().startsWith("피의 사냥");
        assertThat(shop.get(2).synergyGains()).isEmpty();

        session.setPhase(GameSession.PHASE_REWARD);
        RewardOptions options = new RewardOptions();
        options.setSkillIds(new ArrayList<>(List.of(42L)));
        options.setRelicIds(new ArrayList<>(List.of(8L)));
        session.setReward(options);
        RewardViewDTO reward = engine.getView(member).reward();
        assertThat(reward.skillSynergyGains().get(42L)).hasSize(1);
        assertThat(reward.relicSynergyGains().get(8L)).hasSize(1);
    }

    @Test
    @DisplayName("상점: 갈아입으면 켜지는 세트 효과와 꺼지는 세트 효과를 함께 알려 준다")
    void shopTellsSetChange() {
        GameStateEntity gameState = gearBattle(WeaponEntity.builder().weaponId(1L).equipmentSet(EquipmentSet.PILGRIM).build(),
                ArmorEntity.builder().armorId(1L).equipmentSet(EquipmentSet.PILGRIM).build(),
                HelmetEntity.builder().helmetId(1L).equipmentSet(EquipmentSet.ABYSSAL).build());
        ShopStockItem sword = stock("WEAPON", 2L);
        sword.setEquipmentSet(EquipmentSet.ABYSSAL);
        session.setPhase(GameSession.PHASE_SHOP);
        session.setShop(new ArrayList<>(List.of(sword)));

        ShopItemDTO item = engine.getView(member).shop().getFirst();

        assertThat(item.setNote()).startsWith("마계 군주 세트");
        assertThat(item.synergyGains()).containsExactly("마계 군주 2세트 — 공격력 +8%");
        assertThat(item.synergyLosses()).singleElement().asString().startsWith("순례자 2세트");
        assertThat(gameState.getGameEquipment().getWeapon().getWeaponId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("상점: 도감에 없는 장비만 미획득이고, 소모품은 표시하지 않는다")
    void shopMarksUncollected() {
        activeGame(1, 3);
        session.setPhase(GameSession.PHASE_SHOP);
        session.setShop(new ArrayList<>(List.of(stock("WEAPON", 1L), stock("WEAPON", 2L), stock("CONSUMABLE", 3L))));
        when(collectionService.collectedIds(any(), eq("WEAPON"))).thenReturn(Set.of(1L));

        List<ShopItemDTO> shop = engine.getView(member).shop();

        assertThat(shop).extracting(ShopItemDTO::uncollected).containsExactly(false, true, false);
    }

    @Test
    @DisplayName("숨겨진 방: 이름을 보고 고르는 유물에만 미획득을 붙이고, 새로고침해도 남는다")
    void hiddenRoomMarksUncollected() {
        GameStateEntity gameState = activeGame(2, 1);
        for (int i = 0; i < FORM; i++) gameState.gainAffinity(Faction.ABYSS);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a"), relic(2L, "b")));
        when(collectionService.collectedIds(any(), eq("RELIC"))).thenReturn(Set.of(1L));
        specialEncounterAhead();

        NodeDTO node = engine.nextNode(member, "SAFE");

        List<Boolean> expected = session.getChoices().stream()
                .map(choice -> Long.valueOf(2L).equals(choice.getRefId())).toList();
        assertThat(node.encounter().uncollected()).isEqualTo(expected).contains(true);
        assertThat(engine.getView(member).node().encounter().uncollected()).isEqualTo(expected);
    }

    @Test
    @DisplayName("평범한 조우는 숨은 결과가 도감에 없는 유물이어도 미획득으로 드러내지 않는다")
    void plainEncounterDoesNotLeakRelic() {
        activeGame(1, 1);
        when(relicRepository.findByRelicNotOwner(GAME_ID)).thenReturn(List.of(relic(1L, "a")));
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.encounter("서사",
                new Encounter("상황", List.of("a", "b", "c"))));

        for (int i = 0; i < 30; i++) {
            session.setPhase(GameSession.PHASE_EXPLORE);
            ReflectionTestUtils.setField(engine, "random", new Random(i));
            activeGame(1, 1);
            assertThat(engine.nextNode(member, "SAFE").encounter().uncollected()).containsOnly(false);
        }
    }

    @Test
    @DisplayName("전리품 유물은 얻는 순간 도감에 등록한다 (원정이 끝날 때까지 기다리지 않는다)")
    void rewardRelicIsRegisteredAtOnce() {
        activeGame(1, 3);
        RelicEntity relic = relic(7L, "피의 성배");
        when(relicRepository.findById(7L)).thenReturn(Optional.of(relic));
        session.setPhase(GameSession.PHASE_REWARD);
        RewardOptions options = new RewardOptions();
        options.setRelicIds(new ArrayList<>(List.of(7L)));
        session.setReward(options);

        engine.selectReward(member, new RewardSelectRequest("RELIC", 7L, null));

        verify(collectionService).registerRelic(any(), eq(relic));
    }

    @Test
    @DisplayName("조우에서 도감에 없던 유물을 얻으면 그 이름을 최초 획득으로 알리고, 이미 있던 유물이면 알리지 않는다")
    void encounterTellsFirstRelic() {
        assertThat(takeEncounterRelic(Set.of())).isEqualTo("피의 성배");
        assertThat(takeEncounterRelic(Set.of(7L))).isNull();
    }

    // 헬퍼 메서드

    /** 조우에서 유물(7번)을 얻고, 최초 획득으로 알린 이름을 돌려준다 */
    private String takeEncounterRelic(Set<Long> collected) {
        activeGame(1, 1);
        when(relicRepository.findById(7L)).thenReturn(Optional.of(relic(7L, "피의 성배")));
        when(collectionService.collectedIds(any(), eq("RELIC"))).thenReturn(collected);
        session.setPhase(GameSession.PHASE_ENCOUNTER);
        session.setStory("조우");
        EncounterChoice take = choice("ABYSS", "RELIC");
        take.setRefId(7L);
        session.setChoices(new ArrayList<>(List.of(take)));
        return engine.chooseEncounter(member, new EncounterChoiceRequest(0)).firstRelic();
    }

    private ShopStockItem stock(String type, long id) {
        ShopStockItem item = new ShopStockItem();
        item.setItemType(type);
        item.setItemId(id);
        return item;
    }

    /** 진행 중인 게임을 하나 만들어 저장소가 돌려주게 한다 */
    private GameStateEntity activeGame(int stage, long node) {
        GameCharacterEntity character = GameCharacterEntity.builder()
                .currentHp(50).maxHp(50).attack(10).defense(3).build();
        GameStateEntity gameState = GameStateEntity.builder()
                .gameStateId(GAME_ID).currentStage(stage).currentNodeId(node).member(member)
                .gameCharacter(new ArrayList<>(List.of(character)))
                .build();
        when(gameStateRepository.findByMember_MemberIdAndIsActiveTrue(1L)).thenReturn(Optional.of(gameState));
        return gameState;
    }

    private MonsterDTO monster(String name, int type) {
        return new MonsterDTO((long) name.hashCode(), name, (short) type, 30, "설명");
    }

    private EncounterChoice choice(String faction, String effect) {
        EncounterChoice choice = new EncounterChoice();
        choice.setFaction(faction);
        choice.setLabel("선택지");
        choice.setEffect(effect);
        return choice;
    }

    private NodeDTO enterBattle(String path) {
        activeGame(1, 1);
        session.setPhase(GameSession.PHASE_EXPLORE);
        when(monsterRagService.chat(1, 2, CONVERSATION_ID)).thenReturn(AsyncStageResponseDTO.battle("서사",
                List.of(monster("고블린", 0), monster("해골 병사", 0))));
        return engine.nextNode(member, path);
    }

    /** 스킬 한 번으로 전투가 끝나게 해 놓고 승리 처리를 돌린다 */
    private TurnResultDTO winBattleOn(String path) {
        GameCharacterEntity character = GameCharacterEntity.builder()
                .currentHp(50).maxHp(50).attack(10).defense(3).build();
        SkillEntity skill = SkillEntity.builder().skillId(1L).name("기본 공격").target(Target.EnemySingle).build();
        GameSkillSlotEntity slot = GameSkillSlotEntity.builder().slotId(1L).slotIndex(0).skill(skill).build();
        GameStateEntity gameState = GameStateEntity.builder()
                .gameStateId(GAME_ID).currentStage(1).currentNodeId(3L)
                .gameCharacter(new ArrayList<>(List.of(character)))
                .gameSkillSlot(new ArrayList<>(List.of(slot)))
                .build();
        when(gameStateRepository.findByMember_MemberIdAndIsActiveTrue(1L)).thenReturn(Optional.of(gameState));

        SessionMonster monster = new SessionMonster();
        monster.setName("고블린");
        monster.setMaxHp(10);
        monster.setCurrentHp(10);
        monster.setScoreReward(30);
        session.setPhase(GameSession.PHASE_BATTLE);
        session.setNodeType("BATTLE");
        session.setPath(path);
        session.setMonsters(new ArrayList<>(List.of(monster)));
        when(battleService.isAllMonsterDead(any())).thenReturn(true);

        TurnResultDTO result = engine.useSkill(member, new SkillUseRequest(1L, List.of()));
        lastGame = gameState;
        return result;
    }

    private GameSkillSlotEntity slot(long slotId, int coolTime) {
        return GameSkillSlotEntity.builder().slotId(slotId).slotIndex((int) slotId).coolTime(coolTime)
                .skill(SkillEntity.builder().skillId(slotId).name("스킬" + slotId).cooldown(3).build()).build();
    }

    /** 전투 중인 게임. 슬롯별 남은 쿨타임을 받는다 */
    private GameStateEntity battleGame(String nodeType, int... coolTimes) {
        List<GameSkillSlotEntity> slots = new ArrayList<>();
        for (int i = 0; i < coolTimes.length; i++) slots.add(slot(i + 1, coolTimes[i]));
        GameCharacterEntity character = GameCharacterEntity.builder()
                .currentHp(50).maxHp(50).attack(10).defense(3).build();
        GameStateEntity gameState = GameStateEntity.builder()
                .gameStateId(GAME_ID).currentStage(1).currentNodeId(3L)
                .gameCharacter(new ArrayList<>(List.of(character)))
                .gameSkillSlot(slots)
                .gameConsumableInventory(new ArrayList<>())
                .build();
        when(gameStateRepository.findByMember_MemberIdAndIsActiveTrue(1L)).thenReturn(Optional.of(gameState));

        SessionMonster foe = new SessionMonster();
        foe.setName("광증의 기사");
        foe.setMaxHp(40);
        foe.setCurrentHp(40);
        session.setPhase(GameSession.PHASE_BATTLE);
        session.setNodeType(nodeType);
        session.setMonsters(new ArrayList<>(List.of(foe)));
        return gameState;
    }

    private WraithEntity wraith(long id, int stage, int node) {
        WraithEntity wraith = WraithEntity.builder()
                .memberId(1L).sourceGameStateId(3L).stage((short) stage).node((short) node).level(4)
                .killerName("광증의 기사").skills("화염구,출혈 베기").relicIds("77").status(WraithEntity.Status.ACTIVE)
                .memories("마계의 손을 잡았다").build();
        ReflectionTestUtils.setField(wraith, "wraithId", id);
        return wraith;
    }

    /** 일반 전투로 게임을 세운 뒤, 같은 게임에서 망령전을 이긴다 */
    private TurnResultDTO winBattleOnWraith(Long wraithId) {
        winBattleOn("SAFE");
        session.setWraithId(wraithId);
        session.setNodeType("WRAITH");
        session.setPhase(GameSession.PHASE_BATTLE);
        SessionMonster monster = new SessionMonster();
        monster.setName(WraithService.WRAITH_NAME);
        monster.setMaxHp(10);
        monster.setCurrentHp(10);
        monster.setMonsterType((short) 1);
        session.setMonsters(new ArrayList<>(List.of(monster)));
        return engine.useSkill(member, new SkillUseRequest(1L, List.of()));
    }

    private GameStateEntity withContract(int stage, long node, DemonContract contract) {
        GameStateEntity gameState = activeGame(stage, node);
        gameState.bindContract(contract);
        return gameState;
    }

    /** 전투 중인 게임에 성향을 넣는다 (천상, 마계, 인간) */
    private GameStateEntity formBattle(int heaven, int abyss, int human, int... coolTimes) {
        GameStateEntity gameState = battleGame("BATTLE", coolTimes);
        ReflectionTestUtils.setField(gameState, "heavenAffinity", heaven);
        ReflectionTestUtils.setField(gameState, "abyssAffinity", abyss);
        ReflectionTestUtils.setField(gameState, "humanAffinity", human);
        return gameState;
    }

    /** 스킬이 맞히면 첫 번째 적이 쓰러지게 한다 */
    private SessionMonster killOnHit() {
        SessionMonster second = new SessionMonster();
        second.setName("두 번째 적");
        second.setMaxHp(40);
        second.setCurrentHp(40);
        session.getMonsters().add(second);
        SessionMonster first = session.getMonsters().get(0);
        Mockito.doAnswer(inv -> { first.setCurrentHp(0); return null; })
                .when(battleService).applyPlayerAttack(any(), anyInt(), anyDouble(), anyDouble(), anyDouble(), any(), any(), any(), any(), any());
        return first;
    }

    /** 다음 노드가 조우로 오고 특수 노드가 반드시 나오게 한다 */
    private void specialEncounterAhead() {
        engine.specialNodeChance = 1;
        when(monsterRagService.chat(anyInt(), anyInt(), anyString())).thenReturn(AsyncStageResponseDTO.encounter(SPECIAL_STORY,
                new Encounter("상황", List.of("a", "b", "c"))));
    }

    private static RelicEntity relic(long id, String name) {
        return RelicEntity.builder().relicId(id).name(name).effectDesc(name + " 효과").build();
    }

    /** 전투 중인 게임에 장비를 입힌다 */
    private GameStateEntity gearBattle(WeaponEntity weapon, ArmorEntity armor, HelmetEntity helmet) {
        GameStateEntity gameState = battleGame("BATTLE", 0);
        ReflectionTestUtils.setField(gameState, "gameEquipment",
                GameEquipmentEntity.builder().weapon(weapon).armor(armor).helmet(helmet).build());
        return gameState;
    }

    /** 스킬이 첫 번째 적에게 피해를 주게 한다 */
    private void hitFirst(int damage) {
        SessionMonster first = session.getMonsters().get(0);
        Mockito.doAnswer(inv -> { first.damage(damage); return null; })
                .when(battleService).applyPlayerAttack(any(), anyInt(), anyDouble(), anyDouble(), anyDouble(), any(), any(), any(), any(), any());
    }
}
