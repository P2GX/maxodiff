package org.p2gx.maxodiff.core.analysis;

import org.monarchinitiative.phenol.annotations.formats.hpo.HpoDisease;
import org.monarchinitiative.phenol.annotations.formats.hpo.HpoDiseaseAnnotation;
import org.monarchinitiative.phenol.annotations.formats.hpo.HpoDiseases;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.diffdg.DDxEngine;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.util.*;
import java.util.function.Function;

/**
 * Expected mean change in disease rank after a test, with findings drawn at their HPOA frequencies.
 * <p>
 * Make one object per patient with {@link #forPatient}, then call {@link #score} once for each test.
 */
public final class RankChangeScorer {

    /**
     * @param meanRankChange mean number of places a disease moves
     * @param meanFindings   mean number of findings the test reveals
     */
    public record Result(double meanRankChange, double meanFindings) {
    }

    // the candidate diseases, most likely first; all arrays and lists use this order
    private final double[] baseSums;
    private final List<Map<TermId, Double>> frequencies;
    private final Set<TermId> known;
    private final Function<TermId, double[]> matches;
    private final Map<TermId, double[]> matchCache = new HashMap<>();
    private final int draws;
    private final long seed;

    /**
     * For tests; other callers use {@link #forPatient}.
     *
     * @param baseSums    per disease: summed matches of the patient's observed terms
     * @param frequencies per disease: its findings and their frequencies
     * @param known       findings already observed or excluded in the patient
     * @param matches     for a finding: its best match in each disease
     */
    RankChangeScorer(double[] baseSums, List<Map<TermId, Double>> frequencies, Set<TermId> known,
                     Function<TermId, double[]> matches, int draws, long seed) {
        if (baseSums.length == 0 || frequencies.size() != baseSums.length) {
            throw new IllegalArgumentException("need one sum and one frequency map for each disease");
        }
        if (draws < 1) {
            throw new IllegalArgumentException("draws must be at least 1 but was " + draws);
        }
        this.baseSums = baseSums.clone();
        this.frequencies = List.copyOf(frequencies);
        this.known = Set.copyOf(known);
        this.matches = matches;
        this.draws = draws;
        this.seed = seed;
    }

    /**
     * Ranks the diseases for the patient and collects what is needed to score tests.
     *
     * @param nDiseases number of top-ranked diseases to consider
     * @param draws     number of random draws per test
     * @param seed      the same seed gives the same scores
     */
    public static RankChangeScorer forPatient(PhenopacketData sample, DDxEngine engine, HpoDiseases hpoDiseases,
                                              int nDiseases, int draws, long seed) {
        List<DifferentialDiagnosis> top = engine.run(sample).stream().limit(nDiseases).toList();   // best first
        List<TermId> ids = top.stream().map(DifferentialDiagnosis::diseaseId).toList();

        // the Phenomizer score is a mean over the observed terms; turn it back into a sum
        int nObserved = sample.observed().size();
        double[] baseSums = top.stream().mapToDouble(d -> d.score() * nObserved).toArray();

        List<Map<TermId, Double>> frequencies = ids.stream()
                .map(id -> frequencies(hpoDiseases.diseaseById(id).orElseThrow()))
                .toList();

        Set<TermId> known = new HashSet<>();
        sample.observed().forEach(t -> known.add(t.tid()));
        sample.excluded().forEach(t -> known.add(t.tid()));

        // the score of a patient with a single term is that term's best match in each disease
        Function<TermId, double[]> matches = term -> {
            PhenopacketData single = new PhenopacketData(sample.sampleId(), List.of(new SimpleTerm(term, "")),
                    List.of(), sample.diseaseIds(), sample.maxoProcedureIds(), false);
            Map<TermId, Double> scores = new HashMap<>();
            engine.run(single, ids).forEach(d -> scores.put(d.diseaseId(), d.score()));
            return ids.stream().mapToDouble(scores::get).toArray();   // back into rank order
        };
        return new RankChangeScorer(baseSums, frequencies, known, matches, draws, seed);
    }

    /** @return the findings of a disease with their frequencies; findings annotated as absent are left out */
    public static Map<TermId, Double> frequencies(HpoDisease disease) {
        Map<TermId, Double> frequencies = new HashMap<>();
        for (HpoDiseaseAnnotation annotation : disease.annotations()) {
            if (annotation.isPresent()) {
                frequencies.merge(annotation.id(), (double) annotation.frequency(), Math::max);
            }
        }
        return frequencies;
    }

    /**
     * Scores one test.
     *
     * @param testTerms all HPO terms the test can detect; those already known in the patient are skipped here
     */
    public Result score(Collection<TermId> testTerms) {
        int n = baseSums.length;
        // only unknown findings that some disease has; sorted, so that a seed gives a repeatable result
        List<TermId> terms = new TreeSet<>(testTerms).stream()
                .filter(t -> !known.contains(t))
                .filter(t -> frequencies.stream().anyMatch(f -> f.containsKey(t)))
                .toList();
        if (terms.isEmpty()) {
            return new Result(0, 0);
        }
        double[][] match = terms.stream()
                .map(t -> matchCache.computeIfAbsent(t, matches))   // many tests share terms
                .toArray(double[][]::new);
        double[][] frequency = new double[n][terms.size()];
        for (int d = 0; d < n; d++) {
            for (int h = 0; h < terms.size(); h++) {
                frequency[d][h] = frequencies.get(d).getOrDefault(terms.get(h), 0.0);
            }
        }

        Random random = new Random(seed);
        double[] sums = new double[n];
        double change = 0;
        long nFindings = 0;
        for (int draw = 0; draw < draws; draw++) {
            int truth = drawDisease(random);
            System.arraycopy(baseSums, 0, sums, 0, n);
            for (int h = 0; h < terms.size(); h++) {
                if (random.nextDouble() < frequency[truth][h]) {
                    nFindings++;
                    for (int d = 0; d < n; d++) {
                        sums[d] += match[h][d];
                    }
                }
            }
            change += totalRankChange(sums);
        }
        return new Result(change / draws / n, (double) nFindings / draws);
    }

    /** @return the index of a disease, drawn with probability proportional to 1/rank */
    private int drawDisease(Random random) {
        int n = baseSums.length;
        double totalWeight = 0;
        for (int d = 0; d < n; d++) {
            totalWeight += 1.0 / (d + 1);
        }
        double pick = random.nextDouble() * totalWeight;
        int d = 0;
        while (d < n - 1 && (pick -= 1.0 / (d + 1)) >= 0) {
            d++;
        }
        return d;
    }

    /** @return the places moved, summed over diseases; ties keep their initial order */
    private static int totalRankChange(double[] sums) {
        int total = 0;
        for (int d = 0; d < sums.length; d++) {
            int newRank = 0;
            for (int other = 0; other < sums.length; other++) {
                if (sums[other] > sums[d] || (sums[other] == sums[d] && other < d)) {
                    newRank++;
                }
            }
            total += Math.abs(newRank - d);
        }
        return total;
    }
}