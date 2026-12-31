package org.p2gx.maxodiff.cli.benchmarking;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MaskingStudyTest {

    private static final SimpleTerm SEIZURE = SimpleTerm.fromStrings("HP:0001250", "Seizure");
    private static final SimpleTerm ATAXIA = SimpleTerm.fromStrings("HP:0001251", "Ataxia");
    private static final SimpleTerm TREMOR = SimpleTerm.fromStrings("HP:0001337", "Tremor");

    private static MaskedCase masked(String test, List<SimpleTerm> kept, List<SimpleTerm> removed) {
        var sample = new PhenopacketData("patient", kept, List.of(), List.of(), List.of(), false);
        return new MaskedCase(sample, TermId.of(test), removed, List.of());
    }

    // one of three findings removed, and two of three
    private static final MaskedCase SMALL =
            masked("MAXO:0000001", List.of(SEIZURE, ATAXIA), List.of(TREMOR));
    private static final MaskedCase LARGE =
            masked("MAXO:0000002", List.of(SEIZURE), List.of(ATAXIA, TREMOR));

    @Test
    void aCaseThatLosesTooMuchIsNotUsed() {
        for (int seed = 0; seed < 5; seed++) {
            assertEquals(Optional.of(SMALL), MaskingStudy.choose(List.of(LARGE, SMALL), m -> 1, new Random(seed)));
        }
    }

    @Test
    void theDiagnosisMustStillBeAmongTheLeadingDiseases() {
        assertTrue(MaskingStudy.choose(List.of(SMALL), m -> 21, new Random(1)).isEmpty());
        assertTrue(MaskingStudy.choose(List.of(SMALL), m -> 20, new Random(1)).isPresent());
    }

    @Test
    void randomListsAreDrawnFromSpecificTestsThatCanDetectSomething() {
        TermId eeg = TermId.of("MAXO:0000001");
        TermId neurologist = TermId.of("MAXO:0000002");
        TermId unrelated = TermId.of("MAXO:0000003");
        var tests = Map.of(eeg, Set.of(SEIZURE.tid()), neurologist, Set.of(SEIZURE.tid()),
                unrelated, Set.of(TREMOR.tid()));

        var candidates = MaskingStudy.candidates(tests, List.of(Map.of(SEIZURE.tid(), 0.5)), neurologist::equals);

        assertEquals(List.of(eeg), candidates);
    }
}
