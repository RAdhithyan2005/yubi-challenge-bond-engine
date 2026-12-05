package com.yubi.pricing.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record BondTermSheet(
        String bondId,
        BigDecimal faceValue,
        BigDecimal annualCouponRate,
        int couponFrequency,
        LocalDate issueDate,
        LocalDate maturityDate,
        LocalDate settlementDate,
        DayCountConvention dayCountConvention,
        BusinessDayConvention businessDayConvention,
        BigDecimal marketYield,
        BigDecimal marketCleanPrice,
        BigDecimal baseDemandQuantity,
        BigDecimal demandElasticityParam
) {
    public BondTermSheet {
        Objects.requireNonNull(bondId, "bondId is required");
        Objects.requireNonNull(faceValue, "faceValue is required");
        Objects.requireNonNull(annualCouponRate, "annualCouponRate is required");
        Objects.requireNonNull(issueDate, "issueDate is required");
        Objects.requireNonNull(maturityDate, "maturityDate is required");
        Objects.requireNonNull(settlementDate, "settlementDate is required");
        Objects.requireNonNull(dayCountConvention, "dayCountConvention is required");
        Objects.requireNonNull(businessDayConvention, "businessDayConvention is required");

        if (faceValue.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("faceValue must be positive");
        }
        if (annualCouponRate.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("annualCouponRate cannot be negative");
        }
        if (settlementDate.isAfter(maturityDate)) {
            throw new IllegalArgumentException("settlementDate cannot be after maturityDate");
        }
    }
}