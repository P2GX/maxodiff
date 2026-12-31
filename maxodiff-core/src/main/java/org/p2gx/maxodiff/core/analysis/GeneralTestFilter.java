package org.p2gx.maxodiff.core.analysis;

import org.monarchinitiative.phenol.ontology.data.TermId;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/**
 * By default maxodiff does not propose tests that stand for many different examinations: specialist and other
 *  professional evaluations, clinical assessment, physical examination, and unspecified
 * radiography. Specific radiographs, such as hand radiography, are still proposed. An option includes the general tests.
 */
public final class GeneralTestFilter {

    /** These terms and all of their subterms are general. */
    static final Set<TermId> WITH_SUBTERMS = MaxoHierarchy.terms(
            "MAXO:0000483");   // medical professional evaluation

    /** These terms are general, but their subterms are not. */
    static final Set<TermId> ONLY_THEMSELVES = MaxoHierarchy.terms(
            "MAXO:0000487",    // clinical assessment
            "MAXO:0000527",    // physical examination
            "MAXO:0000478",    // orthopedic surgeon evaluation (not classified as an evaluation in MAxO)
            "MAXO:0000595");   // radiograph imaging procedure

    private final Set<TermId> general;

    /** @param children for each MAxO term, its direct subterms */
    GeneralTestFilter(Map<TermId, List<TermId>> children) {
        Set<TermId> found = MaxoHierarchy.withSubterms(WITH_SUBTERMS, children);
        found.addAll(ONLY_THEMSELVES);
        this.general = Set.copyOf(found);
    }

    public static GeneralTestFilter fromMaxoJson(Path maxoJson) throws IOException {
        Map<TermId, List<TermId>> children = MaxoHierarchy.read(maxoJson);
        // without this check, a changed file format would silently let all evaluations through
        if (WITH_SUBTERMS.stream().noneMatch(children::containsKey)) {
            throw new IOException("Found no subterms of " + WITH_SUBTERMS + " in " + maxoJson);
        }
        return new GeneralTestFilter(children);
    }

    public boolean isGeneral(TermId maxoId) {
        return general.contains(maxoId);
    }
}
