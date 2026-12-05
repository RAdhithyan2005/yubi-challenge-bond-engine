package com.yubi.pricing.domain;

import java.math.BigDecimal;

public record PricingResult(
        String bondId,
        BigDecimal dirtyPrice,
        BigDecimal cleanPrice,
        BigDecimal accruedInterest,
        BigDecimal yieldToMaturity,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
        BigDecimal priceElasticityOfDemand,
        BigDecimal impliedDemandQuantity,
        int remainingCashFlows
) {}