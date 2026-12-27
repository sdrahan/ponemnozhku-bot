package dev.drahan.ponemnozhku.bot;

import dev.drahan.ponemnozhku.telegram.Button;
import dev.drahan.ponemnozhku.telegram.Telegram;
import dev.drahan.ponemnozhku.telegram.TelegramException;
import java.util.List;
import java.util.TreeMap;

/** A chat in memory, showing what the user would see. */
class FakeTelegram implements Telegram {

    /** The picture is what {@code FakePainter} wrote, or null for a text message. */
    record Sent(long id, long chatId, String text, List<List<Button>> buttons, String picture) {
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
    Runnable duringUpload = () -> { };

    void reset() {
        messages.clear();
        sentCount = 0;
        offline = false;
        duringUpload = () -> { };
    }

    List<Sent> chat(long chatId) {
        return messages.values().stream().filter(m -> m.chatId() == chatId).toList();
    }

    @Override
    public long send(long chatId, String text, List<List<Button>> buttons) {
        checkOnline();
        sentCount++;
        put(nextId, chatId, text, buttons, null);
        return nextId++;
    }

    @Override
    public boolean edit(long chatId, long messageId, String text, List<List<Button>> buttons) {
        checkOnline();
        if (!messages.containsKey(messageId) || messages.get(messageId).picture() != null) {
            return false;
        }
        put(messageId, chatId, text, buttons, null);
        return true;
    }

    @Override
    public long sendPicture(long chatId, byte[] jpeg, String caption, List<List<Button>> buttons,
            boolean silent) {
        checkOnline();
        sentCount++;
        put(nextId, chatId, caption, buttons, new String(jpeg));
        return nextId++;
    }

    @Override
    public boolean editCaption(long chatId, long messageId, String caption, List<List<Button>> buttons) {
        checkOnline();
        Sent old = messages.get(messageId);
        if (old == null || old.picture() == null) {
            return false;
        }
        put(messageId, chatId, caption, buttons, old.picture());
        return true;
    }

    @Override
    public boolean editPicture(long chatId, long messageId, byte[] jpeg, String caption,
            List<List<Button>> buttons) {
        checkOnline();
        if (!messages.containsKey(messageId)) {
            return false;
        }
        Runnable meanwhile = duringUpload;
        duringUpload = () -> { };
        meanwhile.run();
        put(messageId, chatId, caption, buttons, new String(jpeg));
        return true;
    }

    /** Turns a message into the plain text it would have been before there were pictures. */
    void stripPicture(long messageId) {
        Sent old = messages.get(messageId);
        put(messageId, old.chatId(), old.text(), old.buttons(), null);
    }

    @Override
    public boolean removeButtons(long chatId, long messageId) {
        checkOnline();
        Sent old = messages.get(messageId);
        if (old == null) {
            return false;
        }
        put(messageId, chatId, old.text(), List.of(), old.picture());
        return true;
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

    private void put(long id, long chatId, String text, List<List<Button>> buttons, String picture) {
        buttons.stream().flatMap(List::stream).forEach(b -> {
            if (b.callbackData().getBytes().length > 64) {
                throw new AssertionError("Callback data too long: " + b.callbackData());
            }
        });
        messages.put(id, new Sent(id, chatId, text, buttons, picture));
    }

    private void checkOnline() {
        if (offline) {
            throw new TelegramException(0, "offline");
        }
    }
}
