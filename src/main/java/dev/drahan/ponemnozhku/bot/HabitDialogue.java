package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.bot.Dialog.Step;
import dev.drahan.ponemnozhku.domain.GoalPeriod;
import dev.drahan.ponemnozhku.domain.Habit;
import dev.drahan.ponemnozhku.domain.Schedule;
import dev.drahan.ponemnozhku.store.Habits;
import dev.drahan.ponemnozhku.store.Users;
import dev.drahan.ponemnozhku.telegram.Button;
import dev.drahan.ponemnozhku.telegram.Telegram;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Adding, changing and archiving habits. */
@Component
class HabitDialogue {

    static final String DIALOG_PREFIX = "d:";
    static final String HABITS_PREFIX = "h:";
    static final int MAX_HABITS = 6;
    private static final int MAX_NAME_LENGTH = 30;
    private static final int MAX_TARGET = 1000;
    private static final Button CANCEL = new Button("Отмена", DIALOG_PREFIX + "cancel");
    private static final Button CLOSE = new Button("Закрыть", HABITS_PREFIX + "close");
    private static final Button BACK = new Button("← Назад", HABITS_PREFIX + "list");

    private final JsonMapper json = JsonMapper.builder().build();
    private final Users users;
    private final Habits habits;
    private final DayBoard board;
    private final Telegram telegram;
    private final Clock clock;

    HabitDialogue(Users users, Habits habits, DayBoard board, Telegram telegram, Clock clock) {
        this.users = users;
        this.habits = habits;
        this.board = board;
        this.telegram = telegram;
        this.clock = clock;
    }

    void startAdding(long userId) {
        if (habits.active(userId).size() >= MAX_HABITS) {
            telegram.send(userId, Texts.ENOUGH_HABITS, List.of());
            return;
        }
        ask(userId, Dialog.adding(), "", null);
    }

    void showHabits(long userId, Long editMessageId) {
        List<Habit> active = habits.active(userId);
        if (active.isEmpty()) {
            show(userId, Texts.NO_HABITS, List.of(), editMessageId);
            return;
        }
        LocalDate today = today();
        String lines = active.stream()
                .map(h -> Texts.habitLine(h.name(), h.schedule(), habits.progress(h.id(), today)))
                .collect(Collectors.joining("\n"));
        List<List<Button>> buttons = new ArrayList<>();
        active.forEach(h -> buttons.add(List.of(new Button(h.name(), HABITS_PREFIX + "card:" + h.id()))));
        buttons.add(List.of(CLOSE));
        show(userId, Texts.HABITS + "\n\n" + lines, buttons, editMessageId);
    }

    /** Drops an unfinished dialogue. Returns false if there was none. */
    boolean cancel(long userId) {
        Optional<Dialog> dialog = current(userId);
        dialog.map(Dialog::promptId).ifPresent(id -> telegram.removeButtons(userId, id));
        users.clearDialog(userId);
        return dialog.isPresent();
    }

    /** Returns false if no dialogue is waiting for an answer. */
    boolean onText(long userId, String text) {
        Dialog dialog = current(userId).orElse(null);
        if (dialog == null) {
            return false;
        }
        telegram.removeButtons(userId, dialog.promptId());
        switch (dialog.step()) {
            case NAME -> onName(userId, dialog, text.strip().replaceAll("\\s+", " "));
            case TARGET -> {
                Integer target = parseTarget(text);
                if (target == null) {
                    ask(userId, dialog, Texts.ASK_NUMBER + "\n\n", null);
                } else {
                    finish(userId, dialog, target, null);
                }
            }
            default -> ask(userId, dialog, "", null);
        }
        return true;
    }

    private void onName(long userId, Dialog dialog, String name) {
        if (name.isEmpty()) {
            ask(userId, dialog, "", null);
        } else if (name.length() > MAX_NAME_LENGTH) {
            ask(userId, dialog, Texts.NAME_TOO_LONG + "\n\n", null);
        } else if (dialog.isAdding()) {
            ask(userId, dialog.named(name).at(Step.SCHEDULE), "", null);
        } else {
            habits.findActive(userId, dialog.habitId()).ifPresent(h -> habits.rename(h.id(), name));
            users.clearDialog(userId);
            telegram.send(userId, Texts.RENAMED.formatted(name), List.of());
            board.onHabitsChanged(userId);
        }
    }

    void onDialogButton(long userId, long messageId, String data) {
        Dialog dialog = current(userId).orElse(null);
        if (dialog == null || dialog.promptId() == null || dialog.promptId() != messageId) {
            telegram.removeButtons(userId, messageId);
            return;
        }
        String[] parts = data.split(":");
        switch (parts[1]) {
            case "cancel" -> {
                users.clearDialog(userId);
                telegram.edit(userId, messageId, Texts.CANCELLED, List.of());
                board.showTodayLast(userId);
            }
            case "pick" -> ask(userId, dialog.scheduled(Schedule.decode(data.substring("d:pick:".length()))), "",
                    messageId);
            case "days" -> ask(userId, dialog.at(Step.WEEKDAYS), "", messageId);
            case "times" -> ask(userId, dialog.at(Step.TIMES), "", messageId);
            case "day" -> {
                var chosen = new TreeSet<>(dialog.weekdays());
                int day = Integer.parseInt(parts[2]);
                if (parts[3].equals("1")) {
                    chosen.add(day);
                } else {
                    chosen.remove(day);
                }
                ask(userId, dialog.withWeekdays(List.copyOf(chosen)), "", messageId);
            }
            case "target" -> finish(userId, dialog, Integer.parseInt(parts[2]), messageId);
            default -> { }
        }
    }

    void onHabitsButton(long userId, long messageId, String data) {
        if (data.equals(CLOSE.callbackData())) {
            if (!telegram.delete(userId, messageId)) {
                telegram.removeButtons(userId, messageId);
            }
            board.showTodayLast(userId);
            return;
        }
        String[] parts = data.split(":");
        Habit habit = parts.length < 3 ? null
                : habits.findActive(userId, Long.parseLong(parts[2])).orElse(null);
        if (habit == null) {
            showHabits(userId, messageId);
            return;
        }
        switch (parts[1]) {
            case "card" -> showCard(userId, habit, messageId);
            case "name" -> change(userId, habit, Step.NAME, messageId);
            case "schedule" -> change(userId, habit, Step.SCHEDULE, messageId);
            case "target" -> change(userId, habit, Step.TARGET, messageId);
            case "archive" -> telegram.edit(userId, messageId, Texts.ASK_ARCHIVE.formatted(habit.name()), List.of(
                    List.of(new Button("В архив", HABITS_PREFIX + "confirm:" + habit.id())),
                    List.of(new Button("← Назад", HABITS_PREFIX + "card:" + habit.id()))));
            case "confirm" -> {
                habits.archive(habit.id(), today());
                telegram.edit(userId, messageId, Texts.ARCHIVED.formatted(habit.name()), List.of());
                board.onHabitsChanged(userId);
            }
            default -> { }
        }
    }

    private void showCard(long userId, Habit habit, long messageId) {
        String id = ":" + habit.id();
        telegram.edit(userId, messageId,
                Texts.habitLine(habit.name(), habit.schedule(), habits.progress(habit.id(), today())), List.of(
                        List.of(new Button("Название", HABITS_PREFIX + "name" + id),
                                new Button("Расписание", HABITS_PREFIX + "schedule" + id)),
                        List.of(new Button("Цель", HABITS_PREFIX + "target" + id),
                                new Button("В архив", HABITS_PREFIX + "archive" + id)),
                        List.of(BACK)));
    }

    private void change(long userId, Habit habit, Step step, long messageId) {
        current(userId).map(Dialog::promptId).filter(id -> id != messageId)
                .ifPresent(id -> telegram.removeButtons(userId, id));
        ask(userId, Dialog.changing(habit.id(), habit.name(), habit.schedule(), step), "", messageId);
    }

    /** Asks the question of the current step, in place after a tap and in a new message after a text. */
    private void ask(long userId, Dialog dialog, String prefix, Long editMessageId) {
        String question = switch (dialog.step()) {
            case NAME -> dialog.isAdding() ? Texts.ASK_NAME : Texts.ASK_NEW_NAME;
            case SCHEDULE -> Texts.ASK_SCHEDULE.formatted(dialog.name());
            case WEEKDAYS -> Texts.ASK_WEEKDAYS.formatted(dialog.name());
            case TIMES -> Texts.ASK_TIMES;
            case TARGET -> askTarget(dialog);
        };
        long messageId = show(userId, prefix + question, buttons(dialog), editMessageId);
        users.saveDialog(userId, json.writeValueAsString(dialog.askedIn(messageId)));
    }

    private List<List<Button>> buttons(Dialog dialog) {
        List<List<Button>> rows = new ArrayList<>();
        switch (dialog.step()) {
            case NAME -> { }
            case SCHEDULE -> {
                rows.add(List.of(pick("Каждый день", new Schedule.Daily())));
                rows.add(List.of(pick("По будням", new Schedule.OnDays(Schedule.WORKDAYS))));
                rows.add(List.of(new Button("Выбрать дни", DIALOG_PREFIX + "days")));
                rows.add(List.of(new Button("Несколько раз в неделю", DIALOG_PREFIX + "times")));
            }
            case WEEKDAYS -> {
                List<Button> days = Arrays.stream(DayOfWeek.values()).map(day -> {
                    boolean on = dialog.weekdays().contains(day.getValue());
                    return new Button((on ? "✓ " : "") + Texts.weekday(day),
                            DIALOG_PREFIX + "day:" + day.getValue() + ":" + (on ? "0" : "1"));
                }).toList();
                rows.add(days.subList(0, 4));
                rows.add(days.subList(4, 7));
                if (!dialog.weekdays().isEmpty()) {
                    rows.add(List.of(pick("Готово", new Schedule.OnDays(dialog.weekdays().stream()
                            .map(DayOfWeek::of).collect(Collectors.toSet())))));
                }
            }
            case TIMES -> {
                List<Button> times = IntStream.rangeClosed(1, 6)
                        .mapToObj(n -> pick(String.valueOf(n), new Schedule.TimesPerWeek(n))).toList();
                rows.add(times.subList(0, 3));
                rows.add(times.subList(3, 6));
            }
            case TARGET -> rows.add(targetButtons(dialog));
        }
        rows.add(List.of(CANCEL));
        return rows;
    }

    private static Button pick(String text, Schedule schedule) {
        return new Button(text, DIALOG_PREFIX + "pick:" + schedule.encode());
    }

    private String askTarget(Dialog dialog) {
        Counts counts = counts(dialog);
        return Texts.askTarget(Schedule.decode(dialog.schedule()), counts.period(), counts.possible(), counts.done());
    }

    private List<Button> targetButtons(Dialog dialog) {
        Counts counts = counts(dialog);
        int suggested = counts.done() + GoalPeriod.suggestTarget(counts.possible());
        List<Button> buttons = new ArrayList<>(List.of(target(String.valueOf(suggested), suggested)));
        if (!dialog.isAdding()) {
            int present = habits.target(dialog.habitId(), counts.period().year());
            if (present != suggested) {
                buttons.add(target("Оставить " + present, present));
            }
        }
        return buttons;
    }

    private static Button target(String text, int target) {
        return new Button(text, DIALOG_PREFIX + "target:" + target);
    }

    /** What is already done this year and what still fits. A day that is marked already is not counted twice. */
    private Counts counts(Dialog dialog) {
        LocalDate today = today();
        GoalPeriod period = GoalPeriod.startingFrom(today);
        Schedule schedule = Schedule.decode(dialog.schedule());
        if (dialog.isAdding() || period.year() != today.getYear()) {
            return new Counts(period, 0, schedule.possibleCheckIns(period.from(), period.to()));
        }
        int done = habits.countCheckIns(dialog.habitId(), today.withDayOfYear(1), today);
        LocalDate from = habits.isChecked(dialog.habitId(), today) ? today.plusDays(1) : today;
        return new Counts(period, done, schedule.possibleCheckIns(from, period.to()));
    }

    private record Counts(GoalPeriod period, int done, int possible) {
    }

    private void finish(long userId, Dialog dialog, int target, Long editMessageId) {
        LocalDate today = today();
        int year = GoalPeriod.startingFrom(today).year();
        Schedule schedule = Schedule.decode(dialog.schedule());
        String name = dialog.name();
        if (dialog.isAdding()) {
            habits.create(userId, name, schedule, today, year, target);
        } else {
            habits.findActive(userId, dialog.habitId()).ifPresent(h -> {
                habits.changeSchedule(h.id(), schedule);
                habits.setTarget(h.id(), year, target);
            });
        }
        users.clearDialog(userId);
        String saved = Texts.saved(name, schedule, target, year);
        if (!schedule.isShownOn(today)) {
            LocalDate next = today.datesUntil(today.plusWeeks(2)).filter(schedule::isShownOn).findFirst().orElseThrow();
            saved += " " + Texts.appearsOn(next);
        }
        show(userId, saved, List.of(), editMessageId);
        board.onHabitsChanged(userId);
    }

    private long show(long userId, String text, List<List<Button>> buttons, Long editMessageId) {
        if (editMessageId != null && telegram.edit(userId, editMessageId, text, buttons)) {
            return editMessageId;
        }
        return telegram.send(userId, text, buttons);
    }

    private static Integer parseTarget(String text) {
        String digits = text.strip();
        if (!digits.matches("\\d{1,4}")) {
            return null;
        }
        int target = Integer.parseInt(digits);
        return target >= 1 && target <= MAX_TARGET ? target : null;
    }

    private Optional<Dialog> current(long userId) {
        return users.dialog(userId).map(text -> json.readValue(text, Dialog.class));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
