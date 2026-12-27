package dev.drahan.ponemnozhku.painting;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * What a day's picture shows.
 *
 * @param painted  parts in full colour
 * @param finished whether the day is over; the other parts are then painted in pale colours
 */
public record Picture(Set<Part> painted, boolean finished) {

    public Picture {
        // A complete picture looks the same during the day and after it.
        finished = finished && painted.size() < Part.values().length;
    }

    /** A short text that is equal exactly when the pictures of one day look the same. */
    public String describe() {
        return painted.stream().sorted().map(Part::name).collect(Collectors.joining(","))
                + (finished ? "+pale" : "");
    }
}
