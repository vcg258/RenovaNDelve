package com.renovandelve.game.service;

import static org.mockito.ArgumentMatchers.eq;
import com.renovandelve.catalog.domain.Rarity;
import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.relicentity.RelicEntity;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.weaponentity.Type;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.catalog.dto.WeaponDTO;
import com.renovandelve.catalog.mapper.CatalogMapper;
import com.renovandelve.catalog.mapper.CatalogMapperImpl;
import com.renovandelve.catalog.repository.ArmorRepository;
import com.renovandelve.catalog.repository.HelmetRepository;
import com.renovandelve.catalog.repository.RelicRepository;
import com.renovandelve.catalog.repository.SkillRepository;
import com.renovandelve.catalog.repository.WeaponRepository;
import com.renovandelve.collection.repository.CollectionArmorRepository;
import com.renovandelve.collection.repository.CollectionConsumableRepository;
import com.renovandelve.collection.repository.CollectionHelmetRepository;
import com.renovandelve.collection.repository.CollectionRelicRepository;
import com.renovandelve.collection.repository.CollectionSkillRepository;
import com.renovandelve.collection.repository.CollectionWeaponRepository;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import com.renovandelve.game.domain.gamestateentity.GameStateEntity;
import com.renovandelve.game.dto.SkillInfoDTO;
import com.renovandelve.game.dto.request.NewGameRequest;
import com.renovandelve.game.dto.response.SetupOptionsDTO;
import com.renovandelve.game.engine.KingdomState;
import com.renovandelve.game.mapper.GameMapper;
import com.renovandelve.game.mapper.GameMapperImpl;
import com.renovandelve.game.dto.response.LastRunDTO;
import com.renovandelve.game.dto.response.OriginDTO;
import com.renovandelve.game.engine.Origin;
import com.renovandelve.game.repository.ClearedAffinityRow;
import com.renovandelve.game.repository.GameStateRepository;
import com.renovandelve.game.service.redis.GameSessionService;
import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.global.exception.ErrorCode;
import com.renovandelve.member.domain.MemberEntity;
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

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 원정 준비의 메타 성장: 희귀·영웅은 도감에 등록한 것만 고를 수 있고, 클리어한 최고 난이도를 목표로 알려 준다.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GameStateServiceImplTest {

    @Mock private GameStateRepository gameStateRepository;
    @Mock private KingdomService kingdomService;
    @Mock private ChronicleService chronicleService;
    @Mock private WeaponRepository weaponRepository;
    @Mock private ArmorRepository armorRepository;
    @Mock private HelmetRepository helmetRepository;
    @Mock private SkillRepository skillRepository;
    @Mock private RelicRepository relicRepository;
    @Mock private GameSessionService gameSessionService;
    @Mock private CollectionWeaponRepository collectionWeaponRepository;
    @Mock private CollectionArmorRepository collectionArmorRepository;
    @Mock private CollectionHelmetRepository collectionHelmetRepository;
    @Mock private CollectionSkillRepository collectionSkillRepository;
    @Mock private CollectionRelicRepository collectionRelicRepository;
    @Mock private CollectionConsumableRepository collectionConsumableRepository;
    @Spy private CatalogMapper catalogMapper = new CatalogMapperImpl();
    @Spy private GameMapper gameMapper = new GameMapperImpl(new CatalogMapperImpl());

    @InjectMocks private GameStateServiceImpl service;

    private final MemberEntity member = MemberEntity.builder().memberId(1L).loginId("tester").build();

    private final WeaponEntity oldSword = WeaponEntity.builder().weaponId(1L).name("낡은 검").scoreCost(0).rarity(Rarity.COMMON).build();
    private final WeaponEntity rareSword = WeaponEntity.builder().weaponId(2L).name("천상 기사의 검").scoreCost(250).rarity(Rarity.RARE).build();
    private final WeaponEntity epicMace = WeaponEntity.builder().weaponId(3L).name("심연의 철퇴").type(Type.BLUNT).scoreCost(420).rarity(Rarity.EPIC).build();
    private final ArmorEntity cloth = ArmorEntity.builder().armorId(1L).name("천 옷").scoreCost(0).rarity(Rarity.COMMON).build();
    private final HelmetEntity cap = HelmetEntity.builder().helmetId(1L).name("가죽 모자").scoreCost(0).rarity(Rarity.COMMON).build();
    private final SkillEntity basic = SkillEntity.builder().skillId(1L).name("기본 공격").cost(0).rarity(Rarity.COMMON).build();
    private final SkillEntity execute = SkillEntity.builder().skillId(2L).name("처형").cost(300).rarity(Rarity.EPIC).build();
    private final RelicEntity core = RelicEntity.builder().relicId(1L).name("심연의 핵").scoreCost(500).rarity(Rarity.EPIC).build();

    @BeforeEach
    void setUp() {
        when(weaponRepository.findAll()).thenReturn(List.of(oldSword, rareSword, epicMace));
        when(armorRepository.findAll()).thenReturn(List.of(cloth));
        when(helmetRepository.findAll()).thenReturn(List.of(cap));
        when(skillRepository.findAll()).thenReturn(List.of(basic, execute));
        when(relicRepository.findAll()).thenReturn(List.of(core));
        when(weaponRepository.findById(2L)).thenReturn(Optional.of(rareSword));
        when(weaponRepository.findById(3L)).thenReturn(Optional.of(epicMace));
        when(skillRepository.findFirstByBasicTrueOrderBySkillIdAsc()).thenReturn(Optional.of(basic));
        when(skillRepository.findById(2L)).thenReturn(Optional.of(execute));
        when(relicRepository.findById(1L)).thenReturn(Optional.of(core));
        when(kingdomService.currentState()).thenReturn(KingdomState.BALANCE);
        when(gameStateRepository.save(any(GameStateEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        // 이 회원은 희귀 무기 하나만 도감에 올렸다
        when(collectionWeaponRepository.findWeaponIdsByMember(member)).thenReturn(Set.of(2L));
        when(collectionWeaponRepository.countByMember(member)).thenReturn(1L);
    }

    @Test
    @DisplayName("흔함은 처음부터, 희귀·영웅은 도감에 있는 것만 고를 수 있다")
    void lockedItemsAreThoseNotInCollection() {
        SetupOptionsDTO options = service.getSetupOptions(member);

        assertThat(options.locked().weapons()).containsExactly(3L);   // 도감에 없는 영웅 무기만 잠김
        assertThat(options.locked().skills()).containsExactly(2L);
        assertThat(options.locked().relics()).containsExactly(1L);
        assertThat(options.locked().armors()).isEmpty();
        assertThat(options.budget()).isEqualTo(GameStateServiceImpl.STARTING_BUDGET + GameStateServiceImpl.BUDGET_PER_COLLECTION);
    }

    @Test
    @DisplayName("잠긴 항목은 도감처럼 이름을 ???로 가리고 능력치·비용·설명을 보내지 않는다")
    void lockedItemsAreMasked() {
        SetupOptionsDTO options = service.getSetupOptions(member);

        WeaponDTO locked = options.weapons().stream().filter(w -> w.weaponId() == 3L).findFirst().orElseThrow();
        assertThat(locked.name()).isEqualTo(CatalogMapper.LOCKED_NAME);
        assertThat(locked.atkBonus()).isZero();
        assertThat(locked.scoreCost()).isZero();
        assertThat(locked.description()).isNull();
        assertThat(locked.rarity()).isEqualTo(Rarity.EPIC);   // 등급과 종류는 남는다 (다음 목표)
        assertThat(locked.type()).isEqualTo(Type.BLUNT);

        SkillInfoDTO skill = options.skills().stream().filter(s -> s.skillId() == 2L).findFirst().orElseThrow();
        assertThat(skill.name()).isEqualTo(CatalogMapper.LOCKED_NAME);
        assertThat(skill.coefficient()).isNull();
        assertThat(options.relics()).singleElement().satisfies(r -> {
            assertThat(r.name()).isEqualTo(CatalogMapper.LOCKED_NAME);
            assertThat(r.effectDesc()).isNull();
        });
        // 도감에 올린 희귀 무기는 그대로 보인다
        assertThat(options.weapons()).anySatisfy(w -> assertThat(w.name()).isEqualTo("천상 기사의 검"));
    }

    @Test
    @DisplayName("잠긴 항목으로 원정을 시작하려 하면 서버가 거부한다 (화면을 거치지 않은 요청)")
    void rejectsLockedItems() {
        assertThatThrownBy(() -> service.createNewGame(request(3L, List.of(), List.of()), member))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.SETUP_ITEM_LOCKED))
                .hasMessageContaining("심연의 철퇴");
        assertThatThrownBy(() -> service.createNewGame(request(null, List.of(2L), List.of()), member))
                .hasMessageContaining("처형");
        assertThatThrownBy(() -> service.createNewGame(request(null, List.of(), List.of(1L)), member))
                .hasMessageContaining("심연의 핵");
    }

    @Test
    @DisplayName("도감에 올린 희귀 무기로는 원정을 시작할 수 있다")
    void collectedRareItemIsAllowed() {
        GameStateEntity game = service.createNewGame(request(2L, List.of(), List.of()), member);

        assertThat(game.getGameEquipment().getWeapon().getName()).isEqualTo("천상 기사의 검");
    }

    @Test
    @DisplayName("다음 목표용으로 클리어한 가장 높은 난이도를 알려 준다")
    void bestClearedDifficulty() {
        when(gameStateRepository.findClearedDifficulties(1L)).thenReturn(Set.of(Difficulty.EASY, Difficulty.NORMAL));

        assertThat(service.getSetupOptions(member).bestCleared()).isEqualTo(Difficulty.NORMAL);
    }

    @Test
    @DisplayName("출신: 방랑자만 열려 있다가, 클리어한 원정의 세력에 따라 열린다")
    void originsUnlockByEnding() {
        assertThat(service.getSetupOptions(member).origins())
                .filteredOn(OriginDTO::unlocked).extracting(OriginDTO::code).containsExactly("WANDERER");

        when(gameStateRepository.findClearedAffinities(1L)).thenReturn(List.of(cleared(7, 1, 0), cleared(1, 1, 1)));

        List<OriginDTO> origins = service.getSetupOptions(member).origins();
        assertThat(origins).filteredOn(OriginDTO::unlocked).extracting(OriginDTO::code)
                .containsExactly("WANDERER", "PALADIN", "PILGRIM");
        assertThat(origins).filteredOn(o -> o.code().equals("WARLOCK")).singleElement().satisfies(o -> {
            assertThat(o.unlocked()).isFalse();
            assertThat(o.condition()).contains("마계");
            assertThat(o.effect()).isNotBlank();
            assertThat(o.faction()).isEqualTo("ABYSS");
        });
        assertThat(origins).filteredOn(o -> o.code().equals("PILGRIM")).singleElement()
                .satisfies(o -> assertThat(o.budgetBonus()).isEqualTo(Origin.PILGRIM.getBudgetBonus()));
    }

    @Test
    @DisplayName("잠긴 출신으로 시작하려 하면 거부하고, 열린 출신은 효과와 함께 시작한다")
    void startWithOrigin() {
        assertThatThrownBy(() -> service.createNewGame(request("WARLOCK"), member))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.ORIGIN_LOCKED));

        when(gameStateRepository.findClearedAffinities(1L)).thenReturn(List.of(cleared(0, 0, 0)));
        GameStateEntity game = service.createNewGame(request("PILGRIM"), member);
        assertThat(game.getOrigin()).isEqualTo("PILGRIM");
    }

    @Test
    @DisplayName("새벽의 순례자는 원정 준비 예산이 늘어난다 (서버가 검증)")
    void pilgrimRaisesBudget() {
        when(gameStateRepository.findClearedAffinities(1L)).thenReturn(List.of(cleared(0, 0, 0)));
        when(collectionWeaponRepository.findWeaponIdsByMember(member)).thenReturn(Set.of(2L, 3L));
        when(collectionSkillRepository.findSkillIdsByMember(member)).thenReturn(Set.of(2L));
        // 희귀 검 250 + 처형 300 = 550: 기본 예산 500 + 도감 10 으로는 모자라고, 순례자 +150이면 된다
        assertThatThrownBy(() -> service.createNewGame(new NewGameRequest("EASY", 2L, null, null, List.of(2L), List.of(), List.of(), null), member))
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.BUDGET_EXCEEDED));
        GameStateEntity game = service.createNewGame(new NewGameRequest("EASY", 2L, null, null, List.of(2L), List.of(), List.of(), "PILGRIM"), member);
        assertThat(game.getStartingPoints()).isEqualTo(550);
    }

    @Test
    @DisplayName("메인 화면 배경: 마지막으로 끝난 원정에서 단독 1위였던 세력, 없거나 기울지 않았으면 null")
    void lastRun() {
        assertThat(service.lastRun(member)).isEqualTo(new LastRunDTO(null));

        when(gameStateRepository.findLastFinishedAffinity(eq(1L), any())).thenReturn(List.of(cleared(1, 6, 2)));
        assertThat(service.lastRun(member)).isEqualTo(new LastRunDTO("ABYSS"));

        when(gameStateRepository.findLastFinishedAffinity(eq(1L), any())).thenReturn(List.of(cleared(3, 3, 0)));
        assertThat(service.lastRun(member)).isEqualTo(new LastRunDTO(null));
    }

    // 헬퍼 메서드

    private static ClearedAffinityRow cleared(int heaven, int abyss, int human) {
        return new ClearedAffinityRow() {
            @Override public int getHeaven() { return heaven; }
            @Override public int getAbyss() { return abyss; }
            @Override public int getHuman() { return human; }
        };
    }

    private static NewGameRequest request(String origin) {
        return new NewGameRequest("EASY", null, null, null, List.of(), List.of(), List.of(), origin);
    }

    private static NewGameRequest request(Long weaponId, List<Long> skillIds, List<Long> relicIds) {
        return new NewGameRequest("EASY", weaponId, null, null, skillIds, List.of(), relicIds, null);
    }
}
