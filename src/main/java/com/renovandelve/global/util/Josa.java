package com.renovandelve.global.util;

/**
 * 낱말 뒤에 붙는 조사(을/를, 이/가, 은/는)를 마지막 글자의 받침으로 고른다.
 * 숫자는 읽는 소리(영, 일, 이, 삼...)로 판단하고, 판단할 수 없으면 "을(를)"처럼 두 꼴을 함께 돌려준다.
 */
public final class Josa {

    private static final String CLOSING = ")]}'\"」』 ";

    private Josa() {
    }

    /**
     * @param word 조사 앞 낱말
     * @return "을", "를" 또는 "을(를)"
     */
    public static String eulReul(String word) {
        return pick(word, "을", "를");
    }

    /**
     * @param word 조사 앞 낱말
     * @return "이", "가" 또는 "이(가)"
     */
    public static String iGa(String word) {
        return pick(word, "이", "가");
    }

    /**
     * @param word 조사 앞 낱말
     * @return "은", "는" 또는 "은(는)"
     */
    public static String eunNeun(String word) {
        return pick(word, "은", "는");
    }

    private static String pick(String word, String withFinal, String withoutFinal) {
        Boolean hasFinal = hasFinalConsonant(word);
        if (hasFinal == null) {
            return withFinal + "(" + withoutFinal + ")";
        }
        return hasFinal ? withFinal : withoutFinal;
    }

    /** 마지막 글자에 받침이 있으면 true, 없으면 false, 알 수 없으면 null. */
    private static Boolean hasFinalConsonant(String word) {
        if (word == null) {
            return null;
        }
        int i = word.length() - 1;
        while (i >= 0 && CLOSING.indexOf(word.charAt(i)) >= 0) {
            i--;
        }
        if (i < 0) {
            return null;
        }
        char last = word.charAt(i);
        if (last >= '가' && last <= '힣') {
            return (last - '가') % 28 != 0;
        }
        if (last >= '0' && last <= '9') {
            // 영(0), 일, 삼, 육, 칠, 팔은 받침이 있다. 10, 100, 1000(십, 백, 천)도 0으로 끝나 같다.
            return "013678".indexOf(last) >= 0;
        }
        return null;
    }
}
