package org.p2gx.maxodiff.html.results.rankchange;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer.ScoredTest;
import org.p2gx.maxodiff.core.analysis.PerformedTestEstimator;
import org.p2gx.maxodiff.core.analysis.RankChangeScorer;
import org.p2gx.maxodiff.core.analysis.SimpleTerm;
import org.p2gx.maxodiff.core.io.DataVersions;
import org.p2gx.maxodiff.core.model.PhenopacketData;
import org.p2gx.maxodiff.html.results.tleaf.TleafResults;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RankChangeReportTest {

    private static final SimpleTerm SEIZURE = SimpleTerm.fromStrings("HP:0001250", "Seizure");
    private static final TermId ATAXIA = TermId.of("HP:0001251");
    private static final TermId GAIT = TermId.of("MAXO:0000001");
    private static final TermId EEG = TermId.of("MAXO:0000002");

    private static ScoredTest test(TermId id, double rankChange, boolean performed) {
        return new ScoredTest(id, new RankChangeScorer.Result(rankChange, 0.5),
                new PerformedTestEstimator.Estimate(performed ? 0.95 : 0,
                        performed ? List.of(SEIZURE.tid()) : List.of()), false, performed);
    }

    private static RankChangeReport report(boolean showAll) {
        var sample = new PhenopacketData("patient", List.of(SEIZURE), List.of(), List.of(), List.of(), false);
        var diseases = List.of(
                new RankChangeReport.Disease("OMIM:000001", "first disease", Map.of(SEIZURE.tid(), 0.9)),
                new RankChangeReport.Disease("OMIM:000002", "second disease", Map.of(ATAXIA, 0.75)));
        return RankChangeReport.of(sample, List.of(test(GAIT, 2, false), test(EEG, 1, true)),
                Map.of(GAIT, Set.of(ATAXIA, SEIZURE.tid()), EEG, Set.of(SEIZURE.tid())), diseases,
                new RankChangeReport.Run("2026-01-02", 2000, showAll, false,
                        new DataVersions("hpo-release", "hpoa-release", "annotation-release")),
                id -> id.equals(GAIT) ? "gait assessment" : "electroencephalography",
                id -> id.equals(ATAXIA) ? "Ataxia" : "Seizure");
    }

    @Test
    void aBoxShowsOnlyUnrecordedFindingsAndDiseasesThatHaveThem() {
        RankChangeReport.Detail detail = report(false).details().getFirst();
        assertEquals(List.of(new RankChangeReport.Finding("HP:0001251", "Ataxia")), detail.findings());
        assertEquals(1, detail.rows().size());
        assertEquals(2, detail.rows().getFirst().rank());
        assertEquals("75%", detail.rows().getFirst().cells().getFirst().text());
    }

    @Test
    void probablyPerformedTestsAreListedSeparatelyUnlessAllAreShown() {
        assertEquals(1, report(false).tests().size());
        assertEquals("electroencephalography", report(false).hidden().getFirst().label());
        assertEquals(2, report(true).tests().size());
        assertTrue(report(true).hidden().isEmpty());
    }

    @Test
    void theTemplateRenders() {
        String html = TleafResults.writeRankChangeHtml(report(false));
        assertTrue(html.contains("gait assessment"));
        assertTrue(html.contains("Ataxia"));
        assertTrue(html.contains("Left out: probably performed already"));
        assertTrue(html.contains("Suggested next tests"));
        assertTrue(html.contains("Current differential diagnosis"));
        assertTrue(html.contains("https://hpo.jax.org/browse/disease/OMIM:000001"));
    }

    @Test
    void onlyTheServerReportLinksToANewAnalysis() {
        assertFalse(TleafResults.writeRankChangeHtml(report(false)).contains("New analysis"));
        assertTrue(TleafResults.writeRankChangeHtml(report(false), true).contains("New analysis"));
    }
}
