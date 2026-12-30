package org.p2gx.maxodiff.core.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GeneralTestFilterTest {

    private static final TermId PROFESSIONAL_EVALUATION = TermId.of("MAXO:0000483");
    private static final TermId SPECIALIST_EVALUATION = TermId.of("MAXO:9000001");
    private static final TermId NEUROLOGIST_EVALUATION = TermId.of("MAXO:0000716");
    private static final TermId RADIOGRAPHY = TermId.of("MAXO:0000595");
    private static final TermId HAND_RADIOGRAPHY = TermId.of("MAXO:0035001");

    private final GeneralTestFilter filter = new GeneralTestFilter(Map.of(
            PROFESSIONAL_EVALUATION, List.of(SPECIALIST_EVALUATION),
            SPECIALIST_EVALUATION, List.of(NEUROLOGIST_EVALUATION),
            RADIOGRAPHY, List.of(HAND_RADIOGRAPHY)));

    @Test
    void allSubtermsOfAProfessionalEvaluationAreGeneral() {
        assertTrue(filter.isGeneral(PROFESSIONAL_EVALUATION));
        assertTrue(filter.isGeneral(SPECIALIST_EVALUATION));
        assertTrue(filter.isGeneral(NEUROLOGIST_EVALUATION));   // two levels down
    }

    @Test
    void plainRadiographyIsGeneralButASpecificRadiographIsNot() {
        assertTrue(filter.isGeneral(RADIOGRAPHY));
        assertFalse(filter.isGeneral(HAND_RADIOGRAPHY));
    }

    @Test
    void readsTheRelationsFromJson(@TempDir Path dir) throws IOException {
        Path json = Files.writeString(dir.resolve("maxo.json"), """
                {"graphs": [{"edges": [
                  {"sub": "http://purl.obolibrary.org/obo/MAXO_0000716", "pred": "is_a",
                   "obj": "http://purl.obolibrary.org/obo/MAXO_0000483"}
                ]}]}
                """);
        assertTrue(GeneralTestFilter.fromMaxoJson(json).isGeneral(NEUROLOGIST_EVALUATION));
    }

    @Test
    void aFileWithoutTheExpectedRelationsIsRejected(@TempDir Path dir) throws IOException {
        Path json = Files.writeString(dir.resolve("maxo.json"), "{\"graphs\": []}");
        assertThrows(IOException.class, () -> GeneralTestFilter.fromMaxoJson(json));
    }
}