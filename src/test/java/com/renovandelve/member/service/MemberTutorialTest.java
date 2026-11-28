package com.renovandelve.member.service;

import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.mapper.MemberMapperImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 기본 안내는 계정마다 처음 한 번만 자동으로 뜬다: 본 시각을 남기고, 내 정보에 봤는지 내려 준다.
 */
class MemberTutorialTest {

    @Test
    @DisplayName("처음 본 시각만 남고, 다시 불러도 바뀌지 않는다")
    void keepsFirstSeenTime() {
        MemberEntity member = MemberEntity.builder().memberId(1L).loginId("tester").build();
        assertThat(member.getTutorialSeenAt()).isNull();

        member.markTutorialSeen();
        LocalDateTime first = member.getTutorialSeenAt();
        member.markTutorialSeen();

        assertThat(first).isNotNull();
        assertThat(member.getTutorialSeenAt()).isEqualTo(first);
    }

    @Test
    @DisplayName("내 정보의 tutorialSeen은 본 시각이 있는지로 정해진다")
    void profileExposesFlag() {
        MemberMapperImpl mapper = new MemberMapperImpl();
        MemberEntity member = MemberEntity.builder().memberId(1L).loginId("tester").build();

        assertThat(mapper.toProfileDTO(member, 0, 0).tutorialSeen()).isFalse();
        member.markTutorialSeen();
        assertThat(mapper.toProfileDTO(member, 0, 0).tutorialSeen()).isTrue();
    }
}
