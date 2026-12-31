package org.p2gx.maxodiff.cli.benchmarking;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MaskingSummaryTest {

    private static Map<String, ListScore> scores(double method, double random) {
        Map<String, ListScore> scores = new LinkedHashMap<>();
        scores.put("method", new ListScore(1, method));
        scores.put(MaskingSummary.RANDOM, new ListScore(0.5, random));
        return scores;
    }

    @Test
    void averagesAndComparesWithRandomCaseByCase() {
        var summary = new MaskingSummary();
        summary.add(1, scores(0.0, 0.0));
        summary.add(3, scores(0.6, 0.2));

        var method = summary.allCases().getFirst();
        assertEquals(2, method.cases());
        assertEquals(0.3, method.gain(), 1e-9);
        assertEquals(0.2, method.vsRandom(), 1e-9);
        // differences 0 and 0.4: standard error 0.2
        assertEquals(1.96 * 0.2, method.halfInterval(), 1e-9);

        var movable = summary.casesNotRankedFirst().getFirst();
        assertEquals(1, movable.cases());
        assertEquals(0.4, movable.vsRandom(), 1e-9);
    }

    @Test
    void everyCaseNeedsARandomScore() {
        var summary = new MaskingSummary();
        assertThrows(IllegalArgumentException.class,
                () -> summary.add(1, Map.of("method", new ListScore(1, 0))));
    }
}
