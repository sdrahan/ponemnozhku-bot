package dev.drahan.ponemnozhku.telegram;

import java.util.List;

/** What the bot needs from Telegram. Failures that may pass throw {@link TelegramException}. */
public interface Telegram {

    /** Returns the ID of the new message. */
    long send(long chatId, String text, List<List<Button>> buttons);

    /** Returns false if the message no longer exists or can't be edited. */
    boolean edit(long chatId, long messageId, String text, List<List<Button>> buttons);

    boolean removeButtons(long chatId, long messageId);

    /** Returns false if the message can't be deleted, for example after 48 hours. */
    boolean delete(long chatId, long messageId);

    void answerCallback(String callbackId);
}
