package org.p2gx.maxodiff.cli.util;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer.ScoredTest;
import org.p2gx.maxodiff.core.analysis.PerformedTestEstimator;
import org.p2gx.maxodiff.core.analysis.RankChangeScorer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TestTableTest {

    private static final TermId SEIZURE = TermId.of("HP:0001250");

    private static ScoredTest test(String id, double rankChange, boolean general, boolean performed) {
        return new ScoredTest(TermId.of(id), new RankChangeScorer.Result(rankChange, 1.25),
                new PerformedTestEstimator.Estimate(performed ? 0.95 : 0.1, performed ? List.of(SEIZURE) : List.of()),
                general, performed);
    }

    private static final List<ScoredTest> TESTS = List.of(
            test("MAXO:0000001", 3, false, true),
            test("MAXO:0000002", 2, true, false),
            test("MAXO:0000003", 1.5, false, false),
            test("MAXO:0000004", 0, false, false));

    private static List<String> lines(boolean showAll, boolean includeGeneral) {
        return TestTable.lines(TESTS, showAll, includeGeneral, id -> "test", id -> "Seizure");
    }

    @Test
    void listsOnlyProposedTestsThatCouldMoveADisease() {
        List<String> lines = lines(false, false);
        assertEquals(2, lines.size());   // header and one test
        assertEquals("1\tMAXO:0000003\ttest\t1.50\t1.3\tno\t", lines.get(1));
    }

    @Test
    void optionsAddTheOtherTests() {
        assertEquals("1\tMAXO:0000001\ttest\t3.00\t1.3\tyes\tSeizure", lines(true, false).get(1));
        assertEquals(4, lines(true, true).size());
    }
}
