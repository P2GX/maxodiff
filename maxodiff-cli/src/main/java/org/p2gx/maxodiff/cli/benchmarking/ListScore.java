package org.p2gx.maxodiff.cli.benchmarking;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.*;
import java.util.function.Function;

/**
 * What a list of proposed tests achieves in a masked case.
 *
 * @param recovered share of the removed observed findings that the listed tests detect
 * @param gain      change in 1/rank of the correct diagnosis after adding those findings back
 */
public record ListScore(double recovered, double gain) {

    /**
     * @param masked   the case
     * @param proposed the tests of the list
     * @param tests    for each MAxO term, the findings the test can detect
     */
    public static ListScore of(MaskedCase masked, List<TermId> proposed, Map<TermId, Set<TermId>> tests,
                               Function<TermId, ? extends Iterable<TermId>> ancestors,
                               Function<PhenopacketData, List<DifferentialDiagnosis>> ranking,
                               TermId diagnosis) {
        // all tests of the list are done, so their findings are revealed together
        Set<TermId> detected = new HashSet<>();
        proposed.forEach(test -> detected.addAll(tests.getOrDefault(test, Set.of())));
        MaskingOutcome outcome = MaskingOutcome.of(masked, detected, ancestors, ranking, diagnosis);
        return new ListScore((double) outcome.revealed() / masked.removedObserved().size(), outcome.gain());
    }

    /**
     * The mean over lists of tests drawn at random, without repeating a test within a list.
     *
     * @param candidates the tests to draw from
     * @param size       tests in a list; fewer if there are not that many candidates
     * @param draws      number of lists
     * @param random     seeded, so that the lists can be repeated
     */
    public static ListScore ofRandomLists(MaskedCase masked, List<TermId> candidates, int size, int draws,
                                          Random random, Map<TermId, Set<TermId>> tests,
                                          Function<TermId, ? extends Iterable<TermId>> ancestors,
                                          Function<PhenopacketData, List<DifferentialDiagnosis>> ranking,
                                          TermId diagnosis) {
        List<TermId> shuffled = new ArrayList<>(candidates);
        double recovered = 0;
        double gain = 0;
        for (int i = 0; i < draws; i++) {
            Collections.shuffle(shuffled, random);
            ListScore score = of(masked, shuffled.subList(0, Math.min(size, shuffled.size())), tests,
                    ancestors, ranking, diagnosis);
            recovered += score.recovered();
            gain += score.gain();
        }
        return new ListScore(recovered / draws, gain / draws);
    }
}
