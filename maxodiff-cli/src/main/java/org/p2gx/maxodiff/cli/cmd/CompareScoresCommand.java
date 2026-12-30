package org.p2gx.maxodiff.cli.cmd;

import org.monarchinitiative.phenol.annotations.formats.hpo.HpoDiseases;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.MaxodiffAnalysisRunner;
import org.p2gx.maxodiff.core.analysis.*;
import org.p2gx.maxodiff.core.diffdg.DDxEngine;
import org.p2gx.maxodiff.core.io.MdContext;
import org.p2gx.maxodiff.core.io.impl.MdContextBuilder;
import org.p2gx.maxodiff.core.model.DifferentialDiagnosis;
import org.p2gx.maxodiff.core.model.PhenopacketData;
import org.p2gx.maxodiff.core.phenomizer.PhenomizerDDxEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Scores every MAxO term with maxodiff and with the mean rank change and writes the results side by side. */
@CommandLine.Command(name = "compare-scores", mixinStandardHelpOptions = true,
        description = "Compare maxodiff with the mean rank change")
public class CompareScoresCommand extends BaseCommand {
    private static final Logger LOGGER = LoggerFactory.getLogger(CompareScoresCommand.class);
    private static final long SEED = 42;

    @CommandLine.ArgGroup(multiplicity = "1")
    private Input input;

    static class Input {
        @CommandLine.Option(names = {"-p", "--phenopacket"}, description = "One phenopacket JSON file.")
        Path phenopacket;
        @CommandLine.Option(names = "--ppktdir", description = "Directory with phenopackets.")
        Path ppktDir;
    }

    @CommandLine.Option(names = {"-o", "--out"}, description = "Output prefix (default: ${DEFAULT-VALUE}).")
    private String out = "score_comparison";

    @CommandLine.Option(names = "--show-all",
            description = "Also propose tests that were probably performed already.")
    private boolean showAll;

    @CommandLine.Option(names = "--include-general",
            description = "Also propose general tests, such as specialist evaluations.")
    private boolean includeGeneral;

    @CommandLine.Option(names = "--prior",
            description = "Probability that a test was performed, before looking at the findings (default: ${DEFAULT-VALUE}).")
    private double prior = 0.5;

    @CommandLine.Option(names = "--q",
            description = "How often a finding that only one test detects is recorded without it (default: ${DEFAULT-VALUE}).")
    private double q = 0.2;

    @CommandLine.Option(names = "--hide-threshold",
            description = "A test was probably performed if its probability is at least this (default: ${DEFAULT-VALUE}).")
    private double hideThreshold = 0.9;

    @CommandLine.Option(names = "--draws", description = "Draws for the mean rank change (default: ${DEFAULT-VALUE}).")
    private int draws = 2000;

    @CommandLine.Option(names = "--skip-maxodiff", description = "Compute only the mean rank change.")
    private boolean skipMaxodiff;

    @CommandLine.Option(names = {"-NR", "--nRepetitions"}, description = "maxodiff repetitions (default: ${DEFAULT-VALUE}).")
    private int nRepetitions = 80;

    @CommandLine.Option(names = {"-t", "--nThreads"}, description = "Threads for maxodiff (default: ${DEFAULT-VALUE}).")
    private int nThreads = defaultThreads();

    // loaded once and used for every case
    private MdContext context;
    private DDxEngine engine;
    private Map<TermId, Set<TermId>> tests;
    private GeneralTestFilter general;
    private Function<TermId, Iterable<TermId>> ancestors;
    private ToDoubleFunction<TermId> recordedWithoutTest;
    private MaxodiffAnalysisRunner maxodiff;

    @Override
    protected Integer execute() throws Exception {
        if (!isValidThreadCount(nThreads)) {
            return 1;
        }
        List<Path> paths = phenopackets();

        context = MdContextBuilder.buildContext(maxoDataPath, nRepetitions, nDiseases, true);
        engine = new PhenomizerDDxEngine(context);
        tests = MaxoHpoTermIdMaps.getMaxoToHpoTermIdMap(context.resources().maxoAnnotsMap());
        general = GeneralTestFilter.fromMaxoJson(maxoDataPath.resolve("maxo.json"));
        ancestors = term -> context.resources().hpo().graph().getAncestors(term);
        recordedWithoutTest = PerformedTestEstimator.sharedAmongTests(q, tests.values(), ancestors);

        int failed = 0;
        // both files are replaced, not appended to
        try (BufferedWriter testTable = Files.newBufferedWriter(Path.of(out + "_tests.tsv"));
             BufferedWriter caseTable = Files.newBufferedWriter(Path.of(out + "_cases.tsv"));
             ExecutorService executor = Executors.newFixedThreadPool(nThreads)) {
            maxodiff = new MaxodiffAnalysisRunner(
                    context, executor, engine, context.createRefiner(), context.createHpoFrequencies());
            testTable.write("phenopacket_id\tmaxo_id\tmaxo_label\tmaxodiff\tmean_rank_change\tmean_findings\t"
                    + "performed_probability\tprobably_performed\tgeneral\tsupporting_findings\n");
            caseTable.write("phenopacket_id\tdisease_id\ttop_maxodiff\ttop_rank_change\tprobably_performed\n");
            int n = 0;
            for (Path path : paths) {
                try {
                    analyze(PhenopacketData.readPhenopacketData(path), testTable, caseTable);
                } catch (Exception e) {
                    failed++;
                    LOGGER.error("Could not analyze {}", path, e);
                }
                LOGGER.info("Finished {} of {} phenopackets", ++n, paths.size());
            }
        }
        LOGGER.info("Wrote {}_tests.tsv and {}_cases.tsv; {} cases failed", out, out, failed);
        return failed == 0 ? 0 : 1;
    }

    private List<Path> phenopackets() throws IOException {
        if (input.phenopacket != null) {
            return List.of(input.phenopacket);
        }
        try (Stream<Path> files = Files.list(input.ppktDir)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        }
    }

    private void analyze(PhenopacketData sample, BufferedWriter testTable, BufferedWriter caseTable) throws Exception {
        List<DiagnosticTestScorer.ScoredTest> scored = score(sample);

        Map<TermId, Double> maxodiffScores = new HashMap<>();
        if (!skipMaxodiff) {
            maxodiff.analyzeSample(sample).forEach(r -> maxodiffScores.put(r.maxoTerm().tid(), r.maxoScore()));
        }

        for (DiagnosticTestScorer.ScoredTest t : scored) {
            testTable.write(String.join("\t", sample.sampleId(), t.maxoId().getValue(), label(t.maxoId()),
                    String.valueOf(maxodiffScores.getOrDefault(t.maxoId(), Double.NaN)),
                    String.valueOf(t.rank().meanRankChange()),
                    String.valueOf(t.rank().meanFindings()),
                    String.valueOf(t.performed().probability()),
                    String.valueOf(t.probablyPerformed()),
                    String.valueOf(t.general()),
                    join(t.performed().supporting().stream())) + "\n");
        }

        List<DiagnosticTestScorer.ScoredTest> proposed = scored.stream()
                .filter(t -> t.isProposed(showAll, includeGeneral))
                .toList();   // highest mean rank change first
        String topRankChange = proposed.isEmpty() ? "" : proposed.getFirst().maxoId().getValue();
        String topMaxodiff = proposed.stream()
                .map(DiagnosticTestScorer.ScoredTest::maxoId)
                .filter(maxodiffScores::containsKey)
                .max(Comparator.comparingDouble(maxodiffScores::get))
                .map(TermId::getValue)
                .orElse("");
        List<DiagnosticTestScorer.ScoredTest> performed = scored.stream()
                .filter(t -> t.probablyPerformed() && (includeGeneral || !t.general()))
                .toList();
        String disease = sample.diseaseIds().isEmpty() ? "" : sample.diseaseIds().getFirst().getValue();
        caseTable.write(String.join("\t", sample.sampleId(), disease, topMaxodiff, topRankChange,
                join(performed.stream().map(DiagnosticTestScorer.ScoredTest::maxoId))) + "\n");

        if (input.phenopacket != null) {
            for (DiagnosticTestScorer.ScoredTest t : performed) {
                LOGGER.info("{}: {} (probability {}; findings: {})",
                        showAll ? "Probably performed" : "Hidden as probably performed", label(t.maxoId()),
                        String.format(Locale.ROOT, "%.2f", t.performed().probability()),
                        t.performed().supporting().stream()
                                .map(h -> context.biometadataService().hpoLabel(h).orElse(h.getValue()))
                                .collect(Collectors.joining(", ")));
            }
        }
        testTable.flush();
        caseTable.flush();
    }

    private List<DiagnosticTestScorer.ScoredTest> score(PhenopacketData sample) {
        HpoDiseases hpoDiseases = context.resources().hpoDiseases();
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

        // leave out the tests that the phenopacket records as performed
        Map<TermId, Set<TermId>> candidates = new HashMap<>(tests);
        candidates.keySet().removeAll(sample.maxoProcedureIds());
        return new DiagnosticTestScorer(rankChange, performed, general, hideThreshold).score(candidates);
    }

    private String label(TermId maxoId) {
        return context.biometadataService().maxoLabel(maxoId.getValue()).orElse("unknown");
    }

    private static String join(Stream<TermId> ids) {
        return ids.map(TermId::getValue).collect(Collectors.joining(";"));
    }
}