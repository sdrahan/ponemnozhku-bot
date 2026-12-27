package dev.drahan.ponemnozhku.painting;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AssignmentTest {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 25);

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6})
    void sharesAllPartsFairly(int count) {
        var shares = Assignment.forDay(DAY, LongStream.rangeClosed(1, count).boxed().toList());
        assertComplete(shares);
        assertThat(shares.values()).allSatisfy(parts -> assertThat(parts).hasSizeBetween(6 / count, (5 + count) / count));
        assertThat(Assignment.forDay(DAY, shares.keySet())).isEqualTo(shares);
    }

    @Test
    void staysCompleteWhenHabitsComeAndGo() {
        var shares = Assignment.forDay(DAY, List.of(1L, 2L));
        Set<Part> markedParts = Set.copyOf(shares.get(1L));
        Assignment.add(shares, 3, Set.of(1L));
        assertComplete(shares);
        assertThat(shares.get(1L)).isEqualTo(markedParts);
        assertThat(shares.get(3L)).hasSize(1);
        Assignment.remove(shares, 2, Set.of(1L));
        assertComplete(shares);
        assertThat(shares.get(1L)).isEqualTo(markedParts);
    }

    private static void assertComplete(Map<Long, Set<Part>> shares) {
        assertThat(shares.values().stream().flatMap(Set::stream)).containsExactlyInAnyOrder(Part.values());
    }
}
