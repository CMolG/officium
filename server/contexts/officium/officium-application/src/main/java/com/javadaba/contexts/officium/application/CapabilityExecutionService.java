package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.CapabilityExecution;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.ports.AccountDirectory;
import com.javadaba.contexts.officium.domain.ports.CapabilityExecutionRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.ProjectMemberRepository;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The capability executions of a project's cards (JAVA-1839). Officium runs no capability: an agent or a member
 * reports what it did. Anyone who can read the project lists them; only an editor (an agent included) records one.
 * The member who can open the artifact is answered by id and name, never by email.
 */
@ApplicationScoped
public class CapabilityExecutionService {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 100;

    private final CapabilityExecutionRepository executions;
    private final CardRepository cards;
    private final ProjectMemberRepository members;
    private final AccountDirectory accounts;
    private final RoleCatalog catalog;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public CapabilityExecutionService(CapabilityExecutionRepository executions, CardRepository cards,
            ProjectMemberRepository members, AccountDirectory accounts, RoleCatalog catalog,
            ProjectAccessGuard guard) {
        this(executions, cards, members, accounts, catalog, guard, Clock.systemUTC());
    }

    CapabilityExecutionService(CapabilityExecutionRepository executions, CardRepository cards,
            ProjectMemberRepository members, AccountDirectory accounts, RoleCatalog catalog,
            ProjectAccessGuard guard, Clock clock) {
        this.executions = executions;
        this.cards = cards;
        this.members = members;
        this.accounts = accounts;
        this.catalog = catalog;
        this.guard = guard;
        this.clock = clock;
    }

    /** What the caller reports; {@code phase} and {@code version} default to the card's and the catalog's. */
    public record Report(String capability, Integer version, String approach, String phase, String role,
            String artifactUrl, UUID openableBy, String status, Double cost, String costUnit, Long durationMs) {
    }

    public record Person(UUID accountId, String name) {
    }

    public record View(UUID id, String card, String capability, int version, String approach, String phase,
            String role, ActorJson ranBy, String artifactUrl, Person canOpen, String status, Double cost,
            String costUnit, Long durationMs, Instant createdAt) {
    }

    public View record(UUID projectId, String cardKey, Report report, Actor actor) {
        guard.requireAtLeast(projectId, actor.accountId(), Role.EDITOR);
        Card card = card(projectId, cardKey);
        RoleCatalog.CapabilityContent capability = catalog.capabilities(projectId).stream()
                .filter(c -> c.key().equals(report.capability())).findFirst()
                .orElseThrow(() -> OfficiumException.badRequest("capability_unknown",
                        "No capability named " + report.capability() + " is in the catalog"));
        String approach = report.approach() == null ? "" : report.approach().strip();
        if (!approachIds(capability).contains(approach)) {
            throw OfficiumException.badRequest("approach_unknown",
                    "Approach \"" + approach + "\" is not one of " + approachIds(capability));
        }
        if (report.openableBy() != null && members.find(projectId, report.openableBy()).isEmpty()) {
            throw OfficiumException.badRequest("not_a_member", "The member who can open it is not in this project");
        }
        String phase = report.phase() == null || report.phase().isBlank()
                ? Phase.of(card.status()).map(Phase::wire).orElse("done")
                : Phase.fromWire(report.phase()).wire();
        if (report.role() == null || report.role().isBlank()) {
            throw OfficiumException.badRequest("role_required", "Say which role ran it");
        }
        var status = report.status() == null
                ? CapabilityExecution.Status.SUCCEEDED
                : CapabilityExecution.Status.fromWire(report.status());
        var unit = report.costUnit() == null ? null : SpendCapSettings.Unit.fromWire(report.costUnit());
        var execution = new CapabilityExecution(UUID.randomUUID(), projectId, card.id(), card.key(),
                capability.key(), report.version() == null ? capability.version() : report.version(), approach,
                phase, report.role().strip(), actor, CapabilityExecution.requireArtifactUrl(report.artifactUrl()),
                report.openableBy(), status, report.cost(), unit, report.durationMs(), Instant.now(clock));
        executions.insert(execution);
        return view(execution);
    }

    /** Newest first; {@code cardKey} narrows it to one card. */
    public List<View> list(UUID projectId, UUID accountId, String cardKey, Integer limit) {
        guard.requireAccess(projectId, accountId);
        UUID cardId = cardKey == null || cardKey.isBlank() ? null : card(projectId, cardKey).id();
        int size = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        return executions.list(projectId, cardId, size).stream().map(this::view).toList();
    }

    private Card card(UUID projectId, String key) {
        return cards.findByKey(projectId, key == null ? "" : key.strip())
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No card " + key + " in this project"));
    }

    @SuppressWarnings("unchecked")
    private static List<String> approachIds(RoleCatalog.CapabilityContent capability) {
        return ((List<Map<String, Object>>) capability.spec().getOrDefault("approaches", List.of())).stream()
                .map(a -> String.valueOf(a.get("id"))).toList();
    }

    private View view(CapabilityExecution e) {
        Person person = e.openableBy() == null
                ? null
                : new Person(e.openableBy(),
                        accounts.findByAccountId(e.openableBy()).map(AccountDirectory.Found::name).orElse("Member"));
        return new View(e.id(), e.cardKey(), e.capability(), e.capabilityVersion(), e.approach(), e.phase(),
                e.role(), ActorJson.of(e.actor()), e.artifactUrl(), person, e.status().wire(), e.cost(),
                e.costUnit() == null ? null : e.costUnit().wire(), e.durationMs(), e.createdAt());
    }
}
