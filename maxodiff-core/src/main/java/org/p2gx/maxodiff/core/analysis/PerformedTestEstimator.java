package org.p2gx.maxodiff.core.analysis;

import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.*;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Estimates the probability that a test was already performed, from the findings in the patient's record that the
 * test can detect.
 * <p>
 * For a disease in which a finding has frequency f, the finding is recorded as present with probability f if the
 * test was performed and q&middot;f if not, and as excluded with probability 1-f or q&middot;(1-f). So a finding
 * that the disease predicts but that is not recorded counts against the test. The likelihoods are averaged over the
 * candidate diseases with weights 1/rank. Findings are treated as independent.
 * <p>
 * Make one object per patient, then call {@link #estimate} once for each test.
 */
public final class PerformedTestEstimator {

    /** Frequencies are limited to this range, so that one unrecorded finding can never decide alone. */
    private static final double MIN_FREQUENCY = 0.01;
    private static final double MAX_FREQUENCY = 0.95;

    /**
     * @param probability probability that the test was performed
     * @param supporting  the observed or excluded findings that the test can detect
     */
    public record Estimate(double probability, List<TermId> supporting) {
    }

    private final List<Map<TermId, Double>> diseases;
    private final Set<TermId> observed;
    private final Set<TermId> excluded;
    private final Function<TermId, ? extends Iterable<TermId>> ancestors;
    private final ToDoubleFunction<TermId> q;
    private final double prior;

    /**
     * @param diseases  for each candidate disease, its findings with their frequencies, most likely disease first
     * @param observed  the patient's observed findings
     * @param excluded  the patient's excluded findings
     * @param ancestors the ancestors of an HPO term, not including the term itself
     * @param q         for a finding, how likely it is to be recorded without the test, relative to with it
     * @param prior     probability that a test was performed, before looking at the findings
     */
    public PerformedTestEstimator(List<Map<TermId, Double>> diseases, Collection<TermId> observed,
                                  Collection<TermId> excluded,
                                  Function<TermId, ? extends Iterable<TermId>> ancestors,
                                  ToDoubleFunction<TermId> q, double prior) {
        if (!(prior > 0 && prior < 1)) {
            throw new IllegalArgumentException("prior must be between 0 and 1 but was " + prior);
        }
        if (diseases.isEmpty()) {
            throw new IllegalArgumentException("need at least one disease");
        }
        this.diseases = List.copyOf(diseases);
        this.observed = new TreeSet<>(observed);
        this.excluded = new TreeSet<>(excluded);
        this.ancestors = ancestors;
        this.q = q;
        this.prior = prior;
    }

    /**
     * A finding that many tests can detect says little about any one of them: with n such tests,
     * q = 1 - (1 - qSingle) / n.
     *
     * @param qSingle q for a finding that only one test can detect
     * @param tests   for each test, the findings it can detect
     */
    public static ToDoubleFunction<TermId> sharedAmongTests(
            double qSingle, Collection<? extends Set<TermId>> tests,
            Function<TermId, ? extends Iterable<TermId>> ancestors) {
        Map<TermId, Double> cache = new ConcurrentHashMap<>();
        return term -> cache.computeIfAbsent(term, t -> {
            long n = tests.stream().filter(test -> detects(test, t, ancestors)).count();
            return 1 - (1 - qSingle) / Math.max(1, n);
        });
    }

    /** @param testTerms all findings the test can detect */
    public Estimate estimate(Set<TermId> testTerms) {
        List<TermId> present = observed.stream().filter(t -> detects(testTerms, t, ancestors)).toList();
        List<TermId> absent = excluded.stream().filter(t -> detects(testTerms, t, ancestors)).toList();
        List<TermId> supporting = new ArrayList<>(present);
        supporting.addAll(absent);
        // without a supporting finding there is no reason to think that the test was performed
        if (supporting.isEmpty()) {
            return new Estimate(0, List.of());
        }

        double[] performed = new double[diseases.size()];
        double[] notPerformed = new double[diseases.size()];
        for (int d = 0; d < diseases.size(); d++) {
            double[] logs = logLikelihoods(diseases.get(d), testTerms, present, absent);
            double logWeight = -Math.log(d + 1);
            performed[d] = logWeight + logs[0];
            notPerformed[d] = logWeight + logs[1];
        }
        double logOdds = Math.log(prior / (1 - prior)) + logSum(performed) - logSum(notPerformed);
        return new Estimate(1 / (1 + Math.exp(-logOdds)), List.copyOf(supporting));
    }

    /** A patient finding counts for a test that detects it or a broader term. */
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

    /** @return the log likelihood of the record for one disease, with and without the test */
    private double[] logLikelihoods(Map<TermId, Double> disease, Set<TermId> testTerms,
                                    List<TermId> present, List<TermId> absent) {
        double with = 0;
        double without = 0;
        Set<TermId> recorded = new HashSet<>();   // findings of the disease that a patient finding accounts for
        Set<TermId> implied = new HashSet<>();    // broader findings of the disease, which then count neither way

        for (TermId term : present) {
            TermId match = disease.containsKey(term) ? term : null;
            for (TermId ancestor : ancestors.apply(term)) {
                if (!disease.containsKey(ancestor) || !testTerms.contains(ancestor)) {
                    continue;
                }
                implied.add(ancestor);
                if (match == null) {
                    match = ancestor;
                }
            }
            double f = clamp(match == null ? 0 : disease.get(match));
            if (match != null) {
                recorded.add(match);
            }
            with += Math.log(f);
            without += Math.log(q.applyAsDouble(term) * f);
        }
        for (TermId term : absent) {
            double f = clamp(disease.getOrDefault(term, 0.0));
            recorded.add(term);
            with += Math.log(1 - f);
            without += Math.log(q.applyAsDouble(term) * (1 - f));
        }
        for (TermId term : new TreeSet<>(testTerms)) {
            if (!disease.containsKey(term) || recorded.contains(term) || implied.contains(term)
                    || hasAncestorIn(term, absent)) {
                continue;
            }
            double f = clamp(disease.get(term));
            with += Math.log(1 - f);
            without += Math.log(1 - q.applyAsDouble(term) * f);
        }
        return new double[]{with, without};
    }

    /** Excluding a finding also excludes its subterms. */
    private boolean hasAncestorIn(TermId term, List<TermId> others) {
        for (TermId ancestor : ancestors.apply(term)) {
            if (others.contains(ancestor)) {
                return true;
            }
        }
        return false;
    }

    private static double clamp(double f) {
        return Math.clamp(f, MIN_FREQUENCY, MAX_FREQUENCY);
    }

    private static double logSum(double[] logs) {
        double max = Arrays.stream(logs).max().orElseThrow();
        return max + Math.log(Arrays.stream(logs).map(l -> Math.exp(l - max)).sum());
    }
}