package dev.drahan.ponemnozhku.telegram;

/** An inline button. Telegram limits the data to 64 bytes. */
public record Button(String text, String callbackData) {
}
