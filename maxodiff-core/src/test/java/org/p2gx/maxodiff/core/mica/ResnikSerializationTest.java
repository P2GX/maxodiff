package org.p2gx.maxodiff.core.mica;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.monarchinitiative.phenol.ontology.data.TermId;
import org.p2gx.maxodiff.core.model.TermPair;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResnikSerializationTest {

    @Test
    void everyTermPairThatIsWrittenIsReadAgain(@TempDir Path dir) throws Exception {
        Map<TermPair, Double> written = new HashMap<>();
        for (int i = 1; i <= 1000; i++) {
            written.put(TermPair.symmetric(TermId.of("HP:0000001"), TermId.of(String.format("HP:%07d", i))),
                    (double) i);
        }
        Path file = dir.resolve("similarity.ser");

        ResnikComputation.writeSerializedMap(written, file);

        assertEquals(written, ResnikComputation.loadSerializedResnik(file));
    }
}