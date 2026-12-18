package com.renovandelve.game.repository;

/**
 * 출신 해금: 회원이 클리어한 원정 하나의 마지막 성향.
 */
public interface ClearedAffinityRow {
    int getHeaven();
    int getAbyss();
    int getHuman();
}
