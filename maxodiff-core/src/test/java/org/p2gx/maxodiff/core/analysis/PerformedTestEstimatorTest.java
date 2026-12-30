package org.p2gx.maxodiff.core.analysis;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PerformedTestEstimatorTest {

    private static final List<TermId> TERMS = IntStream.rangeClosed(1, 30)
            .mapToObj(i -> TermId.of(String.format("HP:%07d", i)))
            .toList();
    private static final Set<TermId> TEST_TERMS = Set.copyOf(TERMS);
    private static final TermId CHILD = TermId.of("HP:0000100");   // a subterm of the first term

    private static List<TermId> ancestors(TermId term) {
        return term.equals(CHILD) ? List.of(TERMS.getFirst()) : List.of();
    }

    /** A disease with the first n terms, all with the same frequency. */
    private static Map<TermId, Double> disease(int n, double frequency) {
        Map<TermId, Double> disease = new HashMap<>();
        TERMS.subList(0, n).forEach(t -> disease.put(t, frequency));
        return disease;
    }

    private static PerformedTestEstimator.Estimate estimate(Map<TermId, Double> disease, List<TermId> observed,
                                                            List<TermId> excluded) {
        return new PerformedTestEstimator(List.of(disease), observed, excluded,
                PerformedTestEstimatorTest::ancestors, t -> 0.2, 0.5).estimate(TEST_TERMS);
    }

    @Test
    void allExpectedFindingsRecordedIsStrongEvidence() {
        // each finding is 5 times more likely with the test: 5^4 = 625
        var estimate = estimate(disease(4, 0.8), TERMS.subList(0, 4), List.of());
        assertEquals(625.0 / 626, estimate.probability(), 1e-9);
    }

    @Test
    void manyMissingFindingsWeakenTheEvidence() {
        double ratio = 625 * Math.pow(0.8 / 0.96, 26);
        var estimate = estimate(disease(30, 0.2), TERMS.subList(0, 4), List.of());
        assertEquals(ratio / (ratio + 1), estimate.probability(), 1e-9);
    }

    @Test
    void noSupportingFindingMeansNotPerformed() {
        var estimate = estimate(disease(4, 0.8), List.of(TermId.of("HP:0009999")), List.of());
        assertEquals(new PerformedTestEstimator.Estimate(0, List.of()), estimate);
    }

    @Test
    void anExcludedFindingSupportsTheTest() {
        var estimate = estimate(disease(1, 0.5), List.of(), TERMS.subList(0, 1));
        assertEquals(5.0 / 6, estimate.probability(), 1e-9);
    }

    @Test
    void aMoreSpecificPatientFindingCounts() {
        var estimate = estimate(disease(1, 0.5), List.of(CHILD), List.of());
        assertEquals(5.0 / 6, estimate.probability(), 1e-9);
        assertEquals(List.of(CHILD), estimate.supporting());
    }

    @Test
    void aFindingThatManyTestsDetectIsWeakEvidence() {
        Set<TermId> first = Set.of(TERMS.get(0), TERMS.get(1));
        Set<TermId> second = Set.of(TERMS.get(0));
        var q = PerformedTestEstimator.sharedAmongTests(0.2, List.of(first, second),
                PerformedTestEstimatorTest::ancestors);
        assertEquals(0.6, q.applyAsDouble(TERMS.get(0)), 1e-9);   // two tests
        assertEquals(0.6, q.applyAsDouble(CHILD), 1e-9);          // counts like its parent
        assertEquals(0.2, q.applyAsDouble(TERMS.get(1)), 1e-9);   // one test
    }
}