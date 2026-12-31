package org.p2gx.maxodiff.cli.benchmarking;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer;

import java.util.*;

/** Which score chooses the test to propose. */
public enum TestSelection {
    MAXODIFF,
    RANK_CHANGE;

    /**
     * @param maxodiffOrder the tests that maxodiff evaluated, best first
     * @param scored        the tests ordered by mean rank change; may be empty for MAXODIFF without filtering
     * @param filter        leave out general tests and tests probably performed already
     * @return the chosen test, or empty if no test is left
     */
    public Optional<TermId> choose(List<TermId> maxodiffOrder, List<DiagnosticTestScorer.ScoredTest> scored,
                                   boolean filter) {
        List<TermId> byRankChange = scored.stream()
                .filter(t -> !filter || t.isProposed(false, false))
                .map(DiagnosticTestScorer.ScoredTest::maxoId)
                .toList();
        // the benchmark evaluates the chosen test with maxodiff, so maxodiff must know it
        Set<TermId> allowed = new HashSet<>(this == MAXODIFF && filter ? byRankChange : maxodiffOrder);
        List<TermId> order = this == MAXODIFF ? maxodiffOrder : byRankChange;
        return order.stream().filter(allowed::contains).findFirst();
    }
}
