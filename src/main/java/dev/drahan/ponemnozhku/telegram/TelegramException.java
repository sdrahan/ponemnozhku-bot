package dev.drahan.ponemnozhku.telegram;

public class TelegramException extends RuntimeException {

    private final int code;

    public TelegramException(int code, String message) {
        super(message);
        this.code = code;
    }

    /** Telegram's error code, or 0 if there was no valid answer. */
    public int code() {
        return code;
    }
}
