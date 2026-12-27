package dev.drahan.ponemnozhku.store;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class Users {

    private final JdbcClient jdbc;

    Users(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void ensure(long id) {
        jdbc.sql("INSERT INTO app_user (id) VALUES (?) ON DUPLICATE KEY UPDATE id = id").param(id).update();
    }

    public List<Long> ids() {
        return jdbc.sql("SELECT id FROM app_user ORDER BY id").query(Long.class).list();
    }

    public Optional<String> dialog(long id) {
        return jdbc.sql("SELECT dialog FROM app_user WHERE id = ? AND dialog IS NOT NULL")
                .param(id).query(String.class).optional();
    }

    public void saveDialog(long id, String json) {
        jdbc.sql("UPDATE app_user SET dialog = ? WHERE id = ?").param(json).param(id).update();
    }

    public void clearDialog(long id) {
        jdbc.sql("UPDATE app_user SET dialog = NULL WHERE id = ?").param(id).update();
    }
}
