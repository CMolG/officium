package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * One name the writing checker holds a concept to (card://JAVA-1830): the canonical term, the synonyms that must
 * give way to it, and what kind of thing it names. A project holds at most {@link #MAX_PER_PROJECT} of them.
 */
public record Term(UUID id, UUID projectId, String canonical, String kind, String category, List<String> synonyms,
        String note, String owner, String source, int version, Instant createdAt, Instant updatedAt, Actor updatedBy) {

    public static final int MAX_PER_PROJECT = 2000;
    public static final int MAX_PER_CALL = 500;
    public static final int MAX_SYNONYMS = 20;
    static final int NAME_MAX = 80;
    static final int NOTE_MAX = 300;
    public static final Set<String> KINDS = Set.of("noun", "verb");
    public static final Set<String> CATEGORIES = Set.of("product", "package", "role", "mod", "step", "route",
            "command", "concept");
    public static final Set<String> SOURCES = Set.of("generated", "manual");

    /** The key a term is matched by: its canonical name, trimmed and lower case. */
    public static String keyOf(String canonical) {
        return canonical == null ? "" : canonical.strip().toLowerCase(Locale.ROOT);
    }

    /** What a caller sends for one term; {@code expectedVersion} makes the write a guarded edit. */
    public record Entry(String canonical, String kind, String category, List<String> synonyms, String note,
            String owner, String source, Integer expectedVersion) {

        /** The entry cleaned and checked, or an {@link OfficiumException} (422) naming the field. */
        public Entry validated() {
            String name = canonical == null ? "" : canonical.strip();
            if (name.isEmpty() || name.length() > NAME_MAX) {
                throw invalid("canonical must be 1 to " + NAME_MAX + " characters");
            }
            String theKind = kind == null ? "noun" : kind;
            if (!KINDS.contains(theKind)) {
                throw invalid("kind must be one of " + new java.util.TreeSet<>(KINDS) + " (" + name + ")");
            }
            String theCategory = category == null ? "concept" : category;
            if (!CATEGORIES.contains(theCategory)) {
                throw invalid("category must be one of " + new java.util.TreeSet<>(CATEGORIES) + " (" + name + ")");
            }
            String theSource = source == null ? "manual" : source;
            if (!SOURCES.contains(theSource)) {
                throw invalid("source must be generated or manual (" + name + ")");
            }
            String theNote = note == null ? "" : note.strip();
            if (theNote.length() > NOTE_MAX) {
                throw invalid("note is at most " + NOTE_MAX + " characters (" + name + ")");
            }
            return new Entry(name, theKind, theCategory, cleanSynonyms(name, synonyms), theNote,
                    owner == null || owner.isBlank() ? null : owner.strip(), theSource, expectedVersion);
        }

        private static List<String> cleanSynonyms(String name, List<String> raw) {
            List<String> clean = new ArrayList<>();
            for (String synonym : raw == null ? List.<String>of() : raw) {
                String text = synonym == null ? "" : synonym.strip();
                if (text.isEmpty() || keyOf(text).equals(keyOf(name))
                        || clean.stream().anyMatch(known -> keyOf(known).equals(keyOf(text)))) {
                    continue;
                }
                if (text.length() > NAME_MAX) {
                    throw invalid("a synonym is at most " + NAME_MAX + " characters (" + name + ")");
                }
                clean.add(text);
            }
            if (clean.size() > MAX_SYNONYMS) {
                throw invalid("a term has at most " + MAX_SYNONYMS + " synonyms (" + name + ")");
            }
            return List.copyOf(clean);
        }

        private static OfficiumException invalid(String message) {
            return new OfficiumException("invalid_term", message, 422);
        }
    }
}
