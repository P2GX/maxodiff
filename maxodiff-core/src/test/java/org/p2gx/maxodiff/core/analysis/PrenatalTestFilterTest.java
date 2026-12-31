package org.p2gx.maxodiff.core.analysis;

import org.junit.jupiter.api.Test;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PrenatalTestFilterTest {

    private static final TermId ULTRASONOGRAPHY = TermId.of("MAXO:0009999");
    private static final TermId FETAL_ULTRASONOGRAPHY = TermId.of("MAXO:0000520");
    private static final TermId FETAL_ECHOCARDIOGRAPHY = TermId.of("MAXO:0009007");
    private static final TermId PRENATAL_GENETIC_TESTING = TermId.of("MAXO:0000529");
    private static final TermId AMNIOCENTESIS = TermId.of("MAXO:0000534");

    private final PrenatalTestFilter filter = new PrenatalTestFilter(Map.of(
            ULTRASONOGRAPHY, List.of(FETAL_ULTRASONOGRAPHY),
            FETAL_ULTRASONOGRAPHY, List.of(FETAL_ECHOCARDIOGRAPHY),
            TermId.of("MAXO:0000528"), List.of(PRENATAL_GENETIC_TESTING),
            PRENATAL_GENETIC_TESTING, List.of(AMNIOCENTESIS)));

    @Test
    void subtermsArePrenatalAtAnyDepth() {
        assertTrue(filter.isPrenatal(FETAL_ULTRASONOGRAPHY));
        assertTrue(filter.isPrenatal(FETAL_ECHOCARDIOGRAPHY));
        assertTrue(filter.isPrenatal(AMNIOCENTESIS));
    }

    @Test
    void theParentOfAPrenatalTestIsNotPrenatal() {
        assertFalse(filter.isPrenatal(ULTRASONOGRAPHY));
    }
}
