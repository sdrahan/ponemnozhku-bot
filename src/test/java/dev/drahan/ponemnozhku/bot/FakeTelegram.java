package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.telegram.Button;
import dev.drahan.ponemnozhku.telegram.Telegram;
import dev.drahan.ponemnozhku.telegram.TelegramException;
import java.util.List;
import java.util.TreeMap;

/** A chat in memory, showing what the user would see. */
class FakeTelegram implements Telegram {

    record Sent(long id, long chatId, String text, List<List<Button>> buttons) {
        List<String> labels() {
            return buttons.stream().flatMap(List::stream).map(Button::text).toList();
        }

        String data(String label) {
            return buttons.stream().flatMap(List::stream).filter(b -> b.text().contains(label)).findFirst()
                    .orElseThrow(() -> new AssertionError("No button «" + label + "» in " + labels()))
                    .callbackData();
        }
    }

    private final TreeMap<Long, Sent> messages = new TreeMap<>();
    private long nextId = 1;
    int sentCount;
    boolean offline;

    void reset() {
        messages.clear();
        sentCount = 0;
        offline = false;
    }

    List<Sent> chat(long chatId) {
        return messages.values().stream().filter(m -> m.chatId() == chatId).toList();
    }

    @Override
    public long send(long chatId, String text, List<List<Button>> buttons) {
        checkOnline();
        sentCount++;
        put(nextId, chatId, text, buttons);
        return nextId++;
    }

    @Override
    public boolean edit(long chatId, long messageId, String text, List<List<Button>> buttons) {
        checkOnline();
        if (!messages.containsKey(messageId)) {
            return false;
        }
        put(messageId, chatId, text, buttons);
        return true;
    }

    @Override
    public boolean removeButtons(long chatId, long messageId) {
        checkOnline();
        Sent old = messages.get(messageId);
        return old != null && edit(chatId, messageId, old.text(), List.of());
    }

    @Override
    public boolean delete(long chatId, long messageId) {
        checkOnline();
        return messages.remove(messageId) != null;
    }

    @Override
    public void answerCallback(String callbackId) {
        checkOnline();
    }

    private void put(long id, long chatId, String text, List<List<Button>> buttons) {
        buttons.stream().flatMap(List::stream).forEach(b -> {
            if (b.callbackData().getBytes().length > 64) {
                throw new AssertionError("Callback data too long: " + b.callbackData());
            }
        });
        messages.put(id, new Sent(id, chatId, text, buttons));
    }

    private void checkOnline() {
        if (offline) {
            throw new TelegramException(0, "offline");
        }
    }
}
