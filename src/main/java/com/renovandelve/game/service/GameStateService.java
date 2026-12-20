package com.renovandelve.game.service;

import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.game.domain.gamestateentity.GameStateEntity;
import com.renovandelve.game.dto.request.NewGameRequest;
import com.renovandelve.game.dto.response.LastRunDTO;
import com.renovandelve.game.dto.response.SetupOptionsDTO;


public interface GameStateService {

    /**
     * 새 게임 세팅 화면용 선택지 목록 (장비 / 스킬 / 유물 + 예산)
     */
    SetupOptionsDTO getSetupOptions(MemberEntity member);

    /**
     * 메인 화면 배경: 마지막으로 끝난(클리어·패배) 원정에서 단독 1위였던 세력.
     *
     * @param member 회원
     * @return 세력 (끝난 원정이 없거나 기울지 않았으면 세력이 null)
     */
    LastRunDTO lastRun(MemberEntity member);

    /**
     * 새 게임 시작. 기존 진행 중 게임은 자동 종료 처리.
     * 스타팅 포인트 예산 검증은 서버에서 수행한다.
     */
    GameStateEntity createNewGame(NewGameRequest request, MemberEntity member);


    /**
     * 진행 중인 게임 포기 (isActive = false)
     */
    void abandonGame(MemberEntity member);
}
