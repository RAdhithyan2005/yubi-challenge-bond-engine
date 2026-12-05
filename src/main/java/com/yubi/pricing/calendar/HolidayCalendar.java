package com.yubi.pricing.calendar;

import com.yubi.pricing.domain.BusinessDayConvention;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class HolidayCalendar {

    private final Set<LocalDate> holidays;

    public HolidayCalendar() {
        this.holidays = Collections.emptySet();
    }

    public HolidayCalendar(Set<LocalDate> holidays) {
        this.holidays = Set.copyOf(new HashSet<>(holidays));
    }

    public boolean isBusinessDay(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
            return false;
        }
        return !holidays.contains(date);
    }

    public LocalDate adjust(LocalDate date, BusinessDayConvention convention) {
        if (convention == BusinessDayConvention.UNADJUSTED || isBusinessDay(date)) {
            return date;
        }

        return switch (convention) {
            case UNADJUSTED -> date;
            case FOLLOWING -> nextBusinessDay(date);
            case MODIFIED_FOLLOWING -> {
                LocalDate adjusted = nextBusinessDay(date);
                if (adjusted.getMonthValue() != date.getMonthValue()) {
                    adjusted = previousBusinessDay(date);
                }
                yield adjusted;
            }
        };
    }

    private LocalDate nextBusinessDay(LocalDate date) {
        LocalDate current = date;
        while (!isBusinessDay(current)) {
            current = current.plusDays(1);
        }
        return current;
    }

    private LocalDate previousBusinessDay(LocalDate date) {
        LocalDate current = date;
        while (!isBusinessDay(current)) {
            current = current.minusDays(1);
        }
        return current;
    }
}