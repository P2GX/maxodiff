package org.p2gx.maxodiff.core.analysis;

import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.List;

/**
 * The result of the mean rank change as sent by the JSON API.
 *
 * @param diseases   the candidate diseases, most likely first
 * @param resultList the proposed tests, the highest mean rank change first
 */
public record RankChangeMetadata(
        String ppktId,
        ScoringMethod method,
        int nDiseases,
        List<SimpleTerm> observedHpoTerms,
        List<SimpleTerm> excludedHpoTerms,
        List<SimpleTerm> diseases,
        List<Test> resultList) {

    /** One proposed test. */
    public record Test(
            SimpleTerm maxoTerm,
            double meanRankChange,
            double meanFindings,
            double performedProbability,
            boolean probablyPerformed,
            boolean general,
            List<SimpleTerm> supportingFindings) {

        private static Test of(DiagnosticTestScorer.ScoredTest test) {
            return new Test(
                    new SimpleTerm(test.maxoId(), ""),
                    test.rank().meanRankChange(),
                    test.rank().meanFindings(),
                    test.performed().probability(),
                    test.probablyPerformed(),
                    test.general(),
                    test.performed().supporting().stream().map(id -> new SimpleTerm(id, "")).toList());
        }
    }

    /**
     * Like the HTML report, this leaves out tests that are not expected to change the ranking.
     *
     * @param scored all tests, the highest mean rank change first
     */
    public static RankChangeMetadata of(PhenopacketData sample, int nDiseases, List<SimpleTerm> diseases,
                                        List<DiagnosticTestScorer.ScoredTest> scored,
                                        boolean showAll, boolean includeGeneral) {
        List<Test> tests = scored.stream()
                .filter(t -> t.isProposed(showAll, includeGeneral))
                .filter(t -> t.rank().meanRankChange() > 0)
                .map(Test::of)
                .toList();
        return new RankChangeMetadata(sample.sampleId(), ScoringMethod.RANK_CHANGE, nDiseases,
                sample.observed(), sample.excluded(), diseases, tests);
    }
}