CREATE TABLE app_user (
    id         BIGINT      NOT NULL PRIMARY KEY COMMENT 'Telegram user ID, also the private chat ID',
    dialog     TEXT        NULL COMMENT 'JSON state of an unfinished dialogue',
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE habit (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    name        VARCHAR(60) NOT NULL,
    schedule    VARCHAR(32) NOT NULL COMMENT 'daily | days:1,3,5 (ISO weekdays) | times:3 (per week)',
    position    INT         NOT NULL,
    created_on  DATE        NOT NULL,
    archived_on DATE        NULL,
    CONSTRAINT fk_habit_user FOREIGN KEY (user_id) REFERENCES app_user (id)
);

-- A year without its own row uses the latest earlier one, so targets carry over by themselves.
CREATE TABLE habit_goal (
    habit_id  BIGINT NOT NULL,
    goal_year INT    NOT NULL,
    target    INT    NOT NULL,
    PRIMARY KEY (habit_id, goal_year),
    CONSTRAINT fk_goal_habit FOREIGN KEY (habit_id) REFERENCES habit (id)
);

CREATE TABLE check_in (
    habit_id   BIGINT    NOT NULL,
    day        DATE      NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (habit_id, day),
    CONSTRAINT fk_check_in_habit FOREIGN KEY (habit_id) REFERENCES habit (id)
);

CREATE TABLE day_message (
    id               BIGINT  NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT  NOT NULL,
    day              DATE    NOT NULL,
    message_id       BIGINT  NULL COMMENT 'NULL until sent',
    nudged           BOOLEAN NOT NULL DEFAULT FALSE,
    nudge_message_id BIGINT  NULL COMMENT 'NULL when there is no nudge in the chat',
    stale            BOOLEAN NOT NULL DEFAULT FALSE COMMENT 'The chat does not show the latest state yet',
    closed           BOOLEAN NOT NULL DEFAULT FALSE COMMENT 'Buttons removed',
    UNIQUE KEY uq_day_message (user_id, day),
    CONSTRAINT fk_day_message_user FOREIGN KEY (user_id) REFERENCES app_user (id)
);

CREATE TABLE day_habit (
    day_message_id BIGINT NOT NULL,
    habit_id       BIGINT NOT NULL,
    PRIMARY KEY (day_message_id, habit_id),
    CONSTRAINT fk_day_habit_day FOREIGN KEY (day_message_id) REFERENCES day_message (id),
    CONSTRAINT fk_day_habit_habit FOREIGN KEY (habit_id) REFERENCES habit (id)
);
