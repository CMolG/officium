package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CapabilityRule;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.CapabilityRuleRepository;
import com.javadaba.contexts.officium.domain.ports.CapabilityExecutionRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** card://JAVA-1832: fresh evidence at every exit; only an actual refused exit persists a pick hold. */
@ApplicationScoped
public class CapabilityRules {
    private static final Logger LOG = Logger.getLogger(CapabilityRules.class);
    private final CapabilityRuleRepository rules;
    private final CapabilityExecutionRepository executions;
    private final CardRepository cards;

    @Inject
    public CapabilityRules(CapabilityRuleRepository rules, CapabilityExecutionRepository executions,
            CardRepository cards) {
        this.rules = rules;
        this.executions = executions;
        this.cards = cards;
    }

    public void preview(Card card, Status to) {
        check(card, to, false);
    }
    public void require(Card card, Status to) {
        check(card, to, true);
    }

    private void check(Card card, Status to, boolean persist) {
        if (Phase.of(card.status()).equals(Phase.of(to))) {
            return;
        }
        List<CapabilityRule> missing = missing(card);
        if (missing.isEmpty()) {
            return;
        }
        if (persist) {
            rules.hold(card.projectId(), card.id(), Phase.of(card.status()).orElseThrow().wire());
            LOG.infof("Capability exit refused project=%s card=%s phase=%s rules=%s", card.projectId(), card.key(),
                    Phase.of(card.status()).orElseThrow().wire(), missing.stream().map(CapabilityRule::name).toList());
        }
        throw new OfficiumException("capability_execution_required", missing.stream()
                .map(r -> "Rule \"" + r.name() + "\" requires a succeeded execution of " + r.capability()
                        + " for this card in phase " + r.phase())
                .collect(Collectors.joining("; ")), 422);
    }

    private List<CapabilityRule> missing(Card card) {
        return rules.find(card.projectId()).map(CapabilityRuleRepository.Stored::rules).orElse(List.of()).stream()
                .filter(r -> r.matches(card))
                .filter(r -> !executions.hasSucceeded(card.projectId(), card.id(), r.phase(), r.capability())).toList();
    }

    static Set<UUID> leavingOut(CapabilityRules rules, UUID project, Set<UUID> excluded) {
        Set<UUID> result = new java.util.HashSet<>(excluded);
        if (rules != null) {
            result.addAll(rules.heldIds(project));
        }
        return result;
    }

    static boolean held(CapabilityRules rules, WorkPick unit) {
        if (rules == null) {
            return false;
        }
        Set<UUID> held = rules.heldIds(unit.card().projectId());
        return held.contains(unit.card().id()) || unit.sweep() != null
                && unit.sweep().checkpoints().stream()
                        .filter(c -> Phase.of(Status.fromWire(c.status()))
                                .map(phase -> phase.wire().equals(unit.sweep().phase())).orElse(false))
                        .anyMatch(c -> held.contains(c.id()));
    }

    /** Holds are durable, but their effect is recomputed from current rules, card state and structured evidence. */
    public Set<UUID> heldIds(UUID projectId) {
        List<CapabilityRule> configured = rules.find(projectId).map(CapabilityRuleRepository.Stored::rules)
                .orElse(List.of());
        if (configured.isEmpty()) {
            return Set.of();
        }
        var held = rules.holds(projectId).stream()
                .collect(Collectors.toMap(CapabilityRuleRepository.Hold::cardId, CapabilityRuleRepository.Hold::phase));
        if (held.isEmpty()) {
            return Set.of();
        }
        Set<CapabilityExecutionRepository.Proof> proofs = executions.succeeded(projectId, held.keySet());
        return cards.findByIds(projectId, held.keySet()).stream()
                .filter(c -> !c.deleted()
                        && Phase.of(c.status()).map(p -> p.wire().equals(held.get(c.id()))).orElse(false))
                .filter(c -> configured.stream().filter(r -> r.matches(c))
                        .anyMatch(r -> !proofs
                                .contains(new CapabilityExecutionRepository.Proof(c.id(), r.phase(), r.capability()))))
                .map(Card::id).collect(Collectors.toSet());
    }
}
