package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.BotProperties;
import dev.drahan.ponemnozhku.domain.Habit;
import dev.drahan.ponemnozhku.domain.Schedule;
import dev.drahan.ponemnozhku.painting.Assignment;
import dev.drahan.ponemnozhku.painting.Painter;
import dev.drahan.ponemnozhku.painting.Part;
import dev.drahan.ponemnozhku.painting.Picture;
import dev.drahan.ponemnozhku.store.Day;
import dev.drahan.ponemnozhku.store.Days;
import dev.drahan.ponemnozhku.store.Habits;
import dev.drahan.ponemnozhku.telegram.Button;
import dev.drahan.ponemnozhku.telegram.Telegram;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The daily messages and the evening nudge. The database holds the truth and the chat follows it: a change marks days
 * as stale, and a stale day is redrawn until Telegram has accepted it. Text and buttons change at once; the picture
 * takes longer and follows through {@link #nextPicture} and {@link #pictureShown}.
 */
@Component
class DayBoard {

    static final String CALLBACK_PREFIX = "m:";
    private static final List<List<Button>> NO_BUTTONS = List.of();

    private final Days days;
    private final Habits habits;
    private final Telegram telegram;
    private final Painter painter;
    private final TransactionTemplate transaction;
    private final BotProperties properties;
    private final Clock clock;

    DayBoard(Days days, Habits habits, Telegram telegram, Painter painter, TransactionTemplate transaction,
            BotProperties properties, Clock clock) {
        this.days = days;
        this.habits = habits;
        this.telegram = telegram;
        this.painter = painter;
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

    /** Brings today's message in line after a habit was added, changed or archived, and moves it down. */
    void onHabitsChanged(long userId) {
        LocalDate today = LocalDate.now(clock);
        days.find(userId, today).ifPresent(day -> transaction.executeWithoutResult(status -> {
            Map<Long, Set<Part>> shares = days.shares(day.id());
            Set<Long> marked = shares.keySet().stream().filter(id -> habits.isChecked(id, today))
                    .collect(Collectors.toSet());
            Set<Long> active = habits.active(userId).stream().map(Habit::id).collect(Collectors.toSet());
            List<Long> due = dueOn(userId, today).stream().map(Habit::id).toList();
            due.stream().filter(id -> !shares.containsKey(id)).forEach(id -> Assignment.add(shares, id, marked));
            // A marked habit stays for today when its schedule changes, but not when it is archived.
            List.copyOf(shares.keySet()).stream()
                    .filter(id -> !active.contains(id) || !due.contains(id) && !marked.contains(id))
                    .forEach(id -> Assignment.remove(shares, id, marked));
            days.saveShares(day.id(), shares);
        }));
        days.markStaleFrom(userId, today.minusDays(1));
        days.stale(userId).forEach(this::redraw);
        if (days.find(userId, today).filter(day -> day.messageId() != null).isPresent()) {
            showTodayLast(userId);
        } else if (!LocalDateTime.now(clock).toLocalTime().isBefore(properties.morningTime())) {
            sendIfMissing(userId, today);
        }
    }

    /** Moves today's message to the end of the chat, so she doesn't have to scroll up to it. */
    void showTodayLast(long userId) {
        days.find(userId, LocalDate.now(clock)).filter(day -> day.messageId() != null).ifPresent(day -> {
            send(day, true);
            if (!telegram.delete(userId, day.messageId())) {
                telegram.removeButtons(userId, day.messageId());
            }
        });
    }

    /** A picture in the chat that is out of date, with everything needed to replace it. */
    record PictureJob(Day day, Picture picture, String caption, List<List<Button>> buttons) {
    }

    Optional<PictureJob> nextPicture(long userId) {
        return days.open(userId).stream().filter(day -> day.messageId() != null)
                .filter(day -> !picture(day).describe().equals(day.picture()))
                .map(day -> new PictureJob(day, picture(day), text(day), buttons(day))).findFirst();
    }

    /** Call after the picture was replaced. If anything changed in the meantime, the latest state is shown again. */
    void pictureShown(PictureJob job) {
        days.find(job.day().userId(), job.day().id()).ifPresent(day -> {
            if (!job.day().messageId().equals(day.messageId())) {
                return; // Moved down in the meantime, with a picture of its own.
            }
            days.setPicture(day.id(), job.picture().describe());
            if (day.closed()) {
                close(day);
            } else if (!text(day).equals(job.caption()) || !buttons(day).equals(job.buttons())) {
                redraw(day);
            }
        });
    }

    private Picture picture(Day day) {
        Map<Long, Set<Part>> shares = days.shares(day.id());
        if (!shares.isEmpty() && shares.values().stream().allMatch(Set::isEmpty)) {
            shares = Assignment.forDay(day.date(), shares.keySet()); // a day from before there were pictures
            days.saveShares(day.id(), shares);
        }
        Set<Part> painted = EnumSet.noneOf(Part.class);
        shares.forEach((habitId, parts) -> {
            if (habits.isChecked(habitId, day.date())) {
                painted.addAll(parts);
            }
        });
        return new Picture(painted, day.date().isBefore(LocalDate.now(clock)));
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
            day = days.create(userId, today,
                    Assignment.forDay(today, due.stream().map(Habit::id).toList()));
        }
        if (day.messageId() == null) {
            send(day, false);
        }
    }

    private void send(Day day, boolean silent) {
        Picture picture = picture(day);
        byte[] image = painter.paint(day.date(), picture);
        // A crash between these two lines sends the message again: better a rare duplicate than a lost day.
        long messageId = telegram.sendPicture(day.userId(), image, text(day), buttons(day), silent);
        days.setMessage(day.id(), messageId, picture.describe());
        days.markFresh(day.id());
        if (!LocalDateTime.now(clock).toLocalTime().isBefore(properties.eveningTime())) {
            days.setNudged(day.id(), day.nudgeMessageId());
        }
    }

    private void redraw(Day day) {
        // Without a picture this is still a text message; replacing the picture will bring everything up to date.
        if (day.messageId() != null && day.picture() != null
                && !telegram.editCaption(day.userId(), day.messageId(), text(day), buttons(day))
                && day.date().equals(LocalDate.now(clock))) {
            // She deleted today's message. She is active right now, so give her a new one.
            days.setMessage(day.id(), null, null);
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
            Picture picture = picture(day);
            if (picture.describe().equals(day.picture())) {
                telegram.editCaption(day.userId(), day.messageId(), text(day), NO_BUTTONS);
            } else {
                telegram.editPicture(day.userId(), day.messageId(), painter.paint(day.date(), picture), text(day),
                        NO_BUTTONS);
                days.setPicture(day.id(), picture.describe());
            }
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
            return text + "\n\n" + Texts.ALL_DONE
                    + painter.painting(day.date()).map(p -> "\n\n" + Texts.painting(p)).orElse("");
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
