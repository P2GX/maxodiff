package org.p2gx.maxodiff.cli.benchmarking;

import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** The rules of the masking benchmark: which masked cases are used, and which tests a random list is drawn from. */
public final class MaskingStudy {

    /** Masking may remove at most this share of the observed findings, so that the case stays recognisable. */
    static final double MAX_REMOVED_SHARE = 1.0 / 3;
    /** The correct diagnosis must still be among the diseases that maxodiff looks at. */
    static final int MAX_RANK = 20;

    private MaskingStudy() {
    }

    /**
     * Picks one masked case of a patient at random among those that can be used.
     *
     * @param masked      the patient with each maskable test masked, in any order
     * @param rankWithout rank of the correct diagnosis in a masked case; only called as often as needed
     * @param random      seeded, so that the choice can be repeated
     */
    public static Optional<MaskedCase> choose(List<MaskedCase> masked, ToDoubleFunction<MaskedCase> rankWithout,
                                              Random random) {
        List<MaskedCase> shuffled = new ArrayList<>(masked);
        shuffled.sort(Comparator.comparing(m -> m.maskedTest().getValue()));
        Collections.shuffle(shuffled, random);
        return shuffled.stream()
                .filter(m -> removedShare(m) <= MAX_REMOVED_SHARE + 1e-9)
                .filter(m -> rankWithout.applyAsDouble(m) <= MAX_RANK)
                .findFirst();
    }

    private static double removedShare(MaskedCase masked) {
        int removed = masked.removedObserved().size();
        return (double) removed / (removed + masked.sample().observed().size());
    }

    /**
     * @param tests    for each MAxO term, the findings the test can detect
     * @param diseases the findings of the leading diseases with their frequencies
     * @param general  tests that are never proposed
     * @return the specific tests that can detect a finding of one of the diseases, sorted by ID
     */
    public static List<TermId> candidates(Map<TermId, Set<TermId>> tests, List<Map<TermId, Double>> diseases,
                                          Predicate<TermId> general) {
        return tests.entrySet().stream()
                .filter(e -> !general.test(e.getKey()))
                .filter(e -> e.getValue().stream().anyMatch(t -> diseases.stream().anyMatch(d -> d.containsKey(t))))
                .map(Map.Entry::getKey)
                .sorted(Comparator.comparing(TermId::getValue))
                .toList();
    }
}
