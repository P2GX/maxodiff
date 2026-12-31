package org.p2gx.maxodiff.cli.benchmarking;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * A patient as if one test had not been done: the findings that the test can detect are taken out of the record,
 * and kept so that they can be revealed again.
 *
 * @param sample          the patient without those findings
 * @param maskedTest      the test whose findings were removed
 * @param removedObserved the observed findings that were removed
 * @param removedExcluded the excluded findings that were removed
 */
public record MaskedCase(PhenopacketData sample, TermId maskedTest,
                         List<SimpleTerm> removedObserved, List<SimpleTerm> removedExcluded) {

    /**
     * @param original     the patient as published
     * @param test         the MAxO term to mask
     * @param testTerms    the findings the test can detect
     * @param ancestors    the ancestors of an HPO term, not including the term itself
     * @param minRemoved   observed findings that must be removed, so that there is something to find again
     * @param minRemaining observed findings that must remain, so that there is still a differential diagnosis
     * @return the masked case, or empty if the patient does not have enough findings for this
     */
    public static Optional<MaskedCase> mask(PhenopacketData original, TermId test, Set<TermId> testTerms,
                                            Function<TermId, ? extends Iterable<TermId>> ancestors,
                                            int minRemoved, int minRemaining) {
        Predicate<SimpleTerm> detectable = finding -> detects(testTerms, finding.tid(), ancestors);
        List<SimpleTerm> removedObserved = original.observed().stream().filter(detectable).toList();
        List<SimpleTerm> keptObserved = original.observed().stream().filter(detectable.negate()).toList();
        if (removedObserved.size() < minRemoved || keptObserved.size() < minRemaining) {
            return Optional.empty();
        }
        List<SimpleTerm> removedExcluded = original.excluded().stream().filter(detectable).toList();
        List<SimpleTerm> keptExcluded = original.excluded().stream().filter(detectable.negate()).toList();
        PhenopacketData sample = new PhenopacketData(original.sampleId(), keptObserved, keptExcluded,
                original.diseaseIds(), original.maxoProcedureIds(), true);
        return Optional.of(new MaskedCase(sample, test, removedObserved, removedExcluded));
    }

    /**
     * @param testTerms the findings that the proposed test can detect
     * @return the masked patient, with those removed findings added back that the proposed test can detect
     */
    public PhenopacketData reveal(Set<TermId> testTerms, Function<TermId, ? extends Iterable<TermId>> ancestors) {
        Predicate<SimpleTerm> detectable = finding -> detects(testTerms, finding.tid(), ancestors);
        List<SimpleTerm> observed = Stream.concat(sample.observed().stream(),
                removedObserved.stream().filter(detectable)).toList();
        List<SimpleTerm> excluded = Stream.concat(sample.excluded().stream(),
                removedExcluded.stream().filter(detectable)).toList();
        return new PhenopacketData(sample.sampleId(), observed, excluded,
                sample.diseaseIds(), sample.maxoProcedureIds(), true);
    }

    /** A test detects a finding if it detects the term itself or a broader term. */
    private static boolean detects(Set<TermId> testTerms, TermId finding,
                                   Function<TermId, ? extends Iterable<TermId>> ancestors) {
        if (testTerms.contains(finding)) {
            return true;
        }
        for (TermId ancestor : ancestors.apply(finding)) {
            if (testTerms.contains(ancestor)) {
                return true;
            }
        }
        return false;
    }
}
