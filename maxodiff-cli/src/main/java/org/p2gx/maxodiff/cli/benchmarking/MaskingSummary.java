package org.p2gx.maxodiff.cli.benchmarking;

import java.util.*;

/** Averages the scores of each method over all cases, and compares each method with the random lists. */
public final class MaskingSummary {

    public static final String RANDOM = "random";

    /**
     * @param cases        number of cases
     * @param recovered    mean share of the removed findings that were recovered
     * @param gain         mean change in 1/rank of the correct diagnosis
     * @param vsRandom     mean difference in gain from the random lists of the same case
     * @param halfInterval half width of the 95% confidence interval of {@code vsRandom}
     */
    public record Row(String method, int cases, double recovered, double gain,
                      double vsRandom, double halfInterval) {
    }

    // for each case, the score of each method
    private final List<Map<String, ListScore>> all = new ArrayList<>();
    private final List<Map<String, ListScore>> notFirst = new ArrayList<>();

    /**
     * @param rankWithout rank of the correct diagnosis in the masked case
     * @param scores      the score of each method, including {@link #RANDOM}
     */
    public void add(double rankWithout, Map<String, ListScore> scores) {
        if (!scores.containsKey(RANDOM)) {
            throw new IllegalArgumentException("no score of the random lists");
        }
        all.add(new LinkedHashMap<>(scores));
        if (rankWithout > 1) {
            notFirst.add(all.getLast());
        }
    }

    public List<Row> allCases() {
        return rows(all);
    }

    /** @return the rows for the cases in which the correct diagnosis could still move up */
    public List<Row> casesNotRankedFirst() {
        return rows(notFirst);
    }

    private static List<Row> rows(List<Map<String, ListScore>> cases) {
        if (cases.isEmpty()) {
            return List.of();
        }
        int n = cases.size();
        return cases.getFirst().keySet().stream().map(method -> {
            double recovered = cases.stream().mapToDouble(c -> c.get(method).recovered()).average().orElseThrow();
            double gain = cases.stream().mapToDouble(c -> c.get(method).gain()).average().orElseThrow();
            double[] differences = cases.stream()
                    .mapToDouble(c -> c.get(method).gain() - c.get(RANDOM).gain())
                    .toArray();
            double mean = Arrays.stream(differences).average().orElseThrow();
            double squares = Arrays.stream(differences).map(d -> (d - mean) * (d - mean)).sum();
            double halfInterval = n < 2 ? Double.NaN : 1.96 * Math.sqrt(squares / (n - 1) / n);
            return new Row(method, n, recovered, gain, mean, halfInterval);
        }).toList();
    }
}
