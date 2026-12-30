package org.p2gx.maxodiff.core.analysis;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RankChangeScorerTest {

    private static final TermId H = TermId.of("HP:0000001");

    /** Two diseases; disease 1 currently scores 2 and disease 2 scores 1. */
    private static RankChangeScorer scorer(Map<TermId, Double> first, Map<TermId, Double> second,
                                           Set<TermId> known, double[] match) {
        return new RankChangeScorer(new double[]{2, 1}, List.of(first, second), known, t -> match, 30_000, 1);
    }

    @Test
    void noFindingNoChange() {
        var result = scorer(Map.of(), Map.of(), Set.of(), new double[]{0, 0}).score(Set.of(H));
        assertEquals(new RankChangeScorer.Result(0, 0), result);
    }

    @Test
    void aFindingThatMatchesAllDiseasesEquallyChangesNoRank() {
        var result = scorer(Map.of(H, 1.0), Map.of(H, 1.0), Set.of(), new double[]{5, 5}).score(Set.of(H));
        assertEquals(0, result.meanRankChange(), 1e-12);
        assertEquals(1, result.meanFindings(), 1e-12);
    }

    @Test
    void theRanksSwapAsOftenAsTheSecondDiseaseIsTheCorrectOne() {
        // weights 1 and 1/2, so disease 2 is correct in 1/3 of draws; only it has the finding,
        // and then both diseases move by one place
        var result = scorer(Map.of(), Map.of(H, 1.0), Set.of(), new double[]{0, 5}).score(Set.of(H));
        assertEquals(1.0 / 3, result.meanRankChange(), 0.01);
        assertEquals(1.0 / 3, result.meanFindings(), 0.01);
    }

    @Test
    void aFindingAlreadyKnownInThePatientCannotBeRevealed() {
        var result = scorer(Map.of(), Map.of(H, 1.0), Set.of(H), new double[]{0, 5}).score(Set.of(H));
        assertEquals(new RankChangeScorer.Result(0, 0), result);
    }

    @Test
    void scoringTheSameTestTwiceGivesTheSameResult() {
        var scorer = scorer(Map.of(H, 0.3), Map.of(H, 0.7), Set.of(), new double[]{0, 5});
        assertEquals(scorer.score(Set.of(H)), scorer.score(Set.of(H)));
    }
}