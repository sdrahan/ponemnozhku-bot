package dev.drahan.ponemnozhku.store;

import java.time.LocalDate;

/** One user's day and the messages that show it in the chat. */
public record Day(long id, long userId, LocalDate date, Long messageId, boolean nudged, Long nudgeMessageId,
                  boolean closed) {
}
