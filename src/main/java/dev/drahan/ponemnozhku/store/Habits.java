package dev.drahan.ponemnozhku.store;

import dev.drahan.ponemnozhku.domain.Habit;
import dev.drahan.ponemnozhku.domain.Progress;
import dev.drahan.ponemnozhku.domain.Schedule;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Habits, their yearly targets and check-ins. Every lookup by ID also checks the owner. */
@Repository
public class Habits {

    private final JdbcClient jdbc;

    Habits(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Habit create(long userId, String name, Schedule schedule, LocalDate today, int goalYear, int target) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO habit (user_id, name, schedule, created_on, position)
                        SELECT :user, :name, :schedule, :today, COALESCE(MAX(position), 0) + 1
                        FROM habit WHERE user_id = :user""")
                .param("user", userId).param("name", name).param("schedule", schedule.encode())
                .param("today", today).update(key, "id");
        long id = key.getKey().longValue();
        setTarget(id, goalYear, target);
        return new Habit(id, userId, name, schedule);
    }

    public List<Habit> active(long userId) {
        return jdbc.sql("SELECT * FROM habit WHERE user_id = ? AND archived_on IS NULL ORDER BY position, id")
                .param(userId).query(Habits::map).list();
    }

    public Optional<Habit> findActive(long userId, long habitId) {
        return jdbc.sql("SELECT * FROM habit WHERE id = ? AND user_id = ? AND archived_on IS NULL")
                .param(habitId).param(userId).query(Habits::map).optional();
    }

    public void rename(long habitId, String name) {
        jdbc.sql("UPDATE habit SET name = ? WHERE id = ?").param(name).param(habitId).update();
    }

    public void changeSchedule(long habitId, Schedule schedule) {
        jdbc.sql("UPDATE habit SET schedule = ? WHERE id = ?").param(schedule.encode()).param(habitId).update();
    }

    public void archive(long habitId, LocalDate today) {
        jdbc.sql("UPDATE habit SET archived_on = ? WHERE id = ?").param(today).param(habitId).update();
    }

    public void setTarget(long habitId, int year, int target) {
        jdbc.sql("""
                        INSERT INTO habit_goal (habit_id, goal_year, target) VALUES (:habit, :year, :target)
                        ON DUPLICATE KEY UPDATE target = :target""")
                .param("habit", habitId).param("year", year).param("target", target).update();
    }

    /** The year's own target, else the latest earlier one, else the first later one (set in December). */
    public int target(long habitId, int year) {
        return jdbc.sql("""
                        SELECT target FROM habit_goal WHERE habit_id = :habit
                        ORDER BY goal_year > :year, ABS(goal_year - :year) LIMIT 1""")
                .param("habit", habitId).param("year", year).query(Integer.class).single();
    }

    /** Counts from 1 January up to and including the given day. */
    public Progress progress(long habitId, LocalDate day) {
        return new Progress(countCheckIns(habitId, day.withDayOfYear(1), day), target(habitId, day.getYear()));
    }

    public int countCheckIns(long habitId, LocalDate from, LocalDate to) {
        return jdbc.sql("SELECT COUNT(*) FROM check_in WHERE habit_id = ? AND day BETWEEN ? AND ?")
                .param(habitId).param(from).param(to).query(Integer.class).single();
    }

    public boolean isChecked(long habitId, LocalDate day) {
        return countCheckIns(habitId, day, day) > 0;
    }

    public void check(long habitId, LocalDate day) {
        jdbc.sql("INSERT INTO check_in (habit_id, day) VALUES (?, ?) ON DUPLICATE KEY UPDATE day = VALUES(day)")
                .param(habitId).param(day).update();
    }

    public void uncheck(long habitId, LocalDate day) {
        jdbc.sql("DELETE FROM check_in WHERE habit_id = ? AND day = ?").param(habitId).param(day).update();
    }

    static Habit map(ResultSet rs, int row) throws SQLException {
        return new Habit(rs.getLong("id"), rs.getLong("user_id"), rs.getString("name"),
                Schedule.decode(rs.getString("schedule")));
    }
}
