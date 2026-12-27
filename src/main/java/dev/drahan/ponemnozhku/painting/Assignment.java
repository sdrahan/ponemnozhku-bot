package dev.drahan.ponemnozhku.painting;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Shares all six parts among a day's habits, so a fully marked day is a fully painted picture. */
public final class Assignment {

    private Assignment() {
    }

    public static Map<Long, Set<Part>> forDay(LocalDate date, Collection<Long> habitIds) {
        List<Part> parts = new ArrayList<>(List.of(Part.values()));
        Collections.shuffle(parts, new Random(date.toEpochDay()));
        List<Long> ids = List.copyOf(habitIds);
        Map<Long, Set<Part>> shares = new LinkedHashMap<>();
        ids.forEach(id -> shares.put(id, EnumSet.noneOf(Part.class)));
        for (int i = 0; i < parts.size() && !ids.isEmpty(); i++) {
            shares.get(ids.get(i % ids.size())).add(parts.get(i));
        }
        return shares;
    }

    /** Gives a habit added during the day one part of the largest share, if possible one not painted yet. */
    public static void add(Map<Long, Set<Part>> shares, long newId, Set<Long> marked) {
        Set<Part> own = EnumSet.noneOf(Part.class);
        if (shares.isEmpty()) {
            own = EnumSet.allOf(Part.class);
        } else {
            Long giver = shares.keySet().stream().filter(id -> shares.get(id).size() > 1)
                    .min(Comparator.<Long, Boolean>comparing(marked::contains)
                            .thenComparing(id -> -shares.get(id).size())).orElse(null);
            if (giver != null) {
                Part part = shares.get(giver).iterator().next();
                shares.get(giver).remove(part);
                own.add(part);
            }
        }
        shares.put(newId, own);
    }

    /** Hands the parts of a removed habit to the others, smallest share first, if possible to open ones. */
    public static void remove(Map<Long, Set<Part>> shares, long oldId, Set<Long> marked) {
        Set<Part> free = shares.remove(oldId);
        if (free == null || shares.isEmpty()) {
            return;
        }
        for (Part part : free) {
            Long taker = shares.keySet().stream()
                    .min(Comparator.<Long, Boolean>comparing(marked::contains)
                            .thenComparing(id -> shares.get(id).size())).orElseThrow();
            shares.get(taker).add(part);
        }
    }
}
