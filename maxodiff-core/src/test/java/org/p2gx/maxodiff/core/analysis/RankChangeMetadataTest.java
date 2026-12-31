package org.p2gx.maxodiff.core.analysis;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RankChangeMetadataTest {

    private static DiagnosticTestScorer.ScoredTest test(String id, double change, boolean general,
                                                        boolean performed) {
        return new DiagnosticTestScorer.ScoredTest(TermId.of(id),
                new RankChangeScorer.Result(change, 1),
                new PerformedTestEstimator.Estimate(performed ? 0.95 : 0, List.of()),
                general, performed);
    }

    private static final List<DiagnosticTestScorer.ScoredTest> SCORED = List.of(
            test("MAXO:0000001", 3, false, false),
            test("MAXO:0000002", 2, true, false),
            test("MAXO:0000003", 1, false, true),
            test("MAXO:0000004", 0, false, false));

    private static List<String> ids(boolean showAll, boolean includeGeneral) {
        var sample = new PhenopacketData("patient", List.of(), List.of(), List.of(), List.of(), false);
        return RankChangeMetadata.of(sample, 20, List.of(), SCORED, showAll, includeGeneral)
                .resultList().stream()
                .map(t -> t.maxoTerm().tid().getValue())
                .toList();
    }

    @Test
    void byDefaultGeneralAndPerformedTestsAreLeftOut() {
        assertEquals(List.of("MAXO:0000001"), ids(false, false));
    }

    @Test
    void theyAreSentOnRequest() {
        assertEquals(List.of("MAXO:0000001", "MAXO:0000002", "MAXO:0000003"), ids(true, true));
    }
}