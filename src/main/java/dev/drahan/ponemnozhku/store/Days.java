package dev.drahan.ponemnozhku.store;

import dev.drahan.ponemnozhku.domain.Habit;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class Days {

    private final JdbcClient jdbc;

    Days(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Day create(long userId, LocalDate date, Collection<Habit> habits) {
        jdbc.sql("INSERT INTO day_message (user_id, day) VALUES (?, ?)").param(userId).param(date).update();
        Day day = find(userId, date).orElseThrow();
        habits.forEach(h -> addHabit(day.id(), h.id()));
        return day;
    }

    public Optional<Day> find(long userId, LocalDate date) {
        return jdbc.sql("SELECT * FROM day_message WHERE user_id = ? AND day = ?")
                .param(userId).param(date).query(Days::map).optional();
    }

    public Optional<Day> find(long userId, long dayId) {
        return jdbc.sql("SELECT * FROM day_message WHERE user_id = ? AND id = ?")
                .param(userId).param(dayId).query(Days::map).optional();
    }

    public List<Day> openBefore(long userId, LocalDate date) {
        return jdbc.sql("SELECT * FROM day_message WHERE user_id = ? AND day < ? AND NOT closed ORDER BY day")
                .param(userId).param(date).query(Days::map).list();
    }

    public List<Day> withNudgeBefore(long userId, LocalDate date) {
        return jdbc.sql("""
                        SELECT * FROM day_message
                        WHERE user_id = ? AND day < ? AND nudge_message_id IS NOT NULL ORDER BY day""")
                .param(userId).param(date).query(Days::map).list();
    }

    public List<Day> stale(long userId) {
        return jdbc.sql("SELECT * FROM day_message WHERE user_id = ? AND stale AND NOT closed ORDER BY day")
                .param(userId).query(Days::map).list();
    }

    /** The day's habits in display order, archived ones included. */
    public List<Habit> habits(long dayId) {
        return jdbc.sql("""
                        SELECT h.* FROM day_habit dh JOIN habit h ON h.id = dh.habit_id
                        WHERE dh.day_message_id = ? ORDER BY h.position, h.id""")
                .param(dayId).query(Habits::map).list();
    }

    public void addHabit(long dayId, long habitId) {
        jdbc.sql("INSERT INTO day_habit (day_message_id, habit_id) VALUES (?, ?)")
                .param(dayId).param(habitId).update();
    }

    public void removeHabit(long dayId, long habitId) {
        jdbc.sql("DELETE FROM day_habit WHERE day_message_id = ? AND habit_id = ?")
                .param(dayId).param(habitId).update();
    }

    /** A change on one day also changes the yearly count shown on the open days after it. */
    public void markStaleFrom(long userId, LocalDate date) {
        jdbc.sql("UPDATE day_message SET stale = TRUE WHERE user_id = ? AND day >= ? AND NOT closed")
                .param(userId).param(date).update();
    }

    public void markFresh(long dayId) {
        jdbc.sql("UPDATE day_message SET stale = FALSE WHERE id = ?").param(dayId).update();
    }

    public void setMessage(long dayId, Long messageId) {
        jdbc.sql("UPDATE day_message SET message_id = ? WHERE id = ?").param(messageId).param(dayId).update();
    }

    public void setNudged(long dayId, Long nudgeMessageId) {
        jdbc.sql("UPDATE day_message SET nudged = TRUE, nudge_message_id = ? WHERE id = ?")
                .param(nudgeMessageId).param(dayId).update();
    }

    public void close(long dayId) {
        jdbc.sql("UPDATE day_message SET closed = TRUE, stale = FALSE WHERE id = ?").param(dayId).update();
    }

    private static Day map(ResultSet rs, int row) throws SQLException {
        return new Day(rs.getLong("id"), rs.getLong("user_id"), rs.getObject("day", LocalDate.class),
                rs.getObject("message_id", Long.class), rs.getBoolean("nudged"),
                rs.getObject("nudge_message_id", Long.class), rs.getBoolean("closed"));
    }
}
