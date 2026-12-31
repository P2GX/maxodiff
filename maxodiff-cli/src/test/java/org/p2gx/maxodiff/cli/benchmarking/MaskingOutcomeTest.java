package org.p2gx.maxodiff.cli.benchmarking;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MaskingOutcomeTest {

    private static final TermId TARGET = TermId.of("OMIM:100000");
    private static final TermId OTHER = TermId.of("OMIM:200000");
    private static final SimpleTerm SEIZURE = SimpleTerm.fromStrings("HP:0001250", "Seizure");
    private static final SimpleTerm ATROPHY = SimpleTerm.fromStrings("HP:0012444", "Brain atrophy");

    private static final MaskedCase MASKED = new MaskedCase(
            new PhenopacketData("patient", List.of(SEIZURE), List.of(), List.of(TARGET), List.of(), false),
            TermId.of("MAXO:0000001"), List.of(ATROPHY), List.of());

    /** The target comes second, unless brain atrophy is known. */
    private static List<DifferentialDiagnosis> rank(PhenopacketData sample) {
        double target = sample.observed().contains(ATROPHY) ? 3 : 1;
        return List.of(DifferentialDiagnosis.of(OTHER, 2, 0), DifferentialDiagnosis.of(TARGET, target, 0));
    }

    private static MaskingOutcome outcome(Set<TermId> testTerms) {
        return MaskingOutcome.of(MASKED, testTerms, t -> List.of(), MaskingOutcomeTest::rank, TARGET);
    }

    @Test
    void aTestThatRevealsTheFindingMovesTheDiagnosisUp() {
        MaskingOutcome outcome = outcome(Set.of(ATROPHY.tid()));
        assertEquals(new MaskingOutcome(1, 2, 1), outcome);
        assertEquals(0.5, outcome.gain(), 1e-9);
    }

    @Test
    void aTestThatRevealsNothingGainsNothing() {
        assertEquals(0, outcome(Set.of(SEIZURE.tid())).gain(), 1e-9);
    }

    @Test
    void tiedDiseasesShareTheirRank() {
        var tied = List.of(DifferentialDiagnosis.of(OTHER, 1, 0), DifferentialDiagnosis.of(TARGET, 1, 0));
        assertEquals(OptionalDouble.of(1.5), MaskingOutcome.rank(tied, TARGET));
        assertEquals(OptionalDouble.empty(), MaskingOutcome.rank(tied, TermId.of("OMIM:300000")));
    }
}
