package dev.drahan.ponemnozhku.telegram;

import java.util.List;

/** What the bot needs from Telegram. Failures that may pass throw {@link TelegramException}. */
public interface Telegram {

    /** Returns the ID of the new message. */
    long send(long chatId, String text, List<List<Button>> buttons);

    /** Returns false if the message no longer exists or can't be edited. */
    boolean edit(long chatId, long messageId, String text, List<List<Button>> buttons);

    /** Returns the ID of the new message. A silent one makes no sound on the phone. */
    long sendPicture(long chatId, byte[] jpeg, String caption, List<List<Button>> buttons, boolean silent);

    /** Changes the text under a picture. Returns false if the message no longer exists or can't be edited. */
    boolean editCaption(long chatId, long messageId, String caption, List<List<Button>> buttons);

    /** Replaces the picture, or turns a text message into one with a picture. */
    boolean editPicture(long chatId, long messageId, byte[] jpeg, String caption, List<List<Button>> buttons);

    boolean removeButtons(long chatId, long messageId);

    /** Returns false if the message can't be deleted, for example after 48 hours. */
    boolean delete(long chatId, long messageId);

    void answerCallback(String callbackId);
}
