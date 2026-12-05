package com.yubi.pricing;

import com.yubi.pricing.calendar.HolidayCalendar;
import com.yubi.pricing.domain.*;
import com.yubi.pricing.engine.BondPricingEngine;
import com.yubi.pricing.math.DecimalMath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InvariantVerificationTest {

    private static final MathContext MC = MathContext.DECIMAL128;
    private BondPricingEngine engine;

    @BeforeEach
    void setUp() {
        HolidayCalendar calendar = new HolidayCalendar(Set.of(
                LocalDate.of(2026, 1, 26),
                LocalDate.of(2026, 8, 15),
                LocalDate.of(2026, 10, 2)
        ));
        engine = new BondPricingEngine(calendar);
    }

    @Test
    @DisplayName("Invariant 1: Dirty Price == Clean Price + Accrued Interest across all conventions")
    void verifyAccountingIdentityInvariant() {
        for (DayCountConvention dcc : DayCountConvention.values()) {
            for (BusinessDayConvention bdc : BusinessDayConvention.values()) {
                BondTermSheet bond = new BondTermSheet(
                        "INV1-" + dcc + "-" + bdc,
                        new BigDecimal("1000.00"),
                        new BigDecimal("0.085"),
                        2,
                        LocalDate.of(2024, 2, 15),
                        LocalDate.of(2029, 2, 15),
                        LocalDate.of(2026, 5, 10),
                        dcc,
                        bdc,
                        new BigDecimal("0.0725"),
                        null,
                        new BigDecimal("500000"),
                        new BigDecimal("1.35")
                );

                PricingResult res = engine.price(bond);
                BigDecimal reconstructedDirty = res.cleanPrice().add(res.accruedInterest());
                BigDecimal diff = res.dirtyPrice().subtract(reconstructedDirty).abs();

                assertTrue(diff.compareTo(new BigDecimal("0.00000001")) <= 0,
                        "Accounting identity violated for " + dcc + ": diff=" + diff);
            }
        }
    }

    @Test
    @DisplayName("Invariant 2: Round-trip Price -> SolveYTM -> Price parity within 1E-6")
    void verifyRoundTripYtmParity() {
        BigDecimal[] testYields = {
                new BigDecimal("-0.015"), // Negative yield regime
                new BigDecimal("0.0001"), // Near-zero yield
                new BigDecimal("0.0750"), // Par/Investment grade
                new BigDecimal("0.2450"), // High yield
                new BigDecimal("0.7500")  // Distressed regime (triggers bisection fallback)
        };

        for (BigDecimal inputYield : testYields) {
            BondTermSheet byYield = new BondTermSheet(
                    "RT-YIELD-" + inputYield,
                    new BigDecimal("1000.00"),
                    new BigDecimal("0.0800"),
                    2,
                    LocalDate.of(2024, 1, 15),
                    LocalDate.of(2029, 1, 15),
                    LocalDate.of(2026, 4, 10),
                    DayCountConvention.ACT_365,
                    BusinessDayConvention.MODIFIED_FOLLOWING,
                    inputYield,
                    null,
                    new BigDecimal("100000"),
                    new BigDecimal("1.50")
            );
            PricingResult priced = engine.price(byYield);

            BondTermSheet byPrice = new BondTermSheet(
                    "RT-PRICE-" + inputYield,
                    new BigDecimal("1000.00"),
                    new BigDecimal("0.0800"),
                    2,
                    LocalDate.of(2024, 1, 15),
                    LocalDate.of(2029, 1, 15),
                    LocalDate.of(2026, 4, 10),
                    DayCountConvention.ACT_365,
                    BusinessDayConvention.MODIFIED_FOLLOWING,
                    null,
                    priced.cleanPrice(),
                    new BigDecimal("100000"),
                    new BigDecimal("1.50")
            );
            PricingResult solved = engine.price(byPrice);

            BigDecimal ytmError = inputYield.subtract(solved.yieldToMaturity()).abs();
            assertTrue(ytmError.compareTo(new BigDecimal("0.000001")) <= 0,
                    "YTM round-trip drift for yield " + inputYield + ": solved=" + solved.yieldToMaturity());
        }
    }

    @Test
    @DisplayName("Invariant 3: Par Bond Rule (Clean == Dirty == Face when Yield == Coupon on Coupon Date)")
    void verifyParBondInvariant() {
        BondTermSheet parBond = new BondTermSheet(
                "PAR-BOND",
                new BigDecimal("1000.00"),
                new BigDecimal("0.0750"),
                4,
                LocalDate.of(2023, 6, 30),
                LocalDate.of(2028, 6, 30),
                LocalDate.of(2026, 6, 30),
                DayCountConvention.THIRTY_360,
                BusinessDayConvention.UNADJUSTED,
                new BigDecimal("0.0750"),
                null,
                new BigDecimal("100000"),
                new BigDecimal("1.20")
        );

        PricingResult res = engine.price(parBond);
        assertEquals(0, res.accruedInterest().compareTo(BigDecimal.ZERO));
        assertEquals(0, res.cleanPrice().compareTo(new BigDecimal("1000.00000000")));
        assertEquals(0, res.dirtyPrice().compareTo(new BigDecimal("1000.00000000")));
    }

    @Test
    @DisplayName("Invariant 4: Strict Price-Yield Monotonicity & Positive Convexity")
    void verifyMonotonicityAndConvexity() {
        BigDecimal prevPrice = null;
        for (int bps = 100; bps <= 1500; bps += 100) {
            BigDecimal y = BigDecimal.valueOf(bps).divide(BigDecimal.valueOf(10000), MC);
            BondTermSheet b = new BondTermSheet(
                    "MONO-" + bps,
                    new BigDecimal("1000.00"),
                    new BigDecimal("0.0650"),
                    2,
                    LocalDate.of(2024, 1, 1),
                    LocalDate.of(2034, 1, 1),
                    LocalDate.of(2026, 3, 15),
                    DayCountConvention.ACT_365,
                    BusinessDayConvention.FOLLOWING,
                    y,
                    null,
                    new BigDecimal("250000"),
                    new BigDecimal("1.10")
            );
            PricingResult res = engine.price(b);
            assertTrue(res.convexity().compareTo(BigDecimal.ZERO) > 0, "Convexity must be strictly positive");
            assertTrue(res.modifiedDuration().compareTo(BigDecimal.ZERO) > 0, "Modified duration must be positive");
            assertTrue(res.priceElasticityOfDemand().compareTo(BigDecimal.ZERO) < 0, "Demand elasticity must be negative");

            if (prevPrice != null) {
                assertTrue(res.dirtyPrice().compareTo(prevPrice) < 0,
                        "Price must strictly decrease as yield rises");
            }
            prevPrice = res.dirtyPrice();
        }
    }

    @Test
    @DisplayName("Invariant 5: Deterministic Concurrency Parity (Sequential == Virtual Thread Batch)")
    void verifyDeterministicConcurrencyParity() {
        List<BondTermSheet> portfolio = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            portfolio.add(new BondTermSheet(
                    "CONC-" + i,
                    new BigDecimal("1000.00"),
                    new BigDecimal("0.06").add(BigDecimal.valueOf(i % 10).multiply(new BigDecimal("0.002"))),
                    2,
                    LocalDate.of(2024, 1, 15),
                    LocalDate.of(2030, 1, 15),
                    LocalDate.of(2026, 4, 10),
                    DayCountConvention.ACT_365,
                    BusinessDayConvention.MODIFIED_FOLLOWING,
                    new BigDecimal("0.075"),
                    null,
                    new BigDecimal("500000"),
                    new BigDecimal("1.30")
            ));
        }

        List<PricingResult> sequential = portfolio.stream().map(engine::price).toList();
        List<PricingResult> parallel = engine.priceBatch(portfolio);

        assertEquals(sequential.size(), parallel.size());
        for (int i = 0; i < sequential.size(); i++) {
            assertEquals(sequential.get(i), parallel.get(i),
                    "Bit-for-bit parity mismatch at index " + i);
        }
    }

    @Test
    @DisplayName("Invariant 6: Adversarial Boundary Conditions (Maturity Day, Zero-Coupon, Fractional Power)")
    void verifyBoundaryAndAdversarialCases() {
        // Case A: Settlement == Maturity
        BondTermSheet matured = new BondTermSheet(
                "BOUND-MAT",
                new BigDecimal("1000.00"),
                new BigDecimal("0.08"),
                2,
                LocalDate.of(2022, 5, 1),
                LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 5, 1),
                DayCountConvention.ACT_365,
                BusinessDayConvention.MODIFIED_FOLLOWING,
                new BigDecimal("0.07"),
                null,
                new BigDecimal("100000"),
                new BigDecimal("1.00")
        );
        PricingResult matRes = engine.price(matured);
        assertEquals(0, matRes.cleanPrice().compareTo(new BigDecimal("1000.00000000")));
        assertEquals(0, matRes.remainingCashFlows());

        // Case B: DecimalMath fractional power accuracy (1.04^2.5 = 1.103019901180391...)
        BigDecimal powCheck = DecimalMath.pow(new BigDecimal("1.04"), new BigDecimal("2.5"));
        BigDecimal expected = new BigDecimal("1.103019901180391");
        assertTrue(powCheck.subtract(expected).abs().compareTo(new BigDecimal("0.000000000001")) < 0,
                "Actual powCheck was: " + powCheck);
    }
}