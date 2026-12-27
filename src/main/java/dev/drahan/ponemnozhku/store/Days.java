package dev.drahan.ponemnozhku.store;

import dev.drahan.ponemnozhku.domain.Habit;
import dev.drahan.ponemnozhku.painting.Part;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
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
    public Day create(long userId, LocalDate date, Map<Long, Set<Part>> shares) {
        jdbc.sql("INSERT INTO day_message (user_id, day) VALUES (?, ?)").param(userId).param(date).update();
        Day day = find(userId, date).orElseThrow();
        saveShares(day.id(), shares);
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

    public List<Day> open(long userId) {
        return jdbc.sql("SELECT * FROM day_message WHERE user_id = ? AND NOT closed ORDER BY day DESC")
                .param(userId).query(Days::map).list();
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

    /** Which parts of the picture each of the day's habits paints. */
    public Map<Long, Set<Part>> shares(long dayId) {
        Map<Long, Set<Part>> shares = new LinkedHashMap<>();
        jdbc.sql("SELECT habit_id, parts FROM day_habit WHERE day_message_id = ? ORDER BY habit_id").param(dayId)
                .query(rs -> {
                    String parts = rs.getString("parts");
                    shares.put(rs.getLong("habit_id"), parts == null || parts.isEmpty() ? EnumSet.noneOf(Part.class)
                            : Arrays.stream(parts.split(",")).map(Part::valueOf)
                                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Part.class))));
                });
        return shares;
    }

    /** Replaces the day's habits and their parts. */
    @Transactional
    public void saveShares(long dayId, Map<Long, Set<Part>> shares) {
        jdbc.sql("DELETE FROM day_habit WHERE day_message_id = ?").param(dayId).update();
        shares.forEach((habitId, parts) -> jdbc.sql(
                        "INSERT INTO day_habit (day_message_id, habit_id, parts) VALUES (?, ?, ?)")
                .param(dayId).param(habitId)
                .param(parts.stream().map(Part::name).collect(Collectors.joining(","))).update());
    }

    /** A change on one day also changes the yearly count shown on the open days after it. */
    public void markStaleFrom(long userId, LocalDate date) {
        jdbc.sql("UPDATE day_message SET stale = TRUE WHERE user_id = ? AND day >= ? AND NOT closed")
                .param(userId).param(date).update();
    }

    public void markFresh(long dayId) {
        jdbc.sql("UPDATE day_message SET stale = FALSE WHERE id = ?").param(dayId).update();
    }

    public void setMessage(long dayId, Long messageId, String picture) {
        jdbc.sql("UPDATE day_message SET message_id = ?, picture = ? WHERE id = ?")
                .param(messageId).param(picture).param(dayId).update();
    }

    public void setPicture(long dayId, String picture) {
        jdbc.sql("UPDATE day_message SET picture = ? WHERE id = ?").param(picture).param(dayId).update();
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
                rs.getObject("nudge_message_id", Long.class), rs.getBoolean("closed"),
                rs.getString("picture"));
    }
}
