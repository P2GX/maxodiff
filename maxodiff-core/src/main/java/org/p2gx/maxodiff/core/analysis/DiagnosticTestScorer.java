package org.p2gx.maxodiff.core.analysis;

import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.*;

/** Scores the diagnostic tests for one patient and says which of them should not be proposed. */
public final class DiagnosticTestScorer {

    /**
     * @param rank              mean change in disease rank after the test
     * @param performed         probability that the test was performed already
     * @param general           the test stands for many different examinations
     * @param probablyPerformed the probability reaches the threshold
     */
    public record ScoredTest(TermId maxoId, RankChangeScorer.Result rank, PerformedTestEstimator.Estimate performed,
                             boolean general, boolean probablyPerformed) {

        public boolean isProposed(boolean showAll, boolean includeGeneral) {
            return (showAll || !probablyPerformed) && (includeGeneral || !general);
        }
    }

    private final RankChangeScorer rankChange;
    private final PerformedTestEstimator performed;
    private final GeneralTestFilter general;
    private final double hideThreshold;

    public DiagnosticTestScorer(RankChangeScorer rankChange, PerformedTestEstimator performed,
                                GeneralTestFilter general, double hideThreshold) {
        this.rankChange = rankChange;
        this.performed = performed;
        this.general = general;
        this.hideThreshold = hideThreshold;
    }

    /**
     * @param tests for each MAxO term, the findings the test can detect
     * @return all tests, the highest mean rank change first; tied tests are ordered by MAxO ID
     */
    public List<ScoredTest> score(Map<TermId, Set<TermId>> tests) {
        return tests.entrySet().stream()
                .map(e -> {
                    PerformedTestEstimator.Estimate estimate = performed.estimate(e.getValue());
                    return new ScoredTest(e.getKey(), rankChange.score(e.getValue()), estimate,
                            general.isGeneral(e.getKey()), estimate.probability() >= hideThreshold);
                })
                .sorted(Comparator.comparingDouble((ScoredTest t) -> t.rank().meanRankChange()).reversed()
                        .thenComparing(t -> t.maxoId().getValue()))
                .toList();
    }
}