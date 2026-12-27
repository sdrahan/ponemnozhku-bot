package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.domain.GoalPeriod;
import dev.drahan.ponemnozhku.domain.Progress;
import dev.drahan.ponemnozhku.domain.Schedule;
import dev.drahan.ponemnozhku.painting.Painting;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Everything the bot says. Warm, short, on «ты», and it never scolds. */
final class Texts {

    static final String HELLO = """
            Привет! Я «Понемножку».

            Каждое утро буду присылать твои привычки на день. Сделала — нажми на кнопку.

            Добавить привычку: /add
            Посмотреть и поменять: /habits""";
    static final String HINT = "Добавить привычку: /add\nПосмотреть и поменять: /habits";
    static final String EVENING = "Что сегодня получилось? Понемножку тоже считается.";
    static final String ALL_DONE = "Всё на сегодня. Красиво вышло.";
    static final String FRESH_START = "Новый день, чистый лист.";

    static final String ASK_NAME = "Как назовём привычку?";
    static final String ASK_NEW_NAME = "Какое будет новое название?";
    static final String NAME_TOO_LONG = "Давай покороче, до 30 символов: так название поместится на кнопку.";
    static final String ASK_SCHEDULE = "Когда показывать «%s»?";
    static final String ASK_WEEKDAYS = "Выбери дни для «%s»:";
    static final String ASK_TIMES = "Сколько раз в неделю?";
    static final String ASK_NUMBER = "Напиши число от 1 до 1000, например 250.";
    static final String ENOUGH_HABITS = "У тебя уже шесть привычек, этого вполне хватит. "
            + "Чтобы добавить новую, можно убрать одну в архив: /habits";
    static final String RENAMED = "Готово! Теперь это «%s».";
    static final String CANCELLED = "Хорошо, оставим как есть.";
    static final String NO_HABITS = "Пока здесь пусто. Добавить первую привычку: /add";
    static final String HABITS = "Твои привычки:";
    static final String ASK_ARCHIVE = "Убрать «%s» в архив? Все отметки сохранятся.";
    static final String ARCHIVED = "«%s» теперь в архиве. Все отметки сохранились.";

    private static final Locale RU = Locale.of("ru");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM", RU);
    private static final DateTimeFormatter DAY_AND_MONTH = DateTimeFormatter.ofPattern("d MMMM", RU);

    private Texts() {
    }

    static String date(LocalDate day) {
        return capitalize(DATE.format(day));
    }

    static String painting(Painting painting) {
        return "%s, «%s», %s".formatted(painting.artist(), painting.title(), painting.year());
    }

    static String habitButton(String name, boolean checked, Progress progress) {
        return (checked ? "✓ " : "") + name + " · " + progress;
    }

    static String weekday(DayOfWeek day) {
        return day.getDisplayName(TextStyle.SHORT, RU);
    }

    static String schedule(Schedule schedule) {
        return switch (schedule) {
            case Schedule.Daily() -> "каждый день";
            case Schedule.TimesPerWeek(int times) -> count(times, "раз", "раза", "раз") + " в неделю";
            case Schedule.OnDays(var days) when days.equals(Schedule.WORKDAYS) -> "по будням";
            case Schedule.OnDays(var days) when days.equals(Schedule.WEEKEND) -> "по выходным";
            case Schedule.OnDays(var days) -> new TreeSet<>(days).stream().map(Texts::weekday)
                    .collect(Collectors.joining(", "));
        };
    }

    /** For example: «В 2027 году 261 будний день. Сколько раз хочешь?» */
    static String askTarget(Schedule schedule, GoalPeriod period, int possible, int done) {
        String when = (period.isWholeYear() ? "в %d году" : "до конца %d года").formatted(period.year());
        String amount = switch (schedule) {
            case Schedule.Daily() -> capitalize(when) + " " + count(possible, "день", "дня", "дней");
            case Schedule.TimesPerWeek t -> capitalize(schedule(t)) + " — это примерно "
                    + count(possible, "раз", "раза", "раз") + " " + when;
            case Schedule.OnDays(var days) when days.equals(Schedule.WORKDAYS) ->
                    capitalize(when) + " " + count(possible, "будний день", "будних дня", "будних дней");
            case Schedule.OnDays(var days) when days.equals(Schedule.WEEKEND) ->
                    capitalize(when) + " " + count(possible, "выходной день", "выходных дня", "выходных дней");
            case Schedule.OnDays o -> capitalize(when) + " " + count(possible, "такой день", "таких дня", "таких дней")
                    + " (" + schedule(o) + ")";
        };
        return done == 0 ? amount + ". Сколько раз хочешь?"
                : amount + ", и %s уже есть. Сколько хочешь всего за год?".formatted(count(done, "раз", "раза", "раз"));
    }

    static String saved(String name, Schedule schedule, int target, int year) {
        return "Готово! «%s»: %s, цель на %d год — %s.".formatted(name, schedule(schedule), year,
                count(target, "раз", "раза", "раз"));
    }

    /** For example: «Появится в понедельник, 28 декабря.» */
    static String appearsOn(LocalDate day) {
        String weekday = switch (day.getDayOfWeek()) {
            case MONDAY -> "в понедельник";
            case TUESDAY -> "во вторник";
            case WEDNESDAY -> "в среду";
            case THURSDAY -> "в четверг";
            case FRIDAY -> "в пятницу";
            case SATURDAY -> "в субботу";
            case SUNDAY -> "в воскресенье";
        };
        return "Появится %s, %s.".formatted(weekday, DAY_AND_MONTH.format(day));
    }

    static String habitLine(String name, Schedule schedule, Progress progress) {
        return "%s: %s, %s".formatted(name, schedule(schedule), progress);
    }

    static String count(int n, String one, String few, String many) {
        int tens = n % 100;
        int units = n % 10;
        String word = tens >= 11 && tens <= 14 ? many : units == 1 ? one : units >= 2 && units <= 4 ? few : many;
        return n + " " + word;
    }

    private static String capitalize(String text) {
        return text.substring(0, 1).toUpperCase(RU) + text.substring(1);
    }
}
