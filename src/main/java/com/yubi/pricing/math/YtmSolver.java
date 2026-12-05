package com.yubi.pricing.math;

import com.yubi.pricing.schedule.CashFlow;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;

public class YtmSolver {

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal TOLERANCE = new BigDecimal("1E-14");
    private static final int MAX_NEWTON_ITER = 60;
    private static final int MAX_BISECTION_ITER = 120;

    public static BigDecimal solveYtm(List<CashFlow> cashFlows, BigDecimal targetDirtyPrice,
                                      int frequency, BigDecimal couponRate) {
        if (cashFlows.isEmpty()) {
            return BigDecimal.ZERO;
        }
        int freq = Math.max(1, frequency);
        BigDecimal freqBd = BigDecimal.valueOf(freq);

        BigDecimal y = couponRate.compareTo(BigDecimal.ZERO) > 0
                ? couponRate
                : new BigDecimal("0.05");

        BigDecimal minBound = new BigDecimal("-0.95");
        BigDecimal maxBound = new BigDecimal("10.00");

        // Phase 1: Newton-Raphson
        for (int iter = 0; iter < MAX_NEWTON_ITER; iter++) {
            BigDecimal pv = presentValue(cashFlows, y, freqBd);
            BigDecimal diff = pv.subtract(targetDirtyPrice, MC);

            if (diff.abs().compareTo(TOLERANCE) <= 0) {
                return y;
            }

            BigDecimal dPvDy = presentValueDerivative(cashFlows, y, freqBd);
            if (dPvDy.abs().compareTo(new BigDecimal("1E-20")) < 0) {
                break;
            }

            BigDecimal nextY = y.subtract(diff.divide(dPvDy, MC), MC);
            if (nextY.compareTo(minBound) <= 0 || nextY.compareTo(maxBound) >= 0) {
                break;
            }
            y = nextY;
        }

        // Phase 2: Guaranteed Bisection Fallback
        BigDecimal low = minBound;
        BigDecimal high = maxBound;
        BigDecimal fLow = presentValue(cashFlows, low, freqBd).subtract(targetDirtyPrice, MC);

        for (int iter = 0; iter < MAX_BISECTION_ITER; iter++) {
            BigDecimal mid = low.add(high, MC).divide(BigDecimal.valueOf(2), MC);
            BigDecimal fMid = presentValue(cashFlows, mid, freqBd).subtract(targetDirtyPrice, MC);

            if (fMid.abs().compareTo(TOLERANCE) <= 0 || high.subtract(low, MC).abs().compareTo(TOLERANCE) <= 0) {
                return mid;
            }

            if (fLow.signum() == fMid.signum()) {
                low = mid;
                fLow = fMid;
            } else {
                high = mid;
            }
        }
        return low.add(high, MC).divide(BigDecimal.valueOf(2), MC);
    }

    public static BigDecimal presentValue(List<CashFlow> cashFlows, BigDecimal ytm, BigDecimal freq) {
        BigDecimal base = BigDecimal.ONE.add(ytm.divide(freq, MC), MC);
        BigDecimal pv = BigDecimal.ZERO;

        for (CashFlow cf : cashFlows) {
            BigDecimal discountFactor = DecimalMath.pow(base, cf.discountPeriods());
            pv = pv.add(cf.totalAmount().divide(discountFactor, MC), MC);
        }
        return pv;
    }

    private static BigDecimal presentValueDerivative(List<CashFlow> cashFlows, BigDecimal ytm, BigDecimal freq) {
        BigDecimal base = BigDecimal.ONE.add(ytm.divide(freq, MC), MC);
        BigDecimal dPv = BigDecimal.ZERO;

        for (CashFlow cf : cashFlows) {
            BigDecimal t = cf.discountPeriods();
            BigDecimal exp = t.add(BigDecimal.ONE, MC);
            BigDecimal denom = freq.multiply(DecimalMath.pow(base, exp), MC);
            BigDecimal term = t.multiply(cf.totalAmount(), MC).divide(denom, MC).negate();
            dPv = dPv.add(term, MC);
        }
        return dPv;
    }
}