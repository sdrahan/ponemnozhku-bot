package dev.drahan.ponemnozhku.telegram;

public record Update(long updateId, Message message, CallbackQuery callbackQuery) {

    public record User(long id) {
    }

    public record Chat(long id, String type) {
    }

    public record Message(long messageId, User from, Chat chat, String text) {
    }

    public record CallbackQuery(String id, User from, Message message, String data) {
    }
}
