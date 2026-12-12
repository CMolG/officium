package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Term;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The wire shape of the term store (JAVA-1830), shared by the MCP operations and the REST resource. */
public final class TermView {

    private TermView() {
    }

    public static Map<String, Object> of(Term term) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("canonical", term.canonical());
        view.put("kind", term.kind());
        view.put("category", term.category());
        view.put("synonyms", term.synonyms());
        view.put("note", term.note());
        view.put("owner", term.owner());
        view.put("source", term.source());
        view.put("version", term.version());
        view.put("updatedAt", term.updatedAt());
        return view;
    }

    public static Map<String, Object> list(List<Term> terms) {
        return Map.of("terms", terms.stream().map(TermView::of).toList());
    }

    public static Map<String, Object> result(TermService.Result result) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("created", result.created());
        view.put("updated", result.updated());
        view.put("unchanged", result.unchanged());
        view.put("terms", result.terms().stream().map(TermView::of).toList());
        return view;
    }
}
