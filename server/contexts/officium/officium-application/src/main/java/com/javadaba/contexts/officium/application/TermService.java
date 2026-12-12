package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Term;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.ports.TermRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A project's term store (JAVA-1830): any member reads it, an editor or the owner writes it. A bulk write is
 * checked whole before anything is stored: a synonym another term already holds refuses it
 * ({@code term_synonym_taken}), and an entry that sends {@code expectedVersion} is a guarded edit.
 */
@ApplicationScoped
public class TermService {

    private final TermRepository terms;
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final Clock clock;

    @Inject
    public TermService(TermRepository terms, ProjectAccessGuard guard, ActivityPublisher activity) {
        this(terms, guard, activity, Clock.systemUTC());
    }

    TermService(TermRepository terms, ProjectAccessGuard guard, ActivityPublisher activity, Clock clock) {
        this.terms = terms;
        this.guard = guard;
        this.activity = activity;
        this.clock = clock;
    }

    /** The terms as the checker reads them, with no access check (the caller already passed one). */
    public List<Term> all(UUID projectId) {
        return terms.list(projectId);
    }

    public List<Term> list(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return terms.list(projectId);
    }

    /** Creates or updates up to {@link Term#MAX_PER_CALL} terms, matched by canonical name, ignoring case. */
    public Result upsert(UUID accountId, UUID projectId, List<Term.Entry> entries, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        if (entries == null || entries.isEmpty() || entries.size() > Term.MAX_PER_CALL) {
            throw new OfficiumException("invalid_term", "Send 1 to " + Term.MAX_PER_CALL + " terms per call", 422);
        }
        Instant now = Instant.now(clock);
        Map<String, Term> working = new LinkedHashMap<>();
        terms.list(projectId).forEach(term -> working.put(Term.keyOf(term.canonical()), term));
        List<Term> inserts = new ArrayList<>();
        Map<Term, Integer> updates = new LinkedHashMap<>();
        int unchanged = 0;
        for (Term.Entry raw : entries) {
            Term.Entry entry = raw.validated();
            String key = Term.keyOf(entry.canonical());
            Term before = working.get(key);
            checkVersion(entry, before);
            refuseTaken(entry, key, working);
            if (before != null && same(before, entry)) {
                unchanged++;
                continue;
            }
            Term next = before == null ? created(projectId, entry, actor, now) : edited(before, entry, actor, now);
            working.put(key, next);
            if (before == null) {
                inserts.add(next);
            } else {
                updates.put(next, before.version());
            }
        }
        if (working.size() > Term.MAX_PER_PROJECT) {
            throw new OfficiumException("term_limit", "A project holds at most " + Term.MAX_PER_PROJECT + " terms",
                    422);
        }
        store(projectId, inserts, updates);
        if (!inserts.isEmpty() || !updates.isEmpty()) {
            activity.record(projectId, null, null, actor, "project.terms", "Terms changed", now);
        }
        return new Result(inserts.size(), updates.size(), unchanged, terms.list(projectId));
    }

    /** Deletes one term by canonical name, ignoring case; {@code term_not_found} (404) when there is none. */
    public void delete(UUID accountId, UUID projectId, String canonical, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        if (!terms.delete(projectId, Term.keyOf(canonical))) {
            throw new OfficiumException("term_not_found", "No term named " + canonical, 404);
        }
        Instant now = Instant.now(clock);
        activity.record(projectId, null, null, actor, "project.terms", "Terms changed", now);
    }

    private void store(UUID projectId, List<Term> inserts, Map<Term, Integer> updates) {
        for (Term term : inserts) {
            if (!terms.insert(term)) {
                throw new TermVersionConflictException(terms.find(projectId, Term.keyOf(term.canonical()))
                        .orElse(null));
            }
        }
        for (Map.Entry<Term, Integer> update : updates.entrySet()) {
            if (!terms.updateIfVersion(update.getKey(), update.getValue())) {
                throw new TermVersionConflictException(
                        terms.find(projectId, Term.keyOf(update.getKey().canonical())).orElse(null));
            }
        }
    }

    private static void checkVersion(Term.Entry entry, Term before) {
        if (entry.expectedVersion() == null) {
            return;
        }
        int stored = before == null ? 0 : before.version();
        if (stored != entry.expectedVersion()) {
            throw new TermVersionConflictException(before);
        }
    }

    private static void refuseTaken(Term.Entry entry, String key, Map<String, Term> working) {
        List<String> names = new ArrayList<>(entry.synonyms());
        names.add(entry.canonical());
        for (String name : names) {
            String wanted = Term.keyOf(name);
            for (Map.Entry<String, Term> other : working.entrySet()) {
                if (other.getKey().equals(key)) {
                    continue;
                }
                boolean held = other.getKey().equals(wanted) || other.getValue().synonyms().stream()
                        .anyMatch(synonym -> Term.keyOf(synonym).equals(wanted));
                if (held) {
                    throw new OfficiumException("term_synonym_taken", "\"" + name + "\" (on " + entry.canonical()
                            + ") is already held by the term " + other.getValue().canonical(), 409);
                }
            }
        }
    }

    private static boolean same(Term before, Term.Entry entry) {
        return before.canonical().equals(entry.canonical()) && before.kind().equals(entry.kind())
                && before.category().equals(entry.category()) && before.synonyms().equals(entry.synonyms())
                && before.note().equals(entry.note()) && java.util.Objects.equals(before.owner(), entry.owner())
                && before.source().equals(entry.source());
    }

    private static Term created(UUID projectId, Term.Entry entry, Actor actor, Instant now) {
        return new Term(UUID.randomUUID(), projectId, entry.canonical(), entry.kind(), entry.category(),
                entry.synonyms(), entry.note(), entry.owner(), entry.source(), 1, now, now, actor);
    }

    private static Term edited(Term before, Term.Entry entry, Actor actor, Instant now) {
        return new Term(before.id(), before.projectId(), entry.canonical(), entry.kind(), entry.category(),
                entry.synonyms(), entry.note(), entry.owner(), entry.source(), before.version() + 1,
                before.createdAt(), now, actor);
    }

    /** What a bulk write did, and every term the project now holds. */
    public record Result(int created, int updated, int unchanged, List<Term> terms) {
    }

    /** {@code 409 {error:"version_conflict", message, current:<Term or null>}}. */
    public static class TermVersionConflictException extends OfficiumException implements VersionConflict {

        private final Term current;

        TermVersionConflictException(Term current) {
            super("version_conflict", "The term changed since you last read it", 409);
            this.current = current;
        }

        @Override
        public Term current() {
            return current;
        }
    }
}
