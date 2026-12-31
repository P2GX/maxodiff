package org.p2gx.maxodiff.html.results.rankchange;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer.ScoredTest;
import org.p2gx.maxodiff.core.analysis.MaxoHpoTermIdMaps;
import org.p2gx.maxodiff.core.analysis.RankChangeScorer;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.diffdg.DDxEngine;
import org.p2gx.maxodiff.core.io.MdContext;
import org.p2gx.maxodiff.core.model.PhenopacketData;
import org.p2gx.maxodiff.html.results.rankchange.RankChangeReport.Disease;
import org.p2gx.maxodiff.html.results.rankchange.RankChangeReport.Finding;
import org.p2gx.maxodiff.core.analysis.TestProposer;
import org.p2gx.maxodiff.core.io.DataVersions;
import java.time.LocalDate;

import java.util.*;
import java.util.function.Function;

/** What the HTML report on the mean rank change shows, ready for the template. */
public record RankChangeReport(String sampleId, List<SimpleTerm> observed, List<SimpleTerm> excluded, int nDiseases,
                               List<Row> tests, List<Detail> details, List<Hidden> hidden,
                               List<Disease> diseases, Run run) {

    /** Tests with a box of their own. */
    static final int N_DETAILED = 10;
    /** Findings and diseases shown in a box. */
    static final int N_FINDINGS = 12;
    static final int N_ROWS = 10;

    /** Tests in the overview before the rest is folded away. */
    static final int N_OVERVIEW = 20;

    /** When and how the report was made. */
    public record Run(String date, int draws, boolean showAll, boolean includeGeneral, DataVersions versions) {
    }

    public List<Row> topTests() {
        return tests.subList(0, Math.min(N_OVERVIEW, tests.size()));
    }

    public List<Row> otherTests() {
        return tests.subList(topTests().size(), tests.size());
    }

    /** A candidate disease; the list given to {@link #of} is ordered by rank. */
    public record Disease(String id, String label, Map<TermId, Double> frequencies) {
    }

    /** One line of the overview; {@code width} is the length of the bar in percent. */
    public record Row(int position, String maxoId, String label, String rankChange, double width,
                      String expectedFindings, boolean probablyPerformed, String recorded) {
    }

    /** The findings that one test could reveal (columns) in the leading diseases (rows). */
    public record Detail(int position, String label, List<Finding> findings, List<DiseaseRow> rows,
                         int moreFindings) {
    }

    public record Finding(String id, String label) {
    }

    public record DiseaseRow(int rank, String label, List<Cell> cells) {
    }

    /** {@code text} is empty if the disease is not annotated with the finding. */
    public record Cell(String text, String style) {
    }

    /** A test that is left out because it was probably performed. */
    public record Hidden(String label, String probability, String recorded) {
    }

    /**
     * @param scored    all tests, the highest mean rank change first
     * @param testTerms for each MAxO term, the findings the test can detect
     * @param diseases  the leading diseases, best first
     */
    public static RankChangeReport of(PhenopacketData sample, List<ScoredTest> scored,
                                      Map<TermId, Set<TermId>> testTerms, List<Disease> diseases,
                                      Run run,
                                      Function<TermId, String> maxoLabel, Function<TermId, String> hpoLabel) {
        List<ScoredTest> proposed = scored.stream()
                .filter(t -> t.isProposed(run.showAll(), run.includeGeneral()))
                .filter(t -> t.rank().meanRankChange() > 0)
                .toList();
        double highest = proposed.isEmpty() ? 1 : proposed.getFirst().rank().meanRankChange();

        Set<TermId> known = new HashSet<>();
        sample.observed().forEach(t -> known.add(t.tid()));
        sample.excluded().forEach(t -> known.add(t.tid()));

        List<Row> rows = new ArrayList<>();
        List<Detail> details = new ArrayList<>();
        for (ScoredTest test : proposed) {
            int position = rows.size() + 1;
            String label = maxoLabel.apply(test.maxoId());
            rows.add(new Row(position, test.maxoId().getValue(), label,
                    format("%.1f", test.rank().meanRankChange()),
                    100 * test.rank().meanRankChange() / highest,
                    format("%.1f", test.rank().meanFindings()),
                    test.probablyPerformed(), recorded(test, hpoLabel)));
            if (position <= N_DETAILED) {
                details.add(detail(position, label, testTerms.getOrDefault(test.maxoId(), Set.of()),
                        known, diseases, hpoLabel));
            }
        }
        List<Hidden> hidden = run.showAll() ? List.of() : scored.stream()
                .filter(t -> t.probablyPerformed() && (run.includeGeneral() || !t.general()))
                .map(t -> new Hidden(maxoLabel.apply(t.maxoId()),
                        format("%.2f", t.performed().probability()), recorded(t, hpoLabel)))
                .toList();
        return new RankChangeReport(sample.sampleId(), sample.observed(), sample.excluded(), diseases.size(),
                rows, details, hidden, diseases, run);
    }

    private static Detail detail(int position, String label, Set<TermId> testTerms, Set<TermId> known,
                                 List<Disease> diseases, Function<TermId, String> hpoLabel) {
        // how much a finding is expected, with the diseases weighted by 1/rank as in the score
        Map<TermId, Double> expected = new HashMap<>();
        for (int d = 0; d < diseases.size(); d++) {
            double weight = 1.0 / (d + 1);
            diseases.get(d).frequencies().forEach((term, f) -> {
                if (testTerms.contains(term) && !known.contains(term)) {
                    expected.merge(term, weight * f, Double::sum);
                }
            });
        }
        List<TermId> findings = expected.keySet().stream()
                .sorted(Comparator.<TermId>comparingDouble(expected::get).reversed()
                        .thenComparing(TermId::getValue))
                .limit(N_FINDINGS)
                .toList();

        List<DiseaseRow> rows = new ArrayList<>();
        for (int d = 0; d < diseases.size() && rows.size() < N_ROWS; d++) {
            Map<TermId, Double> frequencies = diseases.get(d).frequencies();
            if (findings.stream().anyMatch(frequencies::containsKey)) {
                rows.add(new DiseaseRow(d + 1, diseases.get(d).label(),
                        findings.stream().map(t -> cell(frequencies.get(t))).toList()));
            }
        }
        return new Detail(position, label,
                findings.stream().map(t -> new Finding(t.getValue(), hpoLabel.apply(t))).toList(),
                rows, expected.size() - findings.size());
    }

    private static Cell cell(Double frequency) {
        if (frequency == null) {
            return new Cell("", "");
        }
        String colour = frequency > 0.6 ? "#fff" : "#0b0b0b";
        return new Cell(format("%.0f%%", 100 * frequency),
                format("background: rgba(42,120,214,%.2f); color: %s", 0.08 + 0.92 * frequency, colour));
    }

    private static String recorded(ScoredTest test, Function<TermId, String> hpoLabel) {
        return String.join(", ", test.performed().supporting().stream().map(hpoLabel).toList());
    }

    private static String format(String pattern, Object... values) {
        return String.format(Locale.ROOT, pattern, values);
    }

    /**
     * Collects the names and disease data for the report.
     *
     * @param nDiseases the number of diseases that was used to score the tests
     * @param scored    all tests, the highest mean rank change first
     */
    public static RankChangeReport create(MdContext context, DDxEngine engine, int nDiseases,
                                        PhenopacketData sample, List<ScoredTest> scored,
                                        boolean showAll, boolean includeGeneral) {
        List<Disease> diseases = engine.run(sample).stream()   // best first
                .limit(nDiseases)
                .map(d -> context.resources().hpoDiseases().diseaseById(d.diseaseId()).orElseThrow())
                .map(d -> new Disease(d.id().getValue(), d.diseaseName(), RankChangeScorer.frequencies(d)))
                .toList();
        Run run = new Run(LocalDate.now().toString(), TestProposer.DRAWS, showAll, includeGeneral,
                context.resources().versions());
        return of(sample, scored,
                MaxoHpoTermIdMaps.getMaxoToHpoTermIdMap(context.resources().maxoAnnotsMap()),
                diseases, run,
                id -> context.biometadataService().maxoLabel(id.getValue()).orElse("unknown"),
                id -> context.biometadataService().hpoLabel(id).orElse(id.getValue()));
    }
}
