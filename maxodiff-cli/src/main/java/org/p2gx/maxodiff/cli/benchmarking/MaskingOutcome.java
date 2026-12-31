package org.p2gx.maxodiff.cli.benchmarking;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;

/**
 * What a proposed test achieves in a masked case.
 *
 * @param revealed   number of removed observed findings that the proposed test detects
 * @param rankBefore rank of the correct diagnosis without the removed findings
 * @param rankAfter  its rank after adding the revealed findings back
 */
public record MaskingOutcome(int revealed, double rankBefore, double rankAfter) {

    /** @return the change in 1/rank; positive if the correct diagnosis moved up */
    public double gain() {
        return 1 / rankAfter - 1 / rankBefore;
    }

    /**
     * @param masked    the case
     * @param testTerms the findings that the proposed test can detect
     * @param ancestors the ancestors of an HPO term, not including the term itself
     * @param ranking   the differential diagnosis of a patient
     * @param diagnosis the correct diagnosis
     */
    public static MaskingOutcome of(MaskedCase masked, Set<TermId> testTerms,
                                    Function<TermId, ? extends Iterable<TermId>> ancestors,
                                    Function<PhenopacketData, List<DifferentialDiagnosis>> ranking,
                                    TermId diagnosis) {
        PhenopacketData after = masked.reveal(testTerms, ancestors);
        int revealed = after.observed().size() - masked.sample().observed().size();
        double rankBefore = rank(ranking.apply(masked.sample()), diagnosis)
                .orElseThrow(() -> new IllegalArgumentException(diagnosis + " is not in the differential diagnosis"));
        double rankAfter = revealed == 0 ? rankBefore : rank(ranking.apply(after), diagnosis).orElseThrow();
        return new MaskingOutcome(revealed, rankBefore, rankAfter);
    }

    /**
     * @return the rank of a disease, 1 being the best; tied diseases share the mean of their ranks, so that the
     * order of the list does not matter
     */
    static OptionalDouble rank(List<DifferentialDiagnosis> diagnoses, TermId disease) {
        OptionalDouble score = diagnoses.stream()
                .filter(d -> d.diseaseId().equals(disease))
                .mapToDouble(DifferentialDiagnosis::score)
                .findFirst();
        if (score.isEmpty()) {
            return OptionalDouble.empty();
        }
        double s = score.getAsDouble();
        long higher = diagnoses.stream().filter(d -> d.score() > s).count();
        long tied = diagnoses.stream().filter(d -> d.score() == s).count();   // includes the disease itself
        return OptionalDouble.of(higher + (tied + 1) / 2.0);
    }
}
