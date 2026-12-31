package org.p2gx.maxodiff.cli.cmd;

import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.cli.benchmarking.*;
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
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Removes the findings of one test from each patient and asks how much of them the proposed tests would find again.
 */
@CommandLine.Command(name = "masking", mixinStandardHelpOptions = true,
        description = "Benchmark lists of proposed tests by masking findings")
public class MaskingCommand extends BaseCommand {
    private static final Logger LOGGER = LoggerFactory.getLogger(MaskingCommand.class);
    private static final int MIN_REMOVED = 2;
    private static final int MIN_REMAINING = 3;

    @CommandLine.Option(names = "--ppktdir", required = true, description = "Directory with phenopackets.")
    private Path ppktDir;

    @CommandLine.Option(names = {"-o", "--out"}, description = "Output prefix (default: ${DEFAULT-VALUE}).")
    private String out = "masking";

    @CommandLine.Option(names = "--top", description = "Tests in a proposed list (default: ${DEFAULT-VALUE}).")
    private int top = 5;

    @CommandLine.Option(names = "--random", description = "Random lists per case (default: ${DEFAULT-VALUE}).")
    private int randomLists = 50;

    @CommandLine.Option(names = "--seed", description = "Seed for the random choices (default: ${DEFAULT-VALUE}).")
    private long seed = 42;

    @CommandLine.Option(names = "--skip-maxodiff", description = "Leave out maxodiff, which is slow.")
    private boolean skipMaxodiff;

    @CommandLine.Option(names = {"-NR", "--nRepetitions"}, description = "maxodiff repetitions (default: ${DEFAULT-VALUE}).")
    private int nRepetitions = 80;

    @CommandLine.Option(names = {"-t", "--nThreads"}, description = "Threads for maxodiff (default: ${DEFAULT-VALUE}).")
    private int nThreads = defaultThreads();

    // loaded once and used for every case
    private MdContext context;
    private DDxEngine engine;
    private Map<TermId, Set<TermId>> tests;
    private Predicate<TermId> general;
    private Function<TermId, Iterable<TermId>> ancestors;
    private TestProposer proposer;
    private List<HpoFrequency> hpoFrequencies;
    private ExecutorService executor;

    @Override
    protected Integer execute() throws Exception {
        if (!isValidThreadCount(nThreads)) {
            return 1;
        }
        List<Path> paths;
        try (Stream<Path> files = Files.list(ppktDir)) {
            paths = files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        }

        context = MdContextBuilder.buildContext(maxoDataPath, nRepetitions, nDiseases, true);
        engine = new PhenomizerDDxEngine(context);
        tests = MaxoHpoTermIdMaps.getMaxoToHpoTermIdMap(context.resources().maxoAnnotsMap());
        Path maxoJson = maxoDataPath.resolve("maxo.json");
        general = GeneralTestFilter.fromMaxoJson(maxoJson)::isGeneral;
        ancestors = term -> context.resources().hpo().graph().getAncestors(term);
        proposer = new TestProposer(context, engine, maxoJson, nDiseases,
                TestProposer.DRAWS, TestProposer.Q, TestProposer.PRIOR, TestProposer.HIDE_THRESHOLD);

        MaskingSummary summary = new MaskingSummary();
        int used = 0;
        int failed = 0;
        try (BufferedWriter table = Files.newBufferedWriter(Path.of(out + "_cases.tsv"));
             ExecutorService threads = Executors.newFixedThreadPool(nThreads)) {
            executor = threads;
            hpoFrequencies = context.createHpoFrequencies();
            table.write("phenopacket_id\tdisease_id\tmasked_test\tremoved\tremaining\trank_without\t"
                    + "method\trecovered\tgain\tproposed\n");
            int n = 0;
            for (Path path : paths) {
                try {
                    if (analyze(PhenopacketData.readPhenopacketData(path), table, summary)) {
                        used++;
                    }
                } catch (Exception e) {
                    failed++;
                    LOGGER.error("Could not analyze {}", path, e);
                }
                LOGGER.info("Finished {} of {} phenopackets; {} used", ++n, paths.size(), used);
            }
        }
        write(summary);
        LOGGER.info("Wrote {}_cases.tsv and {}_summary.tsv; {} cases used, {} failed", out, out, used, failed);
        return failed == 0 ? 0 : 1;
    }

    /** @return false if no test of this patient can be masked */
    private boolean analyze(PhenopacketData original, BufferedWriter table, MaskingSummary summary) throws Exception {
        if (original.diseaseIds().isEmpty()) {
            return false;
        }
        TermId diagnosis = original.diseaseIds().getFirst();
        if (engine.run(original).stream().noneMatch(d -> d.diseaseId().equals(diagnosis))) {
            return false;
        }
        List<MaskedCase> maskable = tests.entrySet().stream()
                .filter(e -> !general.test(e.getKey()))
                .flatMap(e -> MaskedCase.mask(original, e.getKey(), e.getValue(), ancestors,
                        MIN_REMOVED, MIN_REMAINING).stream())
                .toList();
        // depends on the case and the seed only, not on which other cases are run
        Random random = new Random(seed + original.sampleId().hashCode());
        Optional<MaskedCase> chosen = MaskingStudy.choose(maskable,
                m -> MaskingOutcome.of(m, Set.of(), ancestors, engine::run, diagnosis).rankBefore(), random);
        if (chosen.isEmpty()) {
            return false;
        }
        MaskedCase masked = chosen.get();
        double rankWithout = MaskingOutcome.of(masked, Set.of(), ancestors, engine::run, diagnosis).rankBefore();

        Map<String, List<TermId>> lists = proposals(masked.sample());
        Map<String, ListScore> scores = new LinkedHashMap<>();
        lists.forEach((method, list) ->
                scores.put(method, ListScore.of(masked, list, tests, ancestors, engine::run, diagnosis)));
        scores.put(MaskingSummary.RANDOM, ListScore.ofRandomLists(masked, randomCandidates(masked.sample()),
                top, randomLists, random, tests, ancestors, engine::run, diagnosis));
        summary.add(rankWithout, scores);

        for (var score : scores.entrySet()) {
            table.write(String.join("\t", original.sampleId(), diagnosis.getValue(),
                    masked.maskedTest().getValue(),
                    String.valueOf(masked.removedObserved().size()),
                    String.valueOf(masked.sample().observed().size()),
                    String.valueOf(rankWithout),
                    score.getKey(),
                    String.valueOf(score.getValue().recovered()),
                    String.valueOf(score.getValue().gain()),
                    lists.getOrDefault(score.getKey(), List.of()).stream()
                            .map(TermId::getValue).collect(Collectors.joining(";"))) + "\n");
        }
        table.flush();
        return true;
    }

    /** The list of each method, without general tests; "filtered" also leaves out probably performed tests. */
    private Map<String, List<TermId>> proposals(PhenopacketData sample) throws Exception {
        List<DiagnosticTestScorer.ScoredTest> scored = proposer.score(sample);
        Set<TermId> performed = scored.stream()
                .filter(DiagnosticTestScorer.ScoredTest::probablyPerformed)
                .map(DiagnosticTestScorer.ScoredTest::maxoId)
                .collect(Collectors.toSet());

        Map<String, List<TermId>> lists = new LinkedHashMap<>();
        if (!skipMaxodiff) {
            // as in the benchmarking command, only tests for findings of the leading diseases are simulated
            List<TermId> order = new BaseBenchmarker(sample, context, engine, hpoFrequencies)
                    .standardRun(executor).stream()
                    .sorted(Comparator.comparingDouble(RankedMaxoResult::maxoScore).reversed())
                    .map(r -> r.maxoTerm().tid())
                    .filter(general.negate())
                    .toList();
            lists.put("maxodiff", first(order.stream()));
            lists.put("maxodiff_filtered", first(order.stream().filter(t -> !performed.contains(t))));
        }
        List<TermId> byRankChange = scored.stream()
                .map(DiagnosticTestScorer.ScoredTest::maxoId)
                .filter(general.negate())
                .toList();
        lists.put("rank_change", first(byRankChange.stream()));
        lists.put("rank_change_filtered", first(byRankChange.stream().filter(t -> !performed.contains(t))));
        return lists;
    }

    private List<TermId> first(Stream<TermId> ordered) {
        return ordered.limit(top).toList();
    }

    private List<TermId> randomCandidates(PhenopacketData sample) {
        List<Map<TermId, Double>> diseases = engine.run(sample).stream()
                .limit(nDiseases)
                .map(DifferentialDiagnosis::diseaseId)
                .map(id -> RankChangeScorer.frequencies(
                        context.resources().hpoDiseases().diseaseById(id).orElseThrow()))
                .toList();
        List<TermId> candidates = new ArrayList<>(MaskingStudy.candidates(tests, diseases, general));
        candidates.removeAll(sample.maxoProcedureIds());
        return candidates;
    }

    private void write(MaskingSummary summary) throws IOException {
        try (BufferedWriter table = Files.newBufferedWriter(Path.of(out + "_summary.tsv"))) {
            table.write("subset\tmethod\tcases\trecovered\tgain\tgain_vs_random\tci95_half_width\n");
            for (var subset : Map.of("all", summary.allCases(),
                    "not_ranked_first", summary.casesNotRankedFirst()).entrySet().stream()
                    .sorted(Map.Entry.comparingByKey()).toList()) {
                for (MaskingSummary.Row r : subset.getValue()) {
                    table.write(String.format(Locale.ROOT, "%s\t%s\t%d\t%.3f\t%.4f\t%.4f\t%.4f%n",
                            subset.getKey(), r.method(), r.cases(), r.recovered(), r.gain(),
                            r.vsRandom(), r.halfInterval()));
                }
            }
        }
    }
}
