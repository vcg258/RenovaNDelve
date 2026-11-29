package com.renovandelve.game.repository;

/**
 * 왕국의 저울: 회원 한 명이 기간 안의 원정에서 쌓은 성향 합계.
 */
public interface AffinitySumRow {
    Long getMemberId();
    Long getHeaven();
    Long getAbyss();
    Long getHuman();
}
