package dev.drahan.ponemnozhku.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScheduleTest {

    private static final LocalDate JAN_1 = LocalDate.of(2027, 1, 1);
    private static final LocalDate DEC_31 = LocalDate.of(2027, 12, 31);
    private static final Schedule WORKDAYS = new Schedule.OnDays(Schedule.WORKDAYS);
    private static final Schedule WEEKEND = new Schedule.OnDays(Schedule.WEEKEND);

    @Test
    void countsMatchingDaysInTheWholeYear() {
        assertThat(new Schedule.Daily().possibleCheckIns(JAN_1, DEC_31)).isEqualTo(365);
        assertThat(WORKDAYS.possibleCheckIns(JAN_1, DEC_31)).isEqualTo(261);
        assertThat(WEEKEND.possibleCheckIns(JAN_1, DEC_31)).isEqualTo(104);
        assertThat(new Schedule.TimesPerWeek(3).possibleCheckIns(JAN_1, DEC_31)).isEqualTo(156);
        assertThat(new Schedule.Daily().possibleCheckIns(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31)))
                .isEqualTo(366);
    }

    @Test
    void countsOnlyMatchingDaysThatAreLeft() {
        LocalDate july = LocalDate.of(2027, 7, 1); // a Thursday, 184 days left
        assertThat(new Schedule.Daily().possibleCheckIns(july, DEC_31)).isEqualTo(184);
        assertThat(WORKDAYS.possibleCheckIns(july, DEC_31)).isEqualTo(132);
        assertThat(WEEKEND.possibleCheckIns(july, DEC_31)).isEqualTo(52);
        assertThat(WORKDAYS.possibleCheckIns(DEC_31.plusDays(1), DEC_31)).isZero();
    }

    @Test
    void showsHabitsOnTheirDays() {
        LocalDate friday = LocalDate.of(2027, 1, 1);
        assertThat(WORKDAYS.isShownOn(friday)).isTrue();
        assertThat(WORKDAYS.isShownOn(friday.plusDays(1))).isFalse();
        assertThat(new Schedule.TimesPerWeek(2).isShownOn(friday.plusDays(1))).isTrue();
    }

    @Test
    void survivesEncoding() {
        for (Schedule schedule : List.of(new Schedule.Daily(), WORKDAYS, new Schedule.TimesPerWeek(3),
                new Schedule.OnDays(Set.of(DayOfWeek.SUNDAY)))) {
            assertThat(Schedule.decode(schedule.encode())).isEqualTo(schedule);
        }
    }

    @ParameterizedTest
    @CsvSource({"0,250,0", "1,250,1", "1,365,1", "14,250,6", "23,365,6", "250,250,100", "300,250,120"})
    void roundsPercentagesButShowsTheFirstStep(int done, int target, int percent) {
        assertThat(new Progress(done, target).percent()).isEqualTo(percent);
    }

    @ParameterizedTest
    @CsvSource({"261,250", "365,350", "156,150", "104,100", "10,9", "5,4", "2,1", "1,1", "0,1"})
    void suggestsATargetBelowTheMaximum(int maximum, int suggestion) {
        assertThat(GoalPeriod.suggestTarget(maximum)).isEqualTo(suggestion);
    }

    @Test
    void goalPeriodIsTheRestOfTheYearAndNextYearInDecember() {
        assertThat(GoalPeriod.startingFrom(LocalDate.of(2027, 7, 1)))
                .isEqualTo(new GoalPeriod(LocalDate.of(2027, 7, 1), DEC_31));
        assertThat(GoalPeriod.startingFrom(LocalDate.of(2026, 12, 27))).isEqualTo(new GoalPeriod(JAN_1, DEC_31));
    }
}
