package dev.drahan.ponemnozhku.domain;

/** Check-ins so far this year against the yearly target. */
public record Progress(int done, int target) {

    /** Rounded, but at least 1 once there is a check-in. May exceed 100. */
    public int percent() {
        int rounded = (int) Math.round(100.0 * done / target);
        return done > 0 ? Math.max(1, rounded) : 0;
    }

    @Override
    public String toString() {
        return "%d/%d (%d%%)".formatted(done, target, percent());
    }
}
