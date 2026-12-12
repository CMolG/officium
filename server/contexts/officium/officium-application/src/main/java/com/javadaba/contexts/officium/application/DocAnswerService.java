package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocAnswer;
import com.javadaba.contexts.officium.domain.DocAnswers;
import com.javadaba.contexts.officium.domain.DocHybrid;
import com.javadaba.contexts.officium.domain.DocPageSummary;
import com.javadaba.contexts.officium.domain.DocSearchQuery;
import com.javadaba.contexts.officium.domain.DocSource;
import com.javadaba.contexts.officium.domain.Entitlements;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.AccountEntitlements;
import com.javadaba.contexts.officium.domain.ports.DocAnswerLedger;
import com.javadaba.contexts.officium.domain.ports.DocAnswerPort;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import com.javadaba.contexts.officium.domain.ports.DocSearchPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * An AI answer to a question about a project's pages (JAVA-812). The order of the refusals is the contract:
 * the flag, then access, then the plan, then the monthly cap, and only then the provider. The pages sent are
 * the published ones the reader may see, found by the same search the box uses; Officium's own pages, drafts,
 * archived pages, templates and deleted ones never leave. A "no answer" is not recorded, so it is not counted.
 */
@ApplicationScoped
public class DocAnswerService {

    private final boolean enabled;
    private final ProjectAccessGuard guard;
    private final AccountEntitlements entitlements;
    private final DocSearchPort search;
    private final DocPageRepository pages;
    private final DocSemanticSearch semantic;
    private final DocAnswerPort ai;
    private final DocAnswerLedger ledger;
    private final Clock clock;

    @Inject
    public DocAnswerService(
            @ConfigProperty(name = "officium.docs.ai-answers.enabled", defaultValue = "false") boolean enabled,
            ProjectAccessGuard guard, AccountEntitlements entitlements, DocSearchPort search, DocPageRepository pages,
            DocSemanticSearch semantic, DocAnswerPort ai, DocAnswerLedger ledger) {
        this(enabled, guard, entitlements, search, pages, semantic, ai, ledger, Clock.systemUTC());
    }

    public DocAnswerService(boolean enabled, ProjectAccessGuard guard, AccountEntitlements entitlements,
            DocSearchPort search, DocPageRepository pages, DocSemanticSearch semantic, DocAnswerPort ai,
            DocAnswerLedger ledger, Clock clock) {
        this.enabled = enabled;
        this.guard = guard;
        this.entitlements = entitlements;
        this.search = search;
        this.pages = pages;
        this.semantic = semantic;
        this.ai = ai;
        this.ledger = ledger;
        this.clock = clock;
    }

    /** The feature is a flag: off, there is no such endpoint. */
    public void requireEnabled() {
        if (!enabled) {
            throw OfficiumException.notFound("not_found", "Not found");
        }
    }

    public DocAnswer ask(UUID accountId, UUID projectId, String rawQuestion) {
        requireEnabled();
        String question = DocAnswers.question(rawQuestion);
        UUID ownerId = guard.requireAccess(projectId, accountId).project().ownerAccountId();
        Instant now = clock.instant();
        String hash = DocAnswers.hash(question);
        if (!entitlements.of(ownerId).contains(Entitlements.DOCS_AI_ANSWERS)) {
            ledger.record(entry(DocAnswerLedger.REFUSED, projectId, accountId, hash, now));
            throw Entitlements.docsAiPlanRequired();
        }
        if (ledger.answeredSince(projectId, DocAnswers.monthStart(now)) >= DocAnswers.MONTHLY_CAP) {
            ledger.record(entry(DocAnswerLedger.REFUSED, projectId, accountId, hash, now));
            throw DocAnswers.quotaReached(now);
        }
        List<DocSource> sources = sources(accountId, projectId, question);
        if (sources.isEmpty()) {
            ledger.record(entry(DocAnswerLedger.NO_SOURCE, projectId, accountId, hash, now));
            return DocAnswer.none();
        }
        long started = System.nanoTime();
        DocAnswerPort.Draft draft;
        try {
            draft = ai.answer(question, sources);
        } catch (RuntimeException ex) {
            ledger.record(withUsage(entry(DocAnswerLedger.FAILED, projectId, accountId, hash, now), null, sources,
                    started));
            throw ex;
        }
        DocAnswer answer = shape(draft, sources);
        String outcome = answer.noAnswer() ? DocAnswerLedger.NO_ANSWER : DocAnswerLedger.ANSWERED;
        DocAnswerLedger.Entry base = entry(outcome, projectId, accountId, hash, now);
        DocAnswerLedger.Entry used = withUsage(base, draft, sources, started);
        ledger.record(answer.noAnswer() ? used : answered(used, answer));
        return answer;
    }

    private static DocAnswerLedger.Entry entry(String outcome, UUID projectId, UUID accountId, String hash,
            Instant at) {
        return new DocAnswerLedger.Entry(UUID.randomUUID(), projectId, accountId, outcome, hash, List.of(), null, 0, 0,
                0, 0, 0d, at);
    }

    private static DocAnswerLedger.Entry withUsage(DocAnswerLedger.Entry e, DocAnswerPort.Draft draft,
            List<DocSource> sources, long startedNanos) {
        long ms = (System.nanoTime() - startedNanos) / 1_000_000;
        return new DocAnswerLedger.Entry(e.id(), e.projectId(), e.accountId(), e.outcome(), e.questionHash(),
                e.cited(), draft == null ? null : draft.model(), sources.size(), ms,
                draft == null ? 0 : draft.tokensIn(), draft == null ? 0 : draft.tokensOut(),
                draft == null ? 0d : draft.costUsd(), e.at());
    }

    private static DocAnswerLedger.Entry answered(DocAnswerLedger.Entry e, DocAnswer answer) {
        return new DocAnswerLedger.Entry(answer.id(), e.projectId(), e.accountId(), e.outcome(), e.questionHash(),
                answer.citations().stream().map(DocAnswer.Citation::path).toList(), e.model(), e.sources(),
                e.latencyMs(), e.tokensIn(), e.tokensOut(), e.costUsd(), e.at());
    }

    /** The web probe: passes when answers are on and the project owner's plan has them; else the same refusals as ask. */
    public void probe(UUID accountId, UUID projectId) {
        requireEnabled();
        UUID ownerId = guard.requireAccess(projectId, accountId).project().ownerAccountId();
        if (!entitlements.of(ownerId).contains(Entitlements.DOCS_AI_ANSWERS)) {
            throw Entitlements.docsAiPlanRequired();
        }
    }

    public void vote(UUID accountId, UUID projectId, UUID answerId, boolean helpful) {
        requireEnabled();
        guard.requireAccess(projectId, accountId);
        if (!ledger.vote(projectId, accountId, answerId, helpful)) {
            throw OfficiumException.notFound("answer_not_found", "No such answer");
        }
    }

    private DocAnswer shape(DocAnswerPort.Draft draft, List<DocSource> sources) {
        List<DocAnswer.Citation> cited = DocAnswers.realCitations(draft.cited(), sources);
        if (draft.text() == null || draft.text().isBlank() || cited.isEmpty()) {
            return DocAnswer.none();
        }
        return DocAnswer.of(UUID.randomUUID(), draft.text().strip(), cited);
    }

    /** Published pages the reader may see, best matches first, with the text the model reads. */
    private List<DocSource> sources(UUID accountId, UUID projectId, String question) {
        DocSearchQuery query = new DocSearchQuery(question, null, null, null, null, "published",
                DocAnswers.MAX_SOURCES, 0, null, null, List.of(), List.of());
        List<String> lexical = search.search(projectId, accountId, query, List.of()).stream()
                .filter(hit -> DocAnswers.mayBeSource(hit.page())).map(hit -> hit.page().path()).toList();
        List<DocSemanticSearch.Match> matches = semantic
                .rank(projectId, accountId, query, DocAnswers.MAX_SOURCES).orElse(List.of());
        Map<String, String> anchors = new HashMap<>();
        matches.forEach(match -> anchors.put(match.path(), match.anchor()));
        return DocHybrid.fuse(lexical, matches.stream().map(DocSemanticSearch.Match::path).toList(),
                DocAnswers.MAX_SOURCES).stream()
                .flatMap(path -> pages.find(projectId, path).stream())
                .filter(page -> DocAnswers.mayBeSource(new DocPageSummary(page.id(), page.path(), page.title(),
                        page.version(), page.updatedBy(), page.updatedAt(), page.lifecycle(), page.template())))
                .map(page -> new DocSource(page.path(), page.title(), clip(page.body()),
                        anchors.get(page.path())))
                .toList();
    }

    private static String clip(String body) {
        String text = body == null ? "" : body;
        return text.length() > DocAnswers.SOURCE_CHARS ? text.substring(0, DocAnswers.SOURCE_CHARS) : text;
    }
}
