package dev.drahan.ponemnozhku.bot;

import static org.assertj.core.api.Assertions.assertThat;

import dev.drahan.ponemnozhku.TestcontainersConfiguration;
import dev.drahan.ponemnozhku.bot.FakeTelegram.Sent;
import dev.drahan.ponemnozhku.domain.Schedule;
import dev.drahan.ponemnozhku.painting.Painter;
import dev.drahan.ponemnozhku.painting.Painting;
import dev.drahan.ponemnozhku.painting.Picture;
import dev.drahan.ponemnozhku.store.Habits;
import dev.drahan.ponemnozhku.store.Users;
import dev.drahan.ponemnozhku.telegram.TelegramException;
import dev.drahan.ponemnozhku.telegram.Update;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Plays whole days through the bot, against a real MySQL and an in-memory chat. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, BotTest.Fakes.class})
class BotTest {

    private static final long ALYA = 1;
    private static final long SERHII = 2;
    private static final Schedule DAILY = new Schedule.Daily();

    @Autowired Bot bot;
    @Autowired Habits habits;
    @Autowired Users users;
    @Autowired JdbcClient jdbc;
    @Autowired FakeTelegram telegram;
    @Autowired TestClock clock;

    @BeforeEach
    void cleanUp() {
        for (String table : List.of("day_habit", "day_message", "check_in", "habit_goal", "habit", "app_user")) {
            jdbc.sql("DELETE FROM " + table).update();
        }
        telegram.reset();
        users.ensure(ALYA);
    }

    // --- The daily message ---

    @Test
    void sendsTheMorningMessageOnceAndNotBeforeEight() {
        habit("Английский", new Schedule.OnDays(Schedule.WORKDAYS), 250);
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T07:59");
        assertThat(chat()).isEmpty();

        tickAt("2027-01-25T08:00");
        tickAt("2027-01-25T08:01");
        assertThat(chat()).singleElement().satisfies(m -> {
            assertThat(m.text()).isEqualTo("Понедельник, 25 января");
            assertThat(m.labels()).containsExactly("Английский · 0/250 (0%)", "Дыхание · 0/365 (0%)");
        });
    }

    @Test
    void catchesUpAfterDowntime() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T13:37");
        assertThat(chat()).hasSize(1);
    }

    @Test
    void sendsNothingWhenNoHabitIsDue() {
        habit("Английский", new Schedule.OnDays(Schedule.WORKDAYS), 250);
        tickAt("2027-01-23T09:00"); // Saturday
        assertThat(chat()).isEmpty();
    }

    @Test
    void retriesTheMorningMessageUntilTelegramIsBack() {
        habit("Дыхание", DAILY, 365);
        telegram.offline = true;
        tickAt("2027-01-25T08:00");
        telegram.offline = false;
        tickAt("2027-01-25T08:01");
        assertThat(chat()).hasSize(1);
    }

    @Test
    void namesThePaintingOnlyWhenTheDayIsDone() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-02-01T08:00");
        assertThat(last().text()).doesNotContain("Хомер");
        tap(last(), "Дыхание");
        assertThat(last().text()).endsWith("Красиво вышло.\n\nУинслоу Хомер, «Буря уходит», 1894");
        tap(last(), "Дыхание");
        assertThat(last().text()).doesNotContain("Хомер");
    }

    @Test
    void marksAndUnmarksInTheSameMessage() {
        habit("Английский", DAILY, 250);
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");

        tap(last(), "Английский");
        assertThat(last().labels()).containsExactly("✓ Английский · 1/250 (1%)", "Дыхание · 0/365 (0%)");
        tap(last(), "Дыхание");
        assertThat(last().text()).endsWith("Всё на сегодня. Красиво вышло.");
        tap(last(), "Английский");
        assertThat(last().labels()).containsExactly("Английский · 0/250 (0%)", "✓ Дыхание · 1/365 (1%)");
        assertThat(last().text()).isEqualTo("Понедельник, 25 января");
        assertThat(telegram.sentCount).isEqualTo(1);
    }

    @Test
    void repeatedTapOnTheSameButtonChangesNothing() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        Sent asSeen = last();
        tap(asSeen, "Дыхание");
        tap(asSeen, "Дыхание");
        assertThat(last().labels()).containsExactly("✓ Дыхание · 1/365 (1%)");
    }

    @Test
    void keepsATapThatTelegramCouldNotShowYet() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        Sent message = last();
        telegram.offline = true;
        try {
            tap(message, "Дыхание");
        } catch (TelegramException expected) {
            // BotRunner logs this
        }
        telegram.offline = false;
        assertThat(last().labels()).containsExactly("Дыхание · 0/365 (0%)");
        tickAt("2027-01-25T08:05");
        assertThat(last().labels()).containsExactly("✓ Дыхание · 1/365 (1%)");
    }

    @Test
    void yesterdayCountsForItsOwnDateAndUpdatesToday() {
        long id = habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        tickAt("2027-01-26T08:00");
        assertThat(last().text()).endsWith("Новый день, чистый лист.");

        tap(chat().getFirst(), "Дыхание");
        assertThat(habits.isChecked(id, LocalDate.of(2027, 1, 25))).isTrue();
        assertThat(habits.isChecked(id, LocalDate.of(2027, 1, 26))).isFalse();
        assertThat(chat().getFirst().labels()).containsExactly("✓ Дыхание · 1/365 (1%)");
        assertThat(last().labels()).containsExactly("Дыхание · 1/365 (1%)");
        assertThat(last().text()).isEqualTo("Вторник, 26 января");
    }

    @Test
    void removesOldButtonsWithTheNextMorningNotAtMidnight() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        Sent monday = last();
        tickAt("2027-01-26T08:00");
        tickAt("2027-01-27T00:30");
        assertThat(chat().getFirst().labels()).isNotEmpty();
        tickAt("2027-01-27T08:00");
        assertThat(chat()).extracting(m -> m.labels().size()).containsExactly(0, 1, 1);

        tap(monday, "Дыхание"); // a tap that was already on its way
        assertThat(jdbc.sql("SELECT COUNT(*) FROM check_in").query(Integer.class).single()).isZero();
    }

    @Test
    void startsFromZeroInTheNewYearWithTheSameTarget() {
        long id = habit("Дыхание", DAILY, 300);
        habits.check(id, LocalDate.of(2027, 5, 1));
        tickAt("2027-12-31T08:00");
        tap(last(), "Дыхание");
        assertThat(last().labels()).containsExactly("✓ Дыхание · 2/300 (1%)");
        tickAt("2028-01-01T08:00");
        assertThat(last().labels()).containsExactly("Дыхание · 0/300 (0%)");
        assertThat(chat().getFirst().labels()).containsExactly("✓ Дыхание · 2/300 (1%)");
    }

    @Test
    void usesBerlinTimeOnBothSidesOfTheClockChange() {
        habit("Дыхание", DAILY, 365);
        clock.instant = Instant.parse("2027-01-25T06:59:00Z");
        bot.tick();
        assertThat(chat()).isEmpty();
        clock.instant = Instant.parse("2027-01-25T07:00:00Z");
        bot.tick();
        assertThat(chat()).hasSize(1);
        clock.instant = Instant.parse("2027-07-01T06:00:00Z");
        bot.tick();
        assertThat(chat()).hasSize(2);
    }

    // --- The evening nudge ---

    @Test
    void nudgesOnceAboutOpenHabitsAndTidiesUpWhenDone() {
        habit("Английский", DAILY, 250);
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        tap(last(), "Английский");
        tickAt("2027-01-25T20:30");
        tickAt("2027-01-25T20:31");
        assertThat(chat()).hasSize(2);
        assertThat(last().text()).isEqualTo("Что сегодня получилось? Понемножку тоже считается.");
        assertThat(last().labels()).containsExactly("Дыхание · 0/365 (0%)");

        tap(last(), "Дыхание");
        assertThat(chat()).singleElement().satisfies(m -> assertThat(m.text()).endsWith("Красиво вышло."));
        tickAt("2027-01-25T21:00");
        assertThat(chat()).hasSize(1);
    }

    @Test
    void doesNotNudgeWhenEverythingIsDone() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        tap(last(), "Дыхание");
        tickAt("2027-01-25T20:30");
        assertThat(chat()).hasSize(1);
    }

    @Test
    void removesTheNudgeNextMorning() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        tickAt("2027-01-25T20:30");
        tickAt("2027-01-26T08:00");
        assertThat(chat()).extracting(Sent::text)
                .containsExactly("Понедельник, 25 января", "Вторник, 26 января\n\nНовый день, чистый лист.");
    }

    @Test
    void nudgeLeavesWeeklyHabitsAloneUntilMondayOnceTheyAreMet() {
        long id = habit("Тренировка", new Schedule.TimesPerWeek(2), 100);
        habits.check(id, LocalDate.of(2027, 1, 25));
        habits.check(id, LocalDate.of(2027, 1, 26));
        tickAt("2027-01-31T08:00"); // Sunday
        tickAt("2027-01-31T20:30");
        assertThat(chat()).hasSize(1);
        tickAt("2027-02-01T08:00");
        tickAt("2027-02-01T20:30");
        assertThat(last().labels()).containsExactly("Тренировка · 2/100 (2%)");
    }

    // --- The picture ---

    @Test
    void startsAsASketchAndIsPaintedAsHabitsAreMarked() {
        habit("Английский", DAILY, 250);
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        assertThat(last().picture()).isEmpty();
        tap(last(), "Английский");
        assertThat(parts(last())).hasSize(3);
        tap(last(), "Дыхание");
        assertThat(parts(last())).hasSize(6);
        tap(last(), "Английский");
        assertThat(parts(last())).hasSize(3);
        assertThat(telegram.sentCount).isEqualTo(1);
    }

    @Test
    void finishesTheDayInPaleColoursAndRepaintsWhatIsFilledInLater() {
        habit("Английский", DAILY, 250);
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        tap(last(), "Дыхание");
        assertThat(last().picture()).doesNotContain("pale");
        tickAt("2027-01-26T00:01");
        assertThat(last().picture()).endsWith("+pale");
        tap(last(), "Английский");
        assertThat(parts(last())).hasSize(6);
        assertThat(last().picture()).doesNotContain("pale");
    }

    @Test
    void finishesAPictureEvenAfterDaysOfDowntime() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        tickAt("2027-01-29T09:00");
        assertThat(chat().getFirst().picture()).isEqualTo("+pale");
        assertThat(chat().getFirst().labels()).isEmpty();
    }

    @Test
    void showsTheLatestStateWhenSheTapsDuringTheUpload() {
        habit("Английский", DAILY, 250);
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        Sent message = last();
        telegram.duringUpload = () -> tap(message, "Дыхание");
        tap(message, "Английский");
        assertThat(last().labels()).containsExactly("✓ Английский · 1/250 (1%)", "✓ Дыхание · 1/365 (1%)");
        assertThat(last().text()).endsWith("Красиво вышло.");
        assertThat(parts(last())).hasSize(6);
    }

    @Test
    void sharesThePictureWithAHabitAddedDuringTheDay() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        say("/add");
        say("Бег");
        tap(last(), "Каждый день");
        say("300");
        tap(last(), "Бег");
        assertThat(parts(last())).hasSize(1);
        tap(last(), "Дыхание");
        assertThat(parts(last())).hasSize(6);
    }

    @Test
    void addsAPictureToAMessageFromBeforeThereWerePictures() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        telegram.stripPicture(last().id());
        jdbc.sql("UPDATE day_message SET picture = NULL").update();
        jdbc.sql("UPDATE day_habit SET parts = NULL").update();
        tap(last(), "Дыхание");
        assertThat(parts(last())).hasSize(6);
        assertThat(last().labels()).containsExactly("✓ Дыхание · 1/365 (1%)");
        assertThat(telegram.sentCount).isEqualTo(1);
    }

    // --- Managing habits ---

    @Test
    void addsAHabitInDecemberForNextYearAndShowsItToday() {
        clock.set("2026-12-27T14:00");
        say("/add");
        assertThat(last().text()).isEqualTo("Как назовём привычку?");
        say("Английский");
        tap(last(), "По будням");
        assertThat(last().text()).isEqualTo("В 2027 году 261 будний день. Сколько раз хочешь?");
        tap(last(), "250");
        assertThat(last().text()).isEqualTo("Готово! «Английский»: по будням, цель на 2027 год — 250 раз."
                + " Появится в понедельник, 28 декабря.");
        assertThat(habits.active(ALYA)).hasSize(1); // Sunday: saved, but nothing to show

        say("/add");
        say("Дыхание");
        tap(last(), "Каждый день");
        say("365");
        assertThat(last().text()).isEqualTo("Воскресенье, 27 декабря");
        tap(last(), "Дыхание");
        assertThat(last().labels()).containsExactly("✓ Дыхание · 1/365 (1%)");
        tickAt("2027-01-01T08:00");
        assertThat(last().labels()).containsExactly("Английский · 0/250 (0%)", "Дыхание · 0/365 (0%)");
    }

    @Test
    void offersOnlyTheDaysThatAreLeftInTheMiddleOfTheYear() {
        clock.set("2027-07-01T07:00");
        say("/add");
        say("Прогулка");
        tap(last(), "Выбрать дни");
        tap(last(), "сб");
        tap(last(), "вс");
        tap(last(), "Готово");
        assertThat(last().text()).isEqualTo("До конца 2027 года 52 выходных дня. Сколько раз хочешь?");
        assertThat(last().labels()).containsExactly("50", "Отмена");
    }

    @Test
    void addsNewHabitsToTheMessageThatIsAlreadyThere() {
        habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        say("/add");
        say("Тренировка");
        tap(last(), "Несколько раз");
        tap(last(), "3");
        assertThat(last().text()).startsWith("3 раза в неделю — это примерно");
        say("150");
        assertThat(last().labels()).containsExactly("Дыхание · 0/365 (0%)", "Тренировка · 0/150 (0%)");
        assertThat(chat()).extracting(Sent::text).containsOnlyOnce("Понедельник, 25 января");
    }

    @Test
    void asksAgainWhenAnAnswerDoesNotFit() {
        clock.set("2027-01-01T07:00");
        say("/add");
        say("Очень длинное название, которое не поместится");
        assertThat(last().text()).startsWith("Давай покороче");
        say("Чтение");
        tap(last(), "Каждый день");
        say("много");
        assertThat(last().text()).startsWith("Напиши число");
        say("0");
        assertThat(last().text()).startsWith("Напиши число");
        say("300");
        assertThat(last().text()).startsWith("Готово!");
    }

    @Test
    void stopsAtSixHabitsUntilOneIsArchived() {
        clock.set("2027-01-01T07:00");
        for (int i = 1; i <= 6; i++) {
            habit("Привычка " + i, DAILY, 300);
        }
        say("/add");
        assertThat(last().text()).startsWith("У тебя уже шесть привычек");
        say("/habits");
        tap(last(), "Привычка 1");
        tap(last(), "В архив");
        tap(last(), "В архив");
        say("/add");
        assertThat(last().text()).isEqualTo("Как назовём привычку?");
    }

    @Test
    void changesAHabitAndCountsWhatIsAlreadyDone() {
        long id = habit("Бег", DAILY, 300);
        habits.check(id, LocalDate.of(2027, 1, 24));
        tickAt("2027-01-25T08:00");
        tap(last(), "Бег");
        say("/habits");
        assertThat(last().text()).isEqualTo("Твои привычки:\n\nБег: каждый день, 2/300 (1%)");
        tap(last(), "Бег");
        tap(last(), "Название");
        say("Йога");
        assertThat(last().labels()).containsExactly("✓ Йога · 2/300 (1%)");
        say("/habits");
        tap(last(), "Йога");
        tap(last(), "Расписание");
        tap(last(), "По будням");
        assertThat(last().text()).isEqualTo(
                "До конца 2027 года 244 будних дня, и 2 раза уже есть. Сколько хочешь всего за год?");
        assertThat(last().labels()).containsExactly("237", "Оставить 300", "Отмена");
        tap(last(), "237");
        assertThat(last().labels()).containsExactly("✓ Йога · 2/237 (1%)");
    }

    @Test
    void movesTodaysMessageDownWhenSheLeavesTheSettings() {
        habit("Бег", DAILY, 300);
        tickAt("2027-01-25T08:00");
        tap(last(), "Бег");
        for (Runnable visit : List.<Runnable>of(
                () -> {
                    say("/habits");
                    tap(last(), "Закрыть");
                },
                () -> {
                    say("/add");
                    tap(last(), "Отмена");
                },
                () -> {
                    say("/add");
                    say("/cancel");
                })) {
            visit.run();
            assertThat(last().text()).startsWith("Понедельник, 25 января");
            assertThat(last().labels()).containsExactly("✓ Бег · 1/300 (1%)");
            assertThat(parts(last())).hasSize(6);
            assertThat(chat()).filteredOn(m -> m.text().startsWith("Понедельник")).hasSize(1);
        }
        tap(last(), "Бег");
        assertThat(last().labels()).containsExactly("Бег · 0/300 (0%)");
    }

    @Test
    void closesTheHabitListWithoutChangingAnything() {
        clock.set("2027-01-01T07:00");
        habit("Бег", DAILY, 300);
        say("/habits");
        assertThat(last().labels()).containsExactly("Бег", "Закрыть");
        tap(last(), "Бег");
        tap(last(), "Назад");
        tap(last(), "Закрыть");
        assertThat(chat()).isEmpty();
        assertThat(habits.active(ALYA)).hasSize(1);
    }

    @Test
    void archivingKeepsTheHistory() {
        long id = habit("Бег", DAILY, 300);
        habit("Дыхание", DAILY, 365);
        habits.check(id, LocalDate.of(2027, 1, 24));
        tickAt("2027-01-25T08:00");
        tap(last(), "Бег");
        say("/habits");
        tap(last(), "Бег");
        tap(last(), "В архив");
        tap(last(), "В архив");
        assertThat(last().labels()).containsExactly("Дыхание · 0/365 (0%)");
        assertThat(parts(last())).isEmpty();
        assertThat(habits.isChecked(id, LocalDate.of(2027, 1, 24))).isTrue();
        assertThat(habits.isChecked(id, LocalDate.of(2027, 1, 25))).isTrue();
    }

    @Test
    void cancelLeavesNothingBehind() {
        clock.set("2027-01-01T07:00");
        say("/add");
        Sent question = last();
        say("/cancel");
        assertThat(last().text()).isEqualTo("Хорошо, оставим как есть.");
        assertThat(chat().getFirst().id()).isEqualTo(question.id());
        assertThat(chat().getFirst().labels()).isEmpty();
        say("Чтение");
        assertThat(last().text()).contains("/add");
        assertThat(habits.active(ALYA)).isEmpty();
    }

    // --- Access ---

    @Test
    void ignoresStrangers() {
        clock.set("2027-01-25T09:00");
        bot.onUpdate(message(666, "/start"));
        assertThat(telegram.sentCount).isZero();
        assertThat(users.ids()).containsExactly(ALYA);
    }

    @Test
    void keepsUsersApart() {
        long id = habit("Дыхание", DAILY, 365);
        tickAt("2027-01-25T08:00");
        Sent hers = last();
        bot.onUpdate(tapBy(SERHII, hers.id(), hers.data("Дыхание")));
        bot.onUpdate(tapBy(SERHII, hers.id(), "h:confirm:" + id));
        assertThat(habits.isChecked(id, LocalDate.of(2027, 1, 25))).isFalse();
        assertThat(habits.active(ALYA)).hasSize(1);
        assertThat(telegram.chat(SERHII)).extracting(Sent::text).noneMatch(t -> t.contains("Дыхание"));
    }

    // --- Helpers ---

    private long habit(String name, Schedule schedule, int target) {
        return habits.create(ALYA, name, schedule, LocalDate.of(2027, 1, 1), 2027, target).id();
    }

    private void tickAt(String time) {
        clock.set(time);
        bot.tick();
    }

    private void say(String text) {
        bot.onUpdate(message(ALYA, text));
    }

    private void tap(Sent message, String label) {
        bot.onUpdate(tapBy(ALYA, message.id(), message.data(label)));
    }

    private static List<String> parts(Sent message) {
        return Arrays.stream(message.picture().replace("+pale", "").split(",")).filter(p -> !p.isEmpty()).toList();
    }

    private List<Sent> chat() {
        return telegram.chat(ALYA);
    }

    private Sent last() {
        return chat().getLast();
    }

    private static Update message(long userId, String text) {
        return new Update(1, new Update.Message(0, new Update.User(userId), new Update.Chat(userId, "private"), text),
                null);
    }

    private static Update tapBy(long userId, long messageId, String data) {
        var message = new Update.Message(messageId, null, new Update.Chat(userId, "private"), null);
        return new Update(1, null, new Update.CallbackQuery("c", new Update.User(userId), message, data));
    }

    static class TestClock extends Clock {
        Instant instant = Instant.EPOCH;

        void set(String berlinTime) {
            instant = LocalDateTime.parse(berlinTime).atZone(getZone()).toInstant();
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Europe/Berlin");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    /** Writes down what it should paint. */
    static class FakePainter extends Painter {
        static final LocalDate DAY_WITH_PAINTING = LocalDate.of(2027, 2, 1);

        FakePainter() {
            super(null);
        }

        @Override
        public Optional<Painting> painting(LocalDate date) {
            return Optional.of(new Painting("Уинслоу Хомер", "Буря уходит", "1894", "file"))
                    .filter(p -> date.equals(DAY_WITH_PAINTING));
        }

        @Override
        public byte[] paint(LocalDate date, Picture picture) {
            return picture.describe().getBytes();
        }
    }

    /** Runs everything at once, on the caller's thread. */
    static class DirectExecutor extends AbstractExecutorService {
        @Override
        public void execute(Runnable command) {
            command.run();
        }

        @Override
        public void shutdown() {
        }

        @Override
        public List<Runnable> shutdownNow() {
            return List.of();
        }

        @Override
        public boolean isShutdown() {
            return false;
        }

        @Override
        public boolean isTerminated() {
            return false;
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return true;
        }
    }

    @TestConfiguration
    static class Fakes {
        @Bean
        @Primary
        FakePainter fakePainter() {
            return new FakePainter();
        }

        @Bean
        @Primary
        ExecutorService directExecutor() {
            return new DirectExecutor();
        }

        @Bean
        @Primary
        FakeTelegram fakeTelegram() {
            return new FakeTelegram();
        }

        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }
}
