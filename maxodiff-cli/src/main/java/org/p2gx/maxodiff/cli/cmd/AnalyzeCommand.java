package org.p2gx.maxodiff.cli.cmd;

import org.p2gx.maxodiff.cli.util.IoUtil;
import org.p2gx.maxodiff.cli.util.TestTable;
import org.p2gx.maxodiff.core.analysis.DiagnosticTestScorer;
import org.p2gx.maxodiff.core.analysis.MaxoHpoTermIdMaps;
import org.p2gx.maxodiff.core.analysis.RankChangeScorer;
import org.p2gx.maxodiff.core.analysis.ScoringMethod;
import org.p2gx.maxodiff.core.analysis.TestProposer;
import org.p2gx.maxodiff.core.diffdg.DDxEngine;
import org.p2gx.maxodiff.core.io.MdContext;
import org.p2gx.maxodiff.core.io.impl.MdContextBuilder;
import org.p2gx.maxodiff.core.model.PhenopacketData;
import org.p2gx.maxodiff.core.phenomizer.PhenomizerDDxEngine;
import org.p2gx.maxodiff.html.results.rankchange.RankChangeReport;
import org.p2gx.maxodiff.html.results.tleaf.TleafResults;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Proposes diagnostic tests for one phenopacket. */
@CommandLine.Command(name = "analyze", aliases = {"A"}, mixinStandardHelpOptions = true,
        description = "Analyze one Phenopacket")
public class AnalyzeCommand extends DDxCommand {
    private static final Logger LOGGER = LoggerFactory.getLogger(AnalyzeCommand.class);
    /** Tests shown on the screen; the file has all of them. */
    private static final int SHOWN = 10;



    @CommandLine.Option(names = "--method",
            description = "How tests are scored: ${COMPLETION-CANDIDATES} (default: ${DEFAULT-VALUE}).")
    private ScoringMethod method = ScoringMethod.RANK_CHANGE;

    @CommandLine.Option(names = "--show-all",
            description = "RANK_CHANGE: also propose tests that were probably performed already.")
    private boolean showAll;

    @CommandLine.Option(names = "--include-general",
            description = "RANK_CHANGE: also propose general tests, such as specialist evaluations.")
    private boolean includeGeneral;

    @Override
    public Integer execute() throws Exception {
        if (method == ScoringMethod.MAXODIFF) {
            return super.execute();
        }
        if (!Files.exists(phenopacketPath)) {
            System.err.println("Could not find phenopacket file: " + phenopacketPath);
            return 1;
        }
        // fail before the slow loading rather than write something else than was asked for
        if (isJsonRequested()) {
            System.err.println("JSON output is not yet available for RANK_CHANGE; use --method maxodiff");
            return 1;
        }
        try {
            proposeTests();
            return 0;
        } catch (Exception e) {
            LOGGER.error(e.getMessage(), e);
            return 1;
        }
    }

    private void proposeTests() throws Exception {
        MdContext context = MdContextBuilder.buildContext(maxoDataPath, nRepetitions, nDiseases, true);
        DDxEngine engine = new PhenomizerDDxEngine(context);
        TestProposer proposer = new TestProposer(context, engine,
                maxoDataPath.resolve("maxo.json"), nDiseases,
                TestProposer.DRAWS, TestProposer.Q, TestProposer.PRIOR, TestProposer.HIDE_THRESHOLD);
        PhenopacketData sample = PhenopacketData.readPhenopacketData(phenopacketPath);
        List<DiagnosticTestScorer.ScoredTest> tests = proposer.score(sample);

        List<String> lines = TestTable.lines(tests, showAll, includeGeneral,
                id -> context.biometadataService().maxoLabel(id.getValue()).orElse("unknown"),
                id -> context.biometadataService().hpoLabel(id).orElse(id.getValue()));

        String name = outputFilenameArg.isEmpty()
                ? sample.sampleId() + "_rank_change"
                : outputFilenameArg.replaceFirst("\\.(html|tsv)$", "");
        Path path = IoUtil.resolveOutputFile(name, outputDir, "tsv");
        IoUtil.createParentDirectories(path);
        Files.write(path, lines);

        Path htmlPath = IoUtil.resolveOutputFile(name, outputDir, "html");
        RankChangeReport report = RankChangeReport.create(
        context, engine, nDiseases, sample, tests, showAll, includeGeneral);
        Files.writeString(htmlPath, TleafResults.writeRankChangeHtml(report));
        LOGGER.info("Wrote HTML file to {}", htmlPath);

        lines.stream().limit(SHOWN + 1)
                .map(line -> line.split("\t"))
                .forEach(f -> System.out.printf("%-5s %-55s %s%n", f[0], f[2], f[3]));
        if (!showAll) {
            tests.stream()
                    .filter(t -> t.probablyPerformed() && (includeGeneral || !t.general()))
                    .forEach(t -> System.out.println("Hidden as probably performed: "
                            + context.biometadataService().maxoLabel(t.maxoId().getValue()).orElse("unknown")));
        }
        LOGGER.info("Wrote {} tests to {}", lines.size() - 1, path);
    }

    private RankChangeReport report(MdContext context, DDxEngine engine, PhenopacketData sample,
                                    List<DiagnosticTestScorer.ScoredTest> tests) {
        List<RankChangeReport.Disease> diseases = engine.run(sample).stream()   // best first
                .limit(nDiseases)
                .map(d -> context.resources().hpoDiseases().diseaseById(d.diseaseId()).orElseThrow())
                .map(d -> new RankChangeReport.Disease(d.diseaseName(), RankChangeScorer.frequencies(d)))
                .toList();
        return RankChangeReport.of(sample, tests,
                MaxoHpoTermIdMaps.getMaxoToHpoTermIdMap(context.resources().maxoAnnotsMap()),
                diseases, showAll, includeGeneral,
                id -> context.biometadataService().maxoLabel(id.getValue()).orElse("unknown"),
                id -> context.biometadataService().hpoLabel(id).orElse(id.getValue()));
    }
}
