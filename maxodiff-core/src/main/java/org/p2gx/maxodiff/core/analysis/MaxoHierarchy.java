package org.p2gx.maxodiff.core.analysis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/** The is_a relations of MAxO. They are read directly, because phenol cannot load the whole file. */
final class MaxoHierarchy {

    /** @return for each MAxO term, its direct subterms */
    static Map<TermId, List<TermId>> read(Path maxoJson) throws IOException {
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
        return children;
    }

    /** @return the roots and all of their subterms */
    static Set<TermId> withSubterms(Set<TermId> roots, Map<TermId, List<TermId>> children) {
        Set<TermId> found = new HashSet<>();
        Deque<TermId> open = new ArrayDeque<>(roots);
        while (!open.isEmpty()) {
            TermId id = open.pop();
            if (found.add(id)) {
                children.getOrDefault(id, List.of()).forEach(open::push);
            }
        }
        return found;
    }

    static Set<TermId> terms(String... ids) {
        Set<TermId> terms = new HashSet<>();
        for (String id : ids) {
            terms.add(TermId.of(id));
        }
        return Set.copyOf(terms);
    }

    /** http://purl.obolibrary.org/obo/MAXO_0000483 becomes MAXO:0000483 */
    private static TermId termId(String iri) {
        return TermId.of(iri.substring(iri.lastIndexOf('/') + 1).replaceFirst("_", ":"));
    }
}
