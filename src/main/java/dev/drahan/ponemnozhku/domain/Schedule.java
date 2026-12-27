package dev.drahan.ponemnozhku.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Decides on which days a habit is shown. */
public sealed interface Schedule {

    Set<DayOfWeek> WORKDAYS = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
    Set<DayOfWeek> WEEKEND = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    boolean isShownOn(LocalDate day);

    /** How many check-ins fit between the two dates, both included. */
    int possibleCheckIns(LocalDate from, LocalDate to);

    String encode();

    static Schedule decode(String code) {
        String[] parts = code.split(":", 2);
        return switch (parts[0]) {
            case "daily" -> new Daily();
            case "days" -> new OnDays(Arrays.stream(parts[1].split(","))
                    .map(n -> DayOfWeek.of(Integer.parseInt(n))).collect(Collectors.toSet()));
            case "times" -> new TimesPerWeek(Integer.parseInt(parts[1]));
            default -> throw new IllegalArgumentException("Unknown schedule: " + code);
        };
    }

    record Daily() implements Schedule {
        @Override
        public boolean isShownOn(LocalDate day) {
            return true;
        }

        @Override
        public int possibleCheckIns(LocalDate from, LocalDate to) {
            return daysBetween(from, to);
        }

        @Override
        public String encode() {
            return "daily";
        }
    }

    record OnDays(Set<DayOfWeek> days) implements Schedule {
        public OnDays {
            if (days.isEmpty()) {
                throw new IllegalArgumentException("At least one weekday is needed");
            }
            days = Set.copyOf(days);
        }

        @Override
        public boolean isShownOn(LocalDate day) {
            return days.contains(day.getDayOfWeek());
        }

        @Override
        public int possibleCheckIns(LocalDate from, LocalDate to) {
            return from.isAfter(to) ? 0 : (int) from.datesUntil(to.plusDays(1)).filter(this::isShownOn).count();
        }

        @Override
        public String encode() {
            return "days:" + new TreeSet<>(days).stream()
                    .map(d -> String.valueOf(d.getValue())).collect(Collectors.joining(","));
        }
    }

    /** Shown every day, since she picks the days herself. */
    record TimesPerWeek(int times) implements Schedule {
        public TimesPerWeek {
            if (times < 1 || times > 6) {
                throw new IllegalArgumentException("Times per week must be 1 to 6: " + times);
            }
        }

        @Override
        public boolean isShownOn(LocalDate day) {
            return true;
        }

        @Override
        public int possibleCheckIns(LocalDate from, LocalDate to) {
            return times * daysBetween(from, to) / 7;
        }

        @Override
        public String encode() {
            return "times:" + times;
        }
    }

    private static int daysBetween(LocalDate from, LocalDate to) {
        return Math.max(0, (int) ChronoUnit.DAYS.between(from, to) + 1);
    }
}
