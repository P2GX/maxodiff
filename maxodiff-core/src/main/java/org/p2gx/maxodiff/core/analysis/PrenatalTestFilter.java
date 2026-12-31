package org.p2gx.maxodiff.core.analysis;

import org.monarchinitiative.phenol.ontology.data.TermId;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/**
 * Tests that can only be done before or at birth. maxodiff is not intended for prenatal use, so their annotations
 * are removed when the data are loaded.
 */
public final class PrenatalTestFilter {

    /**
     * These terms and all of their subterms are prenatal. MAxO does not group all of them under prenatal
     * examination, e.g. fetal ultrasonography is an ultrasonography procedure.
     */
    static final Set<TermId> WITH_SUBTERMS = MaxoHierarchy.terms(
            "MAXO:0000528",    // prenatal examination
            "MAXO:0001538",    // fetal procedure
            "MAXO:0000520",    // fetal ultrasonography
            "MAXO:0009009",    // prenatal renal ultrasonography
            "MAXO:0001478",    // fetal MRI
            "MAXO:0001448",    // diagnostic procedure of amniotic fluid
            "MAXO:0001536",    // percutaneous umbilical blood sampling
            "MAXO:0035027");   // blood gas assessment in umbilical cord blood (at birth)

    private final Set<TermId> prenatal;

    /** @param children for each MAxO term, its direct subterms */
    PrenatalTestFilter(Map<TermId, List<TermId>> children) {
        this.prenatal = Set.copyOf(MaxoHierarchy.withSubterms(WITH_SUBTERMS, children));
    }

    public static PrenatalTestFilter fromMaxoJson(Path maxoJson) throws IOException {
        Map<TermId, List<TermId>> children = MaxoHierarchy.read(maxoJson);
        // without this check, a changed file format would silently let prenatal subterms through
        if (WITH_SUBTERMS.stream().noneMatch(children::containsKey)) {
            throw new IOException("Found no subterms of " + WITH_SUBTERMS + " in " + maxoJson);
        }
        return new PrenatalTestFilter(children);
    }

    public boolean isPrenatal(TermId maxoId) {
        return prenatal.contains(maxoId);
    }
}
