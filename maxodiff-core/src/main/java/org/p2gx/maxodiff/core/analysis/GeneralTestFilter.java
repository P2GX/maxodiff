package org.p2gx.maxodiff.core.analysis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    static final Set<TermId> WITH_SUBTERMS = terms(
            "MAXO:0000483");   // medical professional evaluation

    /** These terms are general, but their subterms are not. */
    static final Set<TermId> ONLY_THEMSELVES = terms(
            "MAXO:0000487",    // clinical assessment
            "MAXO:0000527",    // physical examination
            "MAXO:0000478",    // orthopedic surgeon evaluation (not classified as an evaluation in MAxO)
            "MAXO:0000595");   // radiograph imaging procedure

    private final Set<TermId> general;

    /** @param children for each MAxO term, its direct subterms */
    GeneralTestFilter(Map<TermId, List<TermId>> children) {
        Set<TermId> found = new HashSet<>();
        Deque<TermId> open = new ArrayDeque<>(WITH_SUBTERMS);
        while (!open.isEmpty()) {
            TermId id = open.pop();
            if (found.add(id)) {
                children.getOrDefault(id, List.of()).forEach(open::push);
            }
        }
        found.addAll(ONLY_THEMSELVES);
        this.general = Set.copyOf(found);
    }

    /**
     * Reads the is_a relations from maxo.json. They are read directly, because phenol cannot load the whole file.
     */
    public static GeneralTestFilter fromMaxoJson(Path maxoJson) throws IOException {
        Map<TermId, List<TermId>> children = new HashMap<>();
        JsonNode edges = new ObjectMapper().readTree(maxoJson.toFile()).path("graphs").path(0).path("edges");
        for (JsonNode edge : edges) {
            String sub = edge.path("sub").asText();
            String obj = edge.path("obj").asText();
            // the file also relates terms of other ontologies, some of which have no term ID
            if (edge.path("pred").asText().equals("is_a") && sub.contains("/MAXO_") && obj.contains("/MAXO_")) {
                children.computeIfAbsent(termId(obj), k -> new ArrayList<>()).add(termId(sub));
            }
        }
        // without this check, a changed file format would silently let all evaluations through
        if (WITH_SUBTERMS.stream().noneMatch(children::containsKey)) {
            throw new IOException("Found no subterms of " + WITH_SUBTERMS + " in " + maxoJson);
        }
        return new GeneralTestFilter(children);
    }

    public boolean isGeneral(TermId maxoId) {
        return general.contains(maxoId);
    }

    /** http://purl.obolibrary.org/obo/MAXO_0000483 becomes MAXO:0000483 */
    private static TermId termId(String iri) {
        return TermId.of(iri.substring(iri.lastIndexOf('/') + 1).replaceFirst("_", ":"));
    }

    private static Set<TermId> terms(String... ids) {
        Set<TermId> terms = new HashSet<>();
        for (String id : ids) {
            terms.add(TermId.of(id));
        }
        return Set.copyOf(terms);
    }
}