package com.yubi.pricing.schedule;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CashFlow(
        LocalDate unadjustedDate,
        LocalDate paymentDate,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal couponAmount,
        BigDecimal principalAmount,
        BigDecimal totalAmount,
        BigDecimal accrualFraction,
        BigDecimal discountPeriods
) {}