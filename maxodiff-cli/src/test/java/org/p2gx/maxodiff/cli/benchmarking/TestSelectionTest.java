package org.p2gx.maxodiff.cli.benchmarking;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer;
import org.p2gx.maxodiff.core.analysis.PerformedTestEstimator;
import org.p2gx.maxodiff.core.analysis.RankChangeScorer;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestSelectionTest {

    private static final TermId EEG = TermId.of("MAXO:0000001");
    private static final TermId GAIT = TermId.of("MAXO:0000002");
    private static final TermId MRI = TermId.of("MAXO:0000003");

    private static DiagnosticTestScorer.ScoredTest scored(TermId id, double rankChange, boolean performed) {
        return new DiagnosticTestScorer.ScoredTest(id, new RankChangeScorer.Result(rankChange, 1),
                new PerformedTestEstimator.Estimate(performed ? 1 : 0, List.of()), false, performed);
    }

    // maxodiff prefers EEG; mean rank change prefers GAIT; both were probably performed
    private static final List<TermId> MAXODIFF_ORDER = List.of(EEG, GAIT, MRI);
    private static final List<DiagnosticTestScorer.ScoredTest> SCORED = List.of(
            scored(GAIT, 3, true), scored(MRI, 2, false), scored(EEG, 1, true));

    @Test
    void withoutFilteringEachScoreTakesItsBestTest() {
        assertEquals(Optional.of(EEG), TestSelection.MAXODIFF.choose(MAXODIFF_ORDER, List.of(), false));
        assertEquals(Optional.of(GAIT), TestSelection.RANK_CHANGE.choose(MAXODIFF_ORDER, SCORED, false));
    }

    @Test
    void filteringSkipsTestsProbablyPerformed() {
        assertEquals(Optional.of(MRI), TestSelection.MAXODIFF.choose(MAXODIFF_ORDER, SCORED, true));
        assertEquals(Optional.of(MRI), TestSelection.RANK_CHANGE.choose(MAXODIFF_ORDER, SCORED, true));
    }

    @Test
    void aTestThatMaxodiffDidNotEvaluateIsNotChosen() {
        assertEquals(Optional.of(MRI), TestSelection.RANK_CHANGE.choose(List.of(MRI), SCORED, false));
        assertEquals(Optional.empty(), TestSelection.RANK_CHANGE.choose(List.of(), SCORED, false));
    }
}
