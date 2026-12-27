package dev.drahan.ponemnozhku.painting;

/** A real painting and what to say about it. The year is text, because some are only known roughly. */
public record Painting(String artist, String title, String year, String file) {
}
