package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.telegram.TelegramClient;
import dev.drahan.ponemnozhku.telegram.TelegramException;
import dev.drahan.ponemnozhku.telegram.Update;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Connects the bot to the real Telegram and the real clock. Switched off in tests. */
@Component
@ConditionalOnProperty(name = "bot.enabled", matchIfMissing = true)
class BotRunner {

    private static final Logger log = LoggerFactory.getLogger(BotRunner.class);
    private static final Duration RETRY_DELAY = Duration.ofSeconds(5);

    private final Bot bot;
    private final TelegramClient telegram;

    BotRunner(Bot bot, TelegramClient telegram) {
        this.bot = bot;
        this.telegram = telegram;
    }

    /** Polling instead of a cron entry: after downtime, whatever is due is caught up by itself. */
    @Scheduled(fixedDelayString = "PT20S")
    void tick() {
        bot.tick();
    }

    @EventListener(ApplicationReadyEvent.class)
    void start() {
        Thread.ofPlatform().name("telegram-poll").daemon().start(this::poll);
    }

    private void poll() {
        boolean introduced = false;
        long offset = 0;
        while (!Thread.currentThread().isInterrupted()) {
            try {
                if (!introduced) {
                    introduce();
                    introduced = true;
                }
                for (Update update : telegram.getUpdates(offset)) {
                    offset = update.updateId() + 1;
                    handle(update);
                }
            } catch (RuntimeException e) {
                log.warn("Polling failed, trying again: {}", e.getMessage());
                if (!pause()) {
                    return;
                }
            }
        }
    }

    private void introduce() {
        Map<String, String> commands = new LinkedHashMap<>();
        commands.put("add", "Добавить привычку");
        commands.put("habits", "Мои привычки");
        commands.put("cancel", "Отменить");
        telegram.setCommands(commands);
        log.info("Connected to Telegram as @{}", telegram.username());
    }

    private void handle(Update update) {
        try {
            bot.onUpdate(update);
        } catch (TelegramException e) {
            log.warn("Update {} not finished: {}", update.updateId(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Update {} failed", update.updateId(), e);
        }
    }

    private static boolean pause() {
        try {
            Thread.sleep(RETRY_DELAY);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
