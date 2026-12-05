package com.yubi.pricing.schedule;

import com.yubi.pricing.calendar.HolidayCalendar;
import com.yubi.pricing.domain.BondTermSheet;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CashFlowScheduleGenerator {

    private static final MathContext MC = MathContext.DECIMAL128;
    private final HolidayCalendar calendar;

    public CashFlowScheduleGenerator(HolidayCalendar calendar) {
        this.calendar = calendar;
    }

    public record ScheduleResult(
            List<CashFlow> futureCashFlows,
            BigDecimal accruedInterest,
            LocalDate lastCouponDate,
            LocalDate nextCouponDate
    ) {}

    public ScheduleResult generate(BondTermSheet bond) {
        LocalDate settlement = bond.settlementDate();
        LocalDate maturity = bond.maturityDate();

        if (settlement.isEqual(maturity)) {
            return new ScheduleResult(Collections.emptyList(), BigDecimal.ZERO, maturity, maturity);
        }

        if (bond.couponFrequency() == 0 || bond.annualCouponRate().compareTo(BigDecimal.ZERO) == 0) {
            LocalDate adjMaturity = calendar.adjust(maturity, bond.businessDayConvention());
            BigDecimal yearFrac = bond.dayCountConvention().yearFraction(
                    settlement, adjMaturity, bond.issueDate(), adjMaturity, 1);
            CashFlow redemption = new CashFlow(
                    maturity, adjMaturity, settlement, adjMaturity,
                    BigDecimal.ZERO, bond.faceValue(), bond.faceValue(),
                    yearFrac, yearFrac
            );
            return new ScheduleResult(List.of(redemption), BigDecimal.ZERO, bond.issueDate(), adjMaturity);
        }

        int monthsPerPeriod = 12 / bond.couponFrequency();
        List<LocalDate> unadjustedDates = new ArrayList<>();
        LocalDate cursor = maturity;
        int step = 0;
        while (cursor.isAfter(bond.issueDate())) {
            unadjustedDates.add(cursor);
            step++;
            cursor = maturity.minusMonths((long) step * monthsPerPeriod);
        }
        unadjustedDates.add(bond.issueDate());
        Collections.reverse(unadjustedDates);

        int nextIdx = 1;
        while (nextIdx < unadjustedDates.size() - 1 && !unadjustedDates.get(nextIdx).isAfter(settlement)) {
            nextIdx++;
        }

        LocalDate prevUnadj = unadjustedDates.get(nextIdx - 1);
        LocalDate nextUnadj = unadjustedDates.get(nextIdx);

        LocalDate prevAdj = calendar.adjust(prevUnadj, bond.businessDayConvention());
        LocalDate nextAdj = calendar.adjust(nextUnadj, bond.businessDayConvention());

        BigDecimal accruedFraction = bond.dayCountConvention().yearFraction(
                prevUnadj, settlement, prevUnadj, nextUnadj, bond.couponFrequency());
        BigDecimal accruedInterest = bond.faceValue()
                .multiply(bond.annualCouponRate(), MC)
                .multiply(accruedFraction, MC);

        long totalPeriodDays = Math.max(1, ChronoUnit.DAYS.between(prevUnadj, nextUnadj));
        long remainingPeriodDays = Math.max(0, ChronoUnit.DAYS.between(settlement, nextUnadj));
        BigDecimal stubRatio = BigDecimal.valueOf(remainingPeriodDays)
                .divide(BigDecimal.valueOf(totalPeriodDays), MC);

        List<CashFlow> futureCashFlows = new ArrayList<>();
        for (int i = nextIdx; i < unadjustedDates.size(); i++) {
            LocalDate pStart = unadjustedDates.get(i - 1);
            LocalDate pEnd = unadjustedDates.get(i);
            LocalDate payDate = calendar.adjust(pEnd, bond.businessDayConvention());

            BigDecimal periodFrac = bond.dayCountConvention().yearFraction(
                    pStart, pEnd, pStart, pEnd, bond.couponFrequency());
            BigDecimal couponAmt = bond.faceValue()
                    .multiply(bond.annualCouponRate(), MC)
                    .multiply(periodFrac, MC);

            boolean isMaturity = (i == unadjustedDates.size() - 1);
            BigDecimal principalAmt = isMaturity ? bond.faceValue() : BigDecimal.ZERO;
            BigDecimal totalAmt = couponAmt.add(principalAmt, MC);

            BigDecimal discountPeriods = stubRatio.add(BigDecimal.valueOf(i - nextIdx), MC);

            futureCashFlows.add(new CashFlow(
                    pEnd, payDate, pStart, pEnd,
                    couponAmt, principalAmt, totalAmt,
                    periodFrac, discountPeriods
            ));
        }

        return new ScheduleResult(futureCashFlows, accruedInterest, prevAdj, nextAdj);
    }
}