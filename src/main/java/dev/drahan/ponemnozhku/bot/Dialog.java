package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.domain.Schedule;
import java.util.List;

/**
 * An unfinished dialogue, stored as JSON so it survives a restart.
 *
 * @param habitId  the habit being changed, or null while adding a new one
 * @param schedule encoded, once chosen
 * @param weekdays ISO numbers ticked so far
 * @param promptId the message with the current question; buttons on any other message are ignored
 */
record Dialog(Step step, Long habitId, String name, String schedule, List<Integer> weekdays, Long promptId) {

    enum Step {NAME, SCHEDULE, WEEKDAYS, TIMES, TARGET}

    static Dialog adding() {
        return new Dialog(Step.NAME, null, null, null, List.of(), null);
    }

    static Dialog changing(long habitId, String name, Schedule schedule, Step step) {
        return new Dialog(step, habitId, name, schedule.encode(), List.of(), null);
    }

    boolean isAdding() {
        return habitId == null;
    }

    Dialog at(Step next) {
        return new Dialog(next, habitId, name, schedule, weekdays, promptId);
    }

    Dialog named(String newName) {
        return new Dialog(step, habitId, newName, schedule, weekdays, promptId);
    }

    Dialog scheduled(Schedule chosen) {
        return new Dialog(Step.TARGET, habitId, name, chosen.encode(), weekdays, promptId);
    }

    Dialog withWeekdays(List<Integer> days) {
        return new Dialog(step, habitId, name, schedule, days, promptId);
    }

    Dialog askedIn(long messageId) {
        return new Dialog(step, habitId, name, schedule, weekdays, messageId);
    }
}
