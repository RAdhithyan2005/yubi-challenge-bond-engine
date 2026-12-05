package com.yubi.pricing.engine;

import com.yubi.pricing.calendar.HolidayCalendar;
import com.yubi.pricing.domain.BondTermSheet;
import com.yubi.pricing.domain.PricingResult;
import com.yubi.pricing.math.DecimalMath;
import com.yubi.pricing.math.YtmSolver;
import com.yubi.pricing.schedule.CashFlow;
import com.yubi.pricing.schedule.CashFlowScheduleGenerator;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class BondPricingEngine {

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal BPS_1 = new BigDecimal("0.0001");
    private final CashFlowScheduleGenerator scheduleGenerator;

    public BondPricingEngine(HolidayCalendar calendar) {
        this.scheduleGenerator = new CashFlowScheduleGenerator(calendar);
    }

    public PricingResult price(BondTermSheet bond) {
        CashFlowScheduleGenerator.ScheduleResult schedule = scheduleGenerator.generate(bond);
        List<CashFlow> flows = schedule.futureCashFlows();
        BigDecimal accrued = schedule.accruedInterest();

        if (flows.isEmpty()) {
            return new PricingResult(
                    bond.bondId(),
                    DecimalMath.scaleMoney(bond.faceValue()),
                    DecimalMath.scaleMoney(bond.faceValue()),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    bond.baseDemandQuantity() != null ? bond.baseDemandQuantity() : BigDecimal.ZERO,
                    0
            );
        }

        int freq = Math.max(1, bond.couponFrequency());
        BigDecimal freqBd = BigDecimal.valueOf(freq);

        BigDecimal dirtyPrice;
        BigDecimal cleanPrice;
        BigDecimal ytm;

        if (bond.marketYield() != null) {
            ytm = bond.marketYield();
            dirtyPrice = YtmSolver.presentValue(flows, ytm, freqBd);
            cleanPrice = dirtyPrice.subtract(accrued, MC);
        } else if (bond.marketCleanPrice() != null) {
            cleanPrice = bond.marketCleanPrice();
            dirtyPrice = cleanPrice.add(accrued, MC);
            ytm = YtmSolver.solveYtm(flows, dirtyPrice, freq, bond.annualCouponRate());
        } else {
            throw new IllegalArgumentException("Either marketYield or marketCleanPrice must be provided for bond: " + bond.bondId());
        }

        // Macaulay Duration, Modified Duration, Convexity, and DV01
        BigDecimal base = BigDecimal.ONE.add(ytm.divide(freqBd, MC), MC);
        BigDecimal weightedTimeSum = BigDecimal.ZERO;
        BigDecimal convexitySum = BigDecimal.ZERO;

        for (CashFlow cf : flows) {
            BigDecimal t = cf.discountPeriods();
            BigDecimal pvCf = cf.totalAmount().divide(DecimalMath.pow(base, t), MC);

            BigDecimal timeYears = t.divide(freqBd, MC);
            weightedTimeSum = weightedTimeSum.add(timeYears.multiply(pvCf, MC), MC);

            BigDecimal tPlusOne = t.add(BigDecimal.ONE, MC);
            BigDecimal convTerm = t.multiply(tPlusOne, MC).multiply(pvCf, MC);
            convexitySum = convexitySum.add(convTerm, MC);
        }

        BigDecimal macaulayDuration = weightedTimeSum.divide(dirtyPrice, MC);
        BigDecimal modifiedDuration = macaulayDuration.divide(base, MC);
        BigDecimal convexityDenom = dirtyPrice.multiply(freqBd.pow(2, MC), MC).multiply(base.pow(2, MC), MC);
        BigDecimal convexity = convexitySum.divide(convexityDenom, MC);
        BigDecimal dv01 = modifiedDuration.multiply(dirtyPrice, MC).multiply(BPS_1, MC);

        // Institutional Price Elasticity of Demand: Q(P) = Q0 * (P / Face)^(-epsilon), Ed = -epsilon
        BigDecimal q0 = bond.baseDemandQuantity() != null ? bond.baseDemandQuantity() : new BigDecimal("1000000");
        BigDecimal epsilon = bond.demandElasticityParam() != null ? bond.demandElasticityParam() : new BigDecimal("1.25");
        BigDecimal priceRatio = cleanPrice.divide(bond.faceValue(), MC);
        BigDecimal impliedDemand = q0.multiply(DecimalMath.pow(priceRatio, epsilon.negate()), MC);
        BigDecimal priceElasticityOfDemand = epsilon.negate();

        return new PricingResult(
                bond.bondId(),
                DecimalMath.scaleMoney(dirtyPrice),
                DecimalMath.scaleMoney(cleanPrice),
                DecimalMath.scaleMoney(accrued),
                DecimalMath.scaleMoney(ytm),
                DecimalMath.scaleMoney(macaulayDuration),
                DecimalMath.scaleMoney(modifiedDuration),
                DecimalMath.scaleMoney(convexity),
                DecimalMath.scaleMoney(dv01),
                DecimalMath.scaleMoney(priceElasticityOfDemand),
                DecimalMath.scaleMoney(impliedDemand),
                flows.size()
        );
    }

    public List<PricingResult> priceBatch(List<BondTermSheet> bonds) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Callable<PricingResult>> tasks = bonds.stream()
                    .map(bond -> (Callable<PricingResult>) () -> price(bond))
                    .toList();
            List<Future<PricingResult>> futures = executor.invokeAll(tasks);
            return futures.stream().map(f -> {
                try {
                    return f.get();
                } catch (InterruptedException | ExecutionException e) {
                    throw new RuntimeException("Batch bond pricing failed", e);
                }
            }).toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Batch execution interrupted", e);
        }
    }
}