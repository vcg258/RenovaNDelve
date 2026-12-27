package com.renovandelve.game.engine;

import com.renovandelve.ai.dto.response.RunReviewDTO;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 진행 중인 노드의 휘발성 상태 (Redis 저장).
 * 몬스터 HP, 인카운터 선택지 결과, 보상 후보, 상점 재고 등
 * "클라이언트가 조작하면 안 되는" 전투/노드 상태를 서버가 단일 소유한다.
 *
 * 구성 요소는 각각 별도 클래스로 분리되어 있다:
 * {@link SessionMonster}, {@link EncounterChoice}, {@link RewardOptions}, {@link ShopStockItem}
 */
@Data
@NoArgsConstructor
public class GameSession {
    public static final String PHASE_EXPLORE = "EXPLORE";
    public static final String PHASE_BATTLE = "BATTLE";
    public static final String PHASE_ENCOUNTER = "ENCOUNTER";
    public static final String PHASE_REWARD = "REWARD";
    public static final String PHASE_SHOP = "SHOP";
    public static final String PHASE_REST = "REST"; // 보스 처치 후 모닥불: 휴식 / 단련 / 서원 중 하나를 고른다
    public static final String PHASE_GAMEOVER = "GAMEOVER";
    public static final String PHASE_CLEAR = "CLEAR";

    private Long gameStateId;
    private String phase = PHASE_EXPLORE;
    private String nodeType;   // BATTLE / ELITE / BOSS / ENCOUNTER
    private String story;      // 현재 노드 서사
    private List<SessionMonster> monsters = new ArrayList<>();
    private List<EncounterChoice> choices = new ArrayList<>();
    private int tempAtkBonus;  // 소모품으로 얻은 일시적 공격력 (전투 종료 시 초기화)
    private int tempDefBonus;  // 소모품으로 얻은 일시적 방어력
    private RewardOptions reward;
    private List<ShopStockItem> shop = new ArrayList<>();
    private String summaryNarrative; // 종료 후 AI 요약 캐시
    private String path = "SAFE";    // 이번 노드에 고른 갈림길 (PathChoice 이름)
    private String pathNote;         // 갈림길이 이번 노드에서 무엇을 바꿨는지 알려주는 한 줄 (화면 표시용)
    private int shopRerolls;         // 이번 상점에서 재입고한 횟수 (재입고 비용 상승)
    private RunReviewDTO review;     // 종료 후 AI 런 회고 캐시
    private boolean reviewAttempted; // 회고 생성을 이미 시도했는지 (실패 시 매 조회마다 LLM을 다시 부르지 않기 위함)
    private String contractNote;     // 이번 노드에서 계약 조항이 발동했다면 그 안내 (화면 표시용)
    private Long wraithId;           // 이번 전투의 상대가 전생의 망령이면 그 ID (처치·도주 처리용)
    private boolean extraActionUsed; // 각성: 이번 전투에서 "한 번 더"를 이미 썼는지 (새 전투에 들어가면 꺼진다)
    private Long lastSkillId;        // 이번 전투에서 직전에 쓴 스킬 (검의 연계). 새 전투에 들어가면 비운다
    private int battleTurns;         // 이번 전투에서 지나간 턴 수 (철모의 대비). 새 전투에 들어가면 0
    private Integer hiddenRoomStage; // 숨겨진 방을 마지막으로 본 스테이지 (스테이지마다 한 번). 없으면 null
    private RunStats stats = new RunStats(); // 원정 통계 (결과 화면용). 예전 세션에는 없어 빈 값으로 시작한다

    /** @return 원정이 끝난 세션이면 true (결과 화면과 회고에만 쓴다) */
    @JsonIgnore
    public boolean isFinished() {
        return PHASE_GAMEOVER.equals(phase) || PHASE_CLEAR.equals(phase);
    }

    // 단계 전환 (함께 바꾸고 비워야 하는 값을 한곳에 둔다)

    /**
     * 전투에 들어간다. 각성·연계·첫 턴 판정처럼 전투 하나 동안만 유효한 값도 처음으로 되돌린다.
     * 일시 강화는 비우지 않는다. 탐험 중에 쓴 소모품이 다음 전투에 걸리기 때문이다.
     *
     * @param nodeType 노드 종류 (BATTLE / ELITE / BOSS / WRAITH)
     * @param story    서사
     * @param monsters 적
     * @param wraithId 상대가 망령이면 그 ID, 아니면 null
     * @param path     고른 갈림길
     */
    public void enterBattle(String nodeType, String story, List<SessionMonster> monsters, Long wraithId,
                            PathChoice path) {
        this.phase = PHASE_BATTLE;
        this.nodeType = nodeType;
        this.story = story;
        this.monsters = monsters;
        this.wraithId = wraithId;
        this.path = path.name();
        this.pathNote = path.battleNote();
        this.choices = new ArrayList<>();
        this.extraActionUsed = false;
        this.lastSkillId = null;
        this.battleTurns = 0;
    }

    /**
     * 조우에 들어간다. 조우에는 갈림길의 효과가 걸리지 않는다.
     *
     * @param nodeType 노드 종류 (ENCOUNTER / CONTRACT / 특수 노드)
     * @param story    서사
     * @param choices  선택지
     * @param pathNote 고른 길이 적용되지 않았다는 안내 (없으면 null)
     */
    public void enterEncounter(String nodeType, String story, List<EncounterChoice> choices, String pathNote) {
        this.phase = PHASE_ENCOUNTER;
        this.nodeType = nodeType;
        this.story = story;
        this.choices = choices;
        this.monsters = new ArrayList<>();
        this.path = PathChoice.SAFE.name();
        this.pathNote = pathNote;
    }

    /** 조우를 끝내고 탐험으로 돌아간다. 탐험 중에 쓴 일시 강화는 다음 전투까지 남는다 */
    public void finishEncounter() {
        this.phase = PHASE_EXPLORE;
        this.choices = new ArrayList<>();
    }

    /** 전투가 끝나 일시 강화를 거둔다 */
    public void clearBattleBonus() {
        this.tempAtkBonus = 0;
        this.tempDefBonus = 0;
    }

    /** @param reward 고를 수 있는 전리품 */
    public void offerReward(RewardOptions reward) {
        this.phase = PHASE_REWARD;
        this.reward = reward;
        this.pathNote = null;
    }

    /** @param stock 처음 진열할 상품 */
    public void openShop(List<ShopStockItem> stock) {
        this.phase = PHASE_SHOP;
        this.reward = null;
        this.pathNote = null;
        this.shop = stock;
        this.shopRerolls = 0;
    }

    /** @param stock 새로 진열할 상품. 재입고 횟수가 하나 늘어 다음 비용이 오른다 */
    public void restockShop(List<ShopStockItem> stock) {
        this.shop = stock;
        this.shopRerolls++;
    }

    /**
     * 노드를 마치고 떠난다. 적, 선택지, 진열품, 일시 강화를 모두 비운다.
     *
     * @param nextPhase 다음 단계 (탐험 또는 모닥불)
     */
    public void leaveNode(String nextPhase) {
        this.phase = nextPhase;
        this.monsters = new ArrayList<>();
        this.choices = new ArrayList<>();
        this.shop = new ArrayList<>();
        clearBattleBonus();
    }
}
