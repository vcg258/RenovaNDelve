package com.renovandelve.global.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JosaTest {

    @Test
    void hangulWithAndWithoutFinalConsonant() {
        assertThat(Josa.eulReul("검")).isEqualTo("을");
        assertThat(Josa.eulReul("포션")).isEqualTo("을");
        assertThat(Josa.eulReul("도끼")).isEqualTo("를");
        assertThat(Josa.iGa("늑대")).isEqualTo("가");
        assertThat(Josa.iGa("악마의 계약검")).isEqualTo("이");
        assertThat(Josa.eunNeun("고블린")).isEqualTo("은");
        assertThat(Josa.eunNeun("해골 전사")).isEqualTo("는");
    }

    @Test
    void numbersFollowHowTheLastDigitIsRead() {
        // 영, 일, 삼, 육, 칠, 팔 → 받침 있음 / 이, 사, 오, 구 → 받침 없음
        assertThat(Josa.eulReul("70")).isEqualTo("을");
        assertThat(Josa.eulReul("31")).isEqualTo("을");
        assertThat(Josa.eulReul("12")).isEqualTo("를");
        assertThat(Josa.eulReul("45")).isEqualTo("를");
        assertThat(Josa.eulReul("9")).isEqualTo("를");
        assertThat(Josa.eulReul("100")).isEqualTo("을");
    }

    @Test
    void closingBracketsAndSpacesAreSkipped() {
        assertThat(Josa.eulReul("회복 물약 (소)")).isEqualTo("를");
        assertThat(Josa.iGa("'천상의 깃털' ")).isEqualTo("이");
    }

    @Test
    void unknownEndingKeepsBothForms() {
        assertThat(Josa.eulReul("HP")).isEqualTo("을(를)");
        assertThat(Josa.iGa("")).isEqualTo("이(가)");
        assertThat(Josa.eunNeun(null)).isEqualTo("은(는)");
    }
}
