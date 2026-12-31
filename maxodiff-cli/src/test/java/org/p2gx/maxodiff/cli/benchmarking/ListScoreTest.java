package org.p2gx.maxodiff.cli.benchmarking;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ListScoreTest {

    private static final TermId TARGET = TermId.of("OMIM:100000");
    private static final TermId OTHER = TermId.of("OMIM:200000");
    private static final SimpleTerm SEIZURE = SimpleTerm.fromStrings("HP:0001250", "Seizure");
    private static final SimpleTerm ATROPHY = SimpleTerm.fromStrings("HP:0012444", "Brain atrophy");
    private static final SimpleTerm TREMOR = SimpleTerm.fromStrings("HP:0001337", "Tremor");

    private static final TermId MRI = TermId.of("MAXO:0000001");
    private static final TermId EXAM = TermId.of("MAXO:0000002");
    private static final Map<TermId, Set<TermId>> TESTS =
            Map.of(MRI, Set.of(ATROPHY.tid()), EXAM, Set.of(TREMOR.tid()));

    private static final MaskedCase MASKED = new MaskedCase(
            new PhenopacketData("patient", List.of(SEIZURE), List.of(), List.of(TARGET), List.of(), false),
            MRI, List.of(ATROPHY, TREMOR), List.of());

    /** The target comes second, unless brain atrophy is known. */
    private static List<DifferentialDiagnosis> rank(PhenopacketData sample) {
        double target = sample.observed().contains(ATROPHY) ? 3 : 1;
        return List.of(DifferentialDiagnosis.of(OTHER, 2, 0), DifferentialDiagnosis.of(TARGET, target, 0));
    }

    private static ListScore score(List<TermId> proposed) {
        return ListScore.of(MASKED, proposed, TESTS, t -> List.of(), ListScoreTest::rank, TARGET);
    }

    @Test
    void theTestsOfAListRevealTheirFindingsTogether() {
        assertEquals(new ListScore(0.5, 0.5), score(List.of(MRI)));
        assertEquals(new ListScore(0.5, 0), score(List.of(EXAM)));
        assertEquals(new ListScore(1, 0.5), score(List.of(MRI, EXAM)));
    }

    @Test
    void randomListsAreAveraged() {
        // lists of one test: MRI and EXAM about equally often
        ListScore score = ListScore.ofRandomLists(MASKED, List.of(MRI, EXAM), 1, 1000, new Random(1), TESTS,
                t -> List.of(), ListScoreTest::rank, TARGET);
        assertEquals(0.5, score.recovered(), 1e-9);
        assertEquals(0.25, score.gain(), 0.03);
    }
}
