package org.p2gx.maxodiff.cli.benchmarking;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MaskedCaseTest {

    private static final TermId MRI = TermId.of("MAXO:0000001");
    private static final SimpleTerm ATROPHY = SimpleTerm.fromStrings("HP:0012444", "Brain atrophy");
    private static final SimpleTerm CEREBELLAR_ATROPHY = SimpleTerm.fromStrings("HP:0001272", "Cerebellar atrophy");
    private static final SimpleTerm SEIZURE = SimpleTerm.fromStrings("HP:0001250", "Seizure");
    private static final SimpleTerm ATAXIA = SimpleTerm.fromStrings("HP:0001251", "Ataxia");

    private static final PhenopacketData PATIENT = new PhenopacketData("patient",
            List.of(CEREBELLAR_ATROPHY, SEIZURE), List.of(ATROPHY, ATAXIA),
            List.of(TermId.of("OMIM:100000")), List.of(), false);

    /** MRI detects brain atrophy; cerebellar atrophy is a subterm of it. */
    private static Optional<MaskedCase> mask(int minRemoved, int minRemaining) {
        return MaskedCase.mask(PATIENT, MRI, Set.of(ATROPHY.tid()),
                t -> t.equals(CEREBELLAR_ATROPHY.tid()) ? List.of(ATROPHY.tid()) : List.of(),
                minRemoved, minRemaining);
    }

    @Test
    void removesWhatTheTestDetectsIncludingSubterms() {
        MaskedCase masked = mask(1, 1).orElseThrow();
        assertEquals(List.of(SEIZURE), masked.sample().observed());
        assertEquals(List.of(ATAXIA), masked.sample().excluded());
        assertEquals(List.of(CEREBELLAR_ATROPHY), masked.removedObserved());
        assertEquals(List.of(ATROPHY), masked.removedExcluded());
        assertEquals(PATIENT.diseaseIds(), masked.sample().diseaseIds());
    }

    @Test
    void aCaseWithTooFewFindingsIsNotUsed() {
        assertTrue(mask(2, 1).isEmpty());   // only one observed finding to remove
        assertTrue(mask(1, 2).isEmpty());   // only one observed finding would remain
    }

    @Test
    void revealingAddsBackOnlyWhatTheProposedTestDetects() {
        MaskedCase masked = mask(1, 1).orElseThrow();

        PhenopacketData revealed = masked.reveal(Set.of(CEREBELLAR_ATROPHY.tid()), t -> List.of());
        assertEquals(List.of(SEIZURE, CEREBELLAR_ATROPHY), revealed.observed());
        assertEquals(List.of(ATAXIA), revealed.excluded());   // brain atrophy stays removed

        PhenopacketData nothing = masked.reveal(Set.of(SEIZURE.tid()), t -> List.of());
        assertEquals(masked.sample().observed(), nothing.observed());
    }
}
