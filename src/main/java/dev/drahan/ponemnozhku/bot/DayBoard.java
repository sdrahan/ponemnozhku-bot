package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.BotProperties;
import dev.drahan.ponemnozhku.domain.Habit;
import dev.drahan.ponemnozhku.domain.Schedule;
import dev.drahan.ponemnozhku.store.Day;
import dev.drahan.ponemnozhku.store.Days;
import dev.drahan.ponemnozhku.store.Habits;
import dev.drahan.ponemnozhku.telegram.Button;
import dev.drahan.ponemnozhku.telegram.Telegram;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The daily messages and the evening nudge. The database holds the truth and the chat follows it: a change marks days
 * as stale, and a stale day is redrawn until Telegram has accepted it.
 */
@Component
class DayBoard {

    static final String CALLBACK_PREFIX = "m:";
    private static final List<List<Button>> NO_BUTTONS = List.of();

    private final Days days;
    private final Habits habits;
    private final Telegram telegram;
    private final TransactionTemplate transaction;
    private final BotProperties properties;
    private final Clock clock;

    DayBoard(Days days, Habits habits, Telegram telegram, TransactionTemplate transaction, BotProperties properties,
            Clock clock) {
        this.days = days;
        this.habits = habits;
        this.telegram = telegram;
        this.transaction = transaction;
        this.properties = properties;
        this.clock = clock;
    }

    /** Does whatever is due by now. Safe to call at any time and as often as you like. */
    void tick(long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        days.stale(userId).forEach(this::redraw);
        if (now.toLocalTime().isBefore(properties.morningTime())) {
            return;
        }
        LocalDate today = now.toLocalDate();
        days.withNudgeBefore(userId, today).forEach(this::removeNudge);
        sendIfMissing(userId, today);
        days.openBefore(userId, today.minusDays(1)).forEach(this::close);
        if (!now.toLocalTime().isBefore(properties.eveningTime())) {
            days.find(userId, today).filter(day -> !day.nudged()).ifPresent(this::nudge);
        }
    }

    /** Handles a tap: the button says which state it leads to, so repeating it changes nothing. */
    void onTap(long userId, String data) {
        String[] parts = data.split(":");
        long habitId = Long.parseLong(parts[2]);
        boolean checked = parts[3].equals("1");
        Day day = days.find(userId, Long.parseLong(parts[1])).orElse(null);
        if (day == null || day.closed() || days.habits(day.id()).stream().noneMatch(h -> h.id() == habitId)) {
            return;
        }
        transaction.executeWithoutResult(status -> {
            if (checked) {
                habits.check(habitId, day.date());
            } else {
                habits.uncheck(habitId, day.date());
            }
            days.markStaleFrom(userId, day.date());
        });
        days.stale(userId).forEach(this::redraw);
    }

    /** Brings today's message in line after a habit was added, changed or archived. */
    void onHabitsChanged(long userId) {
        LocalDate today = LocalDate.now(clock);
        days.find(userId, today).ifPresent(day -> transaction.executeWithoutResult(status -> {
            Set<Long> due = dueOn(userId, today).stream().map(Habit::id).collect(Collectors.toSet());
            for (Habit shown : days.habits(day.id())) {
                if (!due.remove(shown.id()) && !habits.isChecked(shown.id(), today)) {
                    days.removeHabit(day.id(), shown.id());
                }
            }
            due.forEach(id -> days.addHabit(day.id(), id));
        }));
        days.markStaleFrom(userId, today.minusDays(1));
        days.stale(userId).forEach(this::redraw);
        if (!LocalDateTime.now(clock).toLocalTime().isBefore(properties.morningTime())) {
            sendIfMissing(userId, today);
        }
    }

    private List<Habit> dueOn(long userId, LocalDate date) {
        return habits.active(userId).stream().filter(h -> h.schedule().isShownOn(date)).toList();
    }

    private void sendIfMissing(long userId, LocalDate today) {
        Day day = days.find(userId, today).orElse(null);
        if (day == null) {
            List<Habit> due = dueOn(userId, today);
            if (due.isEmpty()) {
                return;
            }
            day = days.create(userId, today, due);
        }
        if (day.messageId() != null) {
            return;
        }
        // A crash between these two lines sends the message again: better a rare duplicate than a lost day.
        days.setMessage(day.id(), telegram.send(userId, text(day), buttons(day)));
        days.markFresh(day.id());
        if (!LocalDateTime.now(clock).toLocalTime().isBefore(properties.eveningTime())) {
            days.setNudged(day.id(), day.nudgeMessageId());
        }
    }

    private void redraw(Day day) {
        if (day.messageId() != null && !telegram.edit(day.userId(), day.messageId(), text(day), buttons(day))
                && day.date().equals(LocalDate.now(clock))) {
            // She deleted today's message. She is active right now, so give her a new one.
            days.setMessage(day.id(), null);
            sendIfMissing(day.userId(), day.date());
        }
        if (day.nudgeMessageId() != null) {
            List<List<Button>> open = nudgeButtons(day);
            if (open.isEmpty()) {
                removeNudge(day);
            } else {
                telegram.edit(day.userId(), day.nudgeMessageId(), Texts.EVENING, open);
            }
        }
        days.markFresh(day.id());
    }

    private void close(Day day) {
        if (day.messageId() != null) {
            telegram.edit(day.userId(), day.messageId(), text(day), NO_BUTTONS);
        }
        days.close(day.id());
    }

    private void nudge(Day day) {
        List<List<Button>> open = nudgeButtons(day);
        days.setNudged(day.id(), open.isEmpty() ? null : telegram.send(day.userId(), Texts.EVENING, open));
    }

    private void removeNudge(Day day) {
        if (!telegram.delete(day.userId(), day.nudgeMessageId())) {
            telegram.removeButtons(day.userId(), day.nudgeMessageId());
        }
        days.setNudged(day.id(), null);
    }

    private String text(Day day) {
        String text = Texts.date(day.date());
        if (allDone(day)) {
            return text + "\n\n" + Texts.ALL_DONE;
        }
        return afterMissedDay(day) ? text + "\n\n" + Texts.FRESH_START : text;
    }

    private boolean allDone(Day day) {
        List<Habit> shown = days.habits(day.id());
        return !shown.isEmpty() && shown.stream().allMatch(h -> habits.isChecked(h.id(), day.date()));
    }

    /** True if there were habits the day before and none of them got marked. */
    private boolean afterMissedDay(Day day) {
        LocalDate before = day.date().minusDays(1);
        List<Habit> shown = days.find(day.userId(), before).map(d -> days.habits(d.id())).orElse(List.of());
        return !shown.isEmpty() && shown.stream().noneMatch(h -> habits.isChecked(h.id(), before));
    }

    private List<List<Button>> buttons(Day day) {
        return days.habits(day.id()).stream().map(habit -> button(day, habit)).toList();
    }

    private List<List<Button>> nudgeButtons(Day day) {
        return days.habits(day.id()).stream()
                .filter(habit -> !habits.isChecked(habit.id(), day.date()) && !enoughThisWeek(habit, day.date()))
                .map(habit -> button(day, habit)).toList();
    }

    private List<Button> button(Day day, Habit habit) {
        boolean checked = habits.isChecked(habit.id(), day.date());
        String label = Texts.habitButton(habit.name(), checked, habits.progress(habit.id(), day.date()));
        return List.of(new Button(label,
                CALLBACK_PREFIX + day.id() + ":" + habit.id() + ":" + (checked ? "0" : "1")));
    }

    private boolean enoughThisWeek(Habit habit, LocalDate date) {
        return habit.schedule() instanceof Schedule.TimesPerWeek(int times)
                && habits.countCheckIns(habit.id(), date.with(DayOfWeek.MONDAY), date) >= times;
    }
}
