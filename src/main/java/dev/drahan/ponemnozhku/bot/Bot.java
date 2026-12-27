package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.BotProperties;
import dev.drahan.ponemnozhku.store.Users;
import dev.drahan.ponemnozhku.telegram.Telegram;
import dev.drahan.ponemnozhku.telegram.TelegramException;
import dev.drahan.ponemnozhku.telegram.Update;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** The entry point for updates and for the clock. Handles one thing at a time, so states can't overtake each other. */
@Component
public class Bot {

    private static final Logger log = LoggerFactory.getLogger(Bot.class);

    private final Users users;
    private final DayBoard board;
    private final HabitDialogue dialogue;
    private final Telegram telegram;
    private final BotProperties properties;

    Bot(Users users, DayBoard board, HabitDialogue dialogue, Telegram telegram, BotProperties properties) {
        this.users = users;
        this.board = board;
        this.dialogue = dialogue;
        this.telegram = telegram;
        this.properties = properties;
    }

    public synchronized void onUpdate(Update update) {
        if (update.callbackQuery() != null) {
            onButton(update.callbackQuery());
        } else if (update.message() != null && update.message().from() != null) {
            onMessage(update.message());
        }
    }

    public synchronized void tick() {
        for (long userId : users.ids()) {
            if (properties.allowedUserIds().contains(userId)) {
                try {
                    board.tick(userId);
                } catch (TelegramException e) {
                    log.warn("Will try again for user {}: {}", userId, e.getMessage());
                } catch (RuntimeException e) {
                    log.error("Tick failed for user {}", userId, e);
                }
            }
        }
    }

    private void onMessage(Update.Message message) {
        long userId = message.from().id();
        if (!isAllowed(userId) || !"private".equals(message.chat().type())) {
            return;
        }
        users.ensure(userId);
        String text = message.text() == null ? "" : message.text().strip();
        switch (text.split("[\\s@]", 2)[0]) {
            case "/start" -> {
                dialogue.cancel(userId);
                telegram.send(userId, Texts.HELLO, List.of());
            }
            case "/add" -> {
                dialogue.cancel(userId);
                dialogue.startAdding(userId);
            }
            case "/habits" -> {
                dialogue.cancel(userId);
                dialogue.showHabits(userId, null);
            }
            case "/cancel" -> telegram.send(userId,
                    dialogue.cancel(userId) ? Texts.CANCELLED : Texts.HINT, List.of());
            default -> {
                if (text.startsWith("/") || !dialogue.onText(userId, text)) {
                    telegram.send(userId, Texts.HINT, List.of());
                }
            }
        }
    }

    private void onButton(Update.CallbackQuery query) {
        long userId = query.from().id();
        if (!isAllowed(userId) || query.data() == null || query.message() == null) {
            return;
        }
        users.ensure(userId);
        try {
            telegram.answerCallback(query.id());
        } catch (TelegramException e) {
            log.warn("Tap not answered: {}", e.getMessage());
        }
        String data = query.data();
        long messageId = query.message().messageId();
        if (data.startsWith(DayBoard.CALLBACK_PREFIX)) {
            board.onTap(userId, data);
        } else if (data.startsWith(HabitDialogue.DIALOG_PREFIX)) {
            dialogue.onDialogButton(userId, messageId, data);
        } else if (data.startsWith(HabitDialogue.HABITS_PREFIX)) {
            dialogue.onHabitsButton(userId, messageId, data);
        }
    }

    private boolean isAllowed(long userId) {
        boolean allowed = properties.allowedUserIds().contains(userId);
        if (!allowed) {
            log.info("Ignored Telegram user {}", userId);
        }
        return allowed;
    }
}
