package dev.drahan.ponemnozhku.domain;

import java.time.LocalDate;
import java.time.Month;

/** The days a yearly target covers when it is set on a given day. */
public record GoalPeriod(LocalDate from, LocalDate to) {

    /** In December the target is for next year; otherwise for what is left of this one. */
    public static GoalPeriod startingFrom(LocalDate today) {
        LocalDate from = today.getMonth() == Month.DECEMBER ? LocalDate.of(today.getYear() + 1, 1, 1) : today;
        return new GoalPeriod(from, LocalDate.of(from.getYear(), 12, 31));
    }

    public int year() {
        return to.getYear();
    }

    public boolean isWholeYear() {
        return from.getDayOfYear() == 1;
    }

    /** A bit below the maximum, so one missed day doesn't put the goal out of reach. */
    public static int suggestTarget(int maximum) {
        int rounded = (int) Math.round(maximum * 0.96 / 5) * 5;
        return Math.max(1, rounded > 0 && rounded < maximum ? rounded : maximum - 1);
    }
}
