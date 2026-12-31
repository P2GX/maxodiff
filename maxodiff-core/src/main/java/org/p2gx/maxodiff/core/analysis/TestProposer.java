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
 * Proposes diagnostic tests for a patient: which test is expected to reorder the differential diagnosis the most?
 * <p>
 * The constructor prepares what does not depend on the patient, such as the list of tests and the findings that
 * each test can detect. {@link #score} then does the following for the patient that it is given:
 * <ol>
 * <li><b>Rank the diseases.</b> Phenomizer ranks the diseases by the patient's observed findings, and the
 * {@code nDiseases} most likely ones are kept as candidates.</li>
  * <li><b>Collect the tests.</b> All MAxO tests with annotations, except those that the phenopacket lists as
 * performed. Prenatal tests and very broad terms were already removed when the data were loaded (see
 * {@link PrenatalTestFilter} and {@link org.p2gx.maxodiff.core.model.GeneralMaxoTerms}).</li>
  * <li><b>Simulate each test</b> {@code draws} times. Only the findings that the test can detect, that some
 * candidate disease has, and that are neither observed nor excluded in the patient are considered. Each draw has
 * two random steps:
 *     <ol type="a">
 *     <li>Draw the "true" disease from the candidates, with probability proportional to 1/rank.</li>
 *     <li>Draw what the test finds: each finding is found, independently of the others, with its HPOA frequency
 *     in the true disease.</li>
 *     </ol>
 * The findings that were found are added to the patient's observed findings, the candidates are ranked again, and
 * the number of places that each disease moved is noted. A finding that was not found changes nothing.
 * The <i>mean rank change</i> is the number of places moved, averaged over the diseases and the draws. It says how
 * much the test is expected to reorder the list, not whether the correct diagnosis moves up.
 * The random numbers start from a fixed seed, so the same input gives the same result.</li>
 * <li><b>Estimate whether the test was performed already</b> from the observed and excluded findings that it can
 * detect (see {@link PerformedTestEstimator}).</li>
 * <li><b>Sort</b> the tests by mean rank change, highest first. General tests (see {@link GeneralTestFilter}) and
 * tests that were probably performed are marked, not removed; the caller decides whether to show them.</li>
 * </ol>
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
        return score(sample, nDiseases);
    }

        /** Like {@link #score(PhenopacketData)}, but comparing the given number of most likely diseases. */
public List<DiagnosticTestScorer.ScoredTest> score(PhenopacketData sample, int nDiseases) {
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
