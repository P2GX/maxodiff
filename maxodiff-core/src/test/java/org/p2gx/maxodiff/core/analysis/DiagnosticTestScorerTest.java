package org.p2gx.maxodiff.core.analysis;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class DiagnosticTestScorerTest {

    private static final TermId SEIZURE = TermId.of("HP:0001250");
    private static final TermId ATAXIA = TermId.of("HP:0001251");
    private static final TermId TREMOR = TermId.of("HP:0001337");

    private static final TermId EEG = TermId.of("MAXO:0000001");
    private static final TermId GAIT = TermId.of("MAXO:0000002");
    private static final TermId NEUROLOGIST = TermId.of("MAXO:0000483");

    // two diseases; only the second has ataxia, so finding it swaps them
    private static final List<Map<TermId, Double>> DISEASES = List.of(
            Map.of(SEIZURE, 0.95, TREMOR, 0.95),
            Map.of(SEIZURE, 0.95, TREMOR, 0.95, ATAXIA, 0.95));

    private static final Map<TermId, Set<TermId>> TESTS = Map.of(
            EEG, Set.of(SEIZURE, TREMOR),   // detects what the patient already has
            GAIT, Set.of(ATAXIA),
            NEUROLOGIST, Set.of(ATAXIA));

    private static Map<TermId, DiagnosticTestScorer.ScoredTest> scores;
    private static List<TermId> order;

    static {
        Set<TermId> observed = Set.of(SEIZURE, TREMOR);
        var rankChange = new RankChangeScorer(new double[]{5.0, 4.0}, DISEASES, observed,
                t -> new double[]{0.0, 3.0}, 1000, 42);
        var performed = new PerformedTestEstimator(DISEASES, observed, List.of(), t -> List.of(), t -> 0.2, 0.5);
        var scorer = new DiagnosticTestScorer(rankChange, performed, new GeneralTestFilter(Map.of()), 0.9);
        List<DiagnosticTestScorer.ScoredTest> list = scorer.score(TESTS);
        order = list.stream().map(DiagnosticTestScorer.ScoredTest::maxoId).toList();
        scores = new HashMap<>();
        list.forEach(t -> scores.put(t.maxoId(), t));
    }

    @Test
    void theHighestRankChangeComesFirstAndTiesGoByMaxoId() {
        assertEquals(List.of(GAIT, NEUROLOGIST, EEG), order);
    }

    @Test
    void aTestWhoseFindingsAreRecordedIsNotProposedUnlessAllAreShown() {
        assertTrue(scores.get(EEG).probablyPerformed());   // two findings, odds 5 x 5
        assertFalse(scores.get(EEG).isProposed(false, false));
        assertTrue(scores.get(EEG).isProposed(true, false));
    }

    @Test
    void aGeneralTestIsNotProposedUnlessIncluded() {
        assertTrue(scores.get(NEUROLOGIST).general());
        assertFalse(scores.get(NEUROLOGIST).isProposed(true, false));
        assertTrue(scores.get(NEUROLOGIST).isProposed(false, true));
        assertTrue(scores.get(GAIT).isProposed(false, false));
    }
}