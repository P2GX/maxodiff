package org.p2gx.maxodiff.cli.util;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer.ScoredTest;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The table of proposed tests that the analyze command writes. */
public final class TestTable {

    private static final String HEADER = "rank\tmaxo_id\tmaxo_label\tmean_rank_change\texpected_findings\t"
            + "probably_performed\tsupporting_findings";

    private TestTable() {
    }

    /**
     * @param tests     all tests, the highest mean rank change first
     * @param maxoLabel label of a MAxO term
     * @param hpoLabel  label of an HPO term
     * @return the header and one tab-separated line for each proposed test that could move a disease
     */
    public static List<String> lines(List<ScoredTest> tests, boolean showAll, boolean includeGeneral,
                                     Function<TermId, String> maxoLabel, Function<TermId, String> hpoLabel) {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        tests.stream()
                .filter(t -> t.isProposed(showAll, includeGeneral))
                .filter(t -> t.rank().meanRankChange() > 0)
                .forEach(t -> lines.add(String.join("\t",
                        String.valueOf(lines.size()),
                        t.maxoId().getValue(),
                        maxoLabel.apply(t.maxoId()),
                        String.format(Locale.ROOT, "%.2f", t.rank().meanRankChange()),
                        String.format(Locale.ROOT, "%.1f", t.rank().meanFindings()),
                        t.probablyPerformed() ? "yes" : "no",
                        t.performed().supporting().stream().map(hpoLabel).collect(Collectors.joining("; ")))));
        return lines;
    }
}
