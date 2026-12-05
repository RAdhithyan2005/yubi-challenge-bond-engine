package com.yubi.pricing.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public enum DayCountConvention {
    ACT_360,
    ACT_365,
    THIRTY_360,
    ACT_ACT_ICMA;

    public static final MathContext MC = MathContext.DECIMAL128;

    public BigDecimal yearFraction(LocalDate startDate, LocalDate endDate,
                                   LocalDate refStart, LocalDate refEnd, int frequency) {
        if (!endDate.isAfter(startDate)) {
            return BigDecimal.ZERO;
        }

        return switch (this) {
            case ACT_360 -> BigDecimal.valueOf(ChronoUnit.DAYS.between(startDate, endDate))
                    .divide(BigDecimal.valueOf(360), MC);

            case ACT_365 -> BigDecimal.valueOf(ChronoUnit.DAYS.between(startDate, endDate))
                    .divide(BigDecimal.valueOf(365), MC);

            case THIRTY_360 -> {
                int y1 = startDate.getYear();
                int m1 = startDate.getMonthValue();
                int d1 = Math.min(startDate.getDayOfMonth(), 30);

                int y2 = endDate.getYear();
                int m2 = endDate.getMonthValue();
                int d2 = endDate.getDayOfMonth();
                if (d2 == 31 && d1 == 30) {
                    d2 = 30;
                }

                long days360 = 360L * (y2 - y1) + 30L * (m2 - m1) + (d2 - d1);
                yield BigDecimal.valueOf(days360).divide(BigDecimal.valueOf(360), MC);
            }

            case ACT_ACT_ICMA -> {
                long actualDays = ChronoUnit.DAYS.between(startDate, endDate);
                long periodDays = ChronoUnit.DAYS.between(refStart, refEnd);
                if (periodDays <= 0 || frequency <= 0) {
                    yield BigDecimal.valueOf(actualDays).divide(BigDecimal.valueOf(365), MC);
                }
                BigDecimal denom = BigDecimal.valueOf(periodDays).multiply(BigDecimal.valueOf(frequency), MC);
                yield BigDecimal.valueOf(actualDays).divide(denom, MC);
            }
        };
    }
}