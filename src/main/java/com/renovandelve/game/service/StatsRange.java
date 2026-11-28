package com.renovandelve.game.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 운영 통계의 기간. 오늘은 시간 단위, 7일·30일은 하루 단위로 나눈다.
 */
public enum StatsRange {
    TODAY(ChronoUnit.HOURS, 0),
    WEEK(ChronoUnit.DAYS, 7),
    MONTH(ChronoUnit.DAYS, 30);

    private final ChronoUnit bucket;
    private final int days;

    StatsRange(ChronoUnit bucket, int days) {
        this.bucket = bucket;
        this.days = days;
    }

    /** @return 구간 단위 (시간 / 하루) */
    public ChronoUnit bucket() {
        return bucket;
    }

    /**
     * 기간의 시작 시각. 오늘이면 오늘 0시, 7일이면 6일 전 0시(오늘 포함 7일).
     *
     * @param today 오늘 날짜
     * @return 시작 시각
     */
    public LocalDateTime start(LocalDate today) {
        return this == TODAY ? today.atStartOfDay() : today.minusDays(days - 1L).atStartOfDay();
    }

    /**
     * 화면이 보낸 값을 읽는다. 비었거나 모르는 값이면 7일.
     *
     * @param value TODAY / WEEK / MONTH
     * @return 기간
     */
    public static StatsRange parse(String value) {
        if (value == null) return WEEK;
        for (StatsRange range : values()) {
            if (range.name().equalsIgnoreCase(value.trim())) return range;
        }
        return WEEK;
    }
}
