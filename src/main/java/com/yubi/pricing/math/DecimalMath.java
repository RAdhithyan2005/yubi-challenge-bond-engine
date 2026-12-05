package com.yubi.pricing.math;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class DecimalMath {

    public static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal LN2 = lnInternal(TWO);

    private DecimalMath() {}

    public static BigDecimal pow(BigDecimal base, BigDecimal exponent) {
        if (exponent.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ONE;
        }
        if (base.compareTo(BigDecimal.ONE) == 0) {
            return BigDecimal.ONE;
        }
        if (base.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ArithmeticException("Base must be positive for fractional BigDecimal pow: " + base);
        }

        try {
            int intExp = exponent.intValueExact();
            return base.pow(intExp, MC);
        } catch (ArithmeticException ignored) {
            // Fractional exponent: base^exponent = exp(exponent * ln(base))
        }

        BigDecimal lnBase = ln(base);
        BigDecimal product = exponent.multiply(lnBase, MC);
        return exp(product);
    }

    public static BigDecimal ln(BigDecimal x) {
        if (x.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ArithmeticException("ln argument must be positive: " + x);
        }
        if (x.compareTo(BigDecimal.ONE) == 0) {
            return BigDecimal.ZERO;
        }

        int k = 0;
        BigDecimal m = x;
        BigDecimal upperBound = new BigDecimal("1.5");
        BigDecimal lowerBound = new BigDecimal("0.5");

        while (m.compareTo(upperBound) > 0) {
            m = m.divide(TWO, MC);
            k++;
        }
        while (m.compareTo(lowerBound) < 0) {
            m = m.multiply(TWO, MC);
            k--;
        }

        BigDecimal lnM = lnInternal(m);
        if (k == 0) {
            return lnM;
        }
        return lnM.add(LN2.multiply(BigDecimal.valueOf(k), MC), MC);
    }

    private static BigDecimal lnInternal(BigDecimal x) {
        BigDecimal num = x.subtract(BigDecimal.ONE, MC);
        BigDecimal den = x.add(BigDecimal.ONE, MC);
        BigDecimal u = num.divide(den, MC);
        BigDecimal u2 = u.multiply(u, MC);

        BigDecimal term = u;
        BigDecimal sum = u;
        BigDecimal eps = new BigDecimal("1E-36");

        for (int n = 1; n < 200; n++) {
            term = term.multiply(u2, MC);
            BigDecimal current = term.divide(BigDecimal.valueOf(2L * n + 1L), MC);
            sum = sum.add(current, MC);
            if (current.abs().compareTo(eps) < 0) {
                break;
            }
        }
        return sum.multiply(TWO, MC);
    }

    public static BigDecimal exp(BigDecimal x) {
        if (x.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ONE;
        }

        int r = 0;
        BigDecimal xr = x;
        BigDecimal threshold = new BigDecimal("0.1");
        while (xr.abs().compareTo(threshold) > 0) {
            xr = xr.divide(TWO, MC);
            r++;
        }

        BigDecimal sum = BigDecimal.ONE;
        BigDecimal term = BigDecimal.ONE;
        BigDecimal eps = new BigDecimal("1E-36");

        for (int n = 1; n < 100; n++) {
            term = term.multiply(xr, MC).divide(BigDecimal.valueOf(n), MC);
            sum = sum.add(term, MC);
            if (term.abs().compareTo(eps) < 0) {
                break;
            }
        }

        for (int i = 0; i < r; i++) {
            sum = sum.multiply(sum, MC);
        }
        return sum;
    }

    public static BigDecimal scaleMoney(BigDecimal val) {
        return val.setScale(8, RoundingMode.HALF_EVEN);
    }
}