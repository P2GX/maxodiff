package org.p2gx.maxodiff.core.analysis;

import org.monarchinitiative.phenol.annotations.formats.hpo.HpoDiseases;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.diffdg.DDxEngine;
import org.p2gx.maxodiff.core.io.MdContext;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * Scores the diagnostic tests for patients. Make one object per run, which loads what all patients share, then call
 * {@link #score} once for each patient.
 */
public final class TestProposer {

    public static final int DRAWS = 2000;
    public static final double PRIOR = 0.5;
    public static final double Q = 0.2;
    public static final double HIDE_THRESHOLD = 0.9;
    private static final long SEED = 42;

    private final HpoDiseases hpoDiseases;
    private final DDxEngine engine;
    private final Map<TermId, Set<TermId>> tests;
    private final GeneralTestFilter general;
    private final Function<TermId, Iterable<TermId>> ancestors;
    private final ToDoubleFunction<TermId> recordedWithoutTest;
    private final int nDiseases;
    private final int draws;
    private final double prior;
    private final double hideThreshold;

    public TestProposer(MdContext context, DDxEngine engine, Path maxoJson, int nDiseases, int draws,
                        double q, double prior, double hideThreshold) throws IOException {
        this.hpoDiseases = context.resources().hpoDiseases();
        this.engine = engine;
        this.tests = MaxoHpoTermIdMaps.getMaxoToHpoTermIdMap(context.resources().maxoAnnotsMap());
        this.general = GeneralTestFilter.fromMaxoJson(maxoJson);
        this.ancestors = term -> context.resources().hpo().graph().getAncestors(term);
        this.recordedWithoutTest = PerformedTestEstimator.sharedAmongTests(q, tests.values(), ancestors);
        this.nDiseases = nDiseases;
        this.draws = draws;
        this.prior = prior;
        this.hideThreshold = hideThreshold;
    }

    /** @return the tests, the highest mean rank change first; tests recorded as performed are left out */
    public List<DiagnosticTestScorer.ScoredTest> score(PhenopacketData sample) {
        RankChangeScorer rankChange =
                RankChangeScorer.forPatient(sample, engine, hpoDiseases, nDiseases, draws, SEED);

        List<Map<TermId, Double>> diseases = engine.run(sample).stream()   // best first
                .limit(nDiseases)
                .map(DifferentialDiagnosis::diseaseId)
                .map(id -> RankChangeScorer.frequencies(hpoDiseases.diseaseById(id).orElseThrow()))
                .toList();
        PerformedTestEstimator performed = new PerformedTestEstimator(diseases,
                sample.observed().stream().map(SimpleTerm::tid).toList(),
                sample.excluded().stream().map(SimpleTerm::tid).toList(),
                ancestors, recordedWithoutTest, prior);

        Map<TermId, Set<TermId>> candidates = new HashMap<>(tests);
        candidates.keySet().removeAll(sample.maxoProcedureIds());
        return new DiagnosticTestScorer(rankChange, performed, general, hideThreshold).score(candidates);
    }
}
