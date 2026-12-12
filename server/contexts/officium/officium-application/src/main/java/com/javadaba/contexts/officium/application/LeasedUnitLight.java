package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.EpicUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * card://JAVA-2626: the first heartbeat lights the unit leased to this slot without a model step.
 * card://JAVA-2652: the lease stays on the epic, but its working card, status and run belong to the
 * authoritative action checkpoint. Never infer that checkpoint from the client's stale card list.
 */
@ApplicationScoped
public class LeasedUnitLight {
    private static final Logger LOG = Logger.getLogger(LeasedUnitLight.class);
    private static final Pattern KEY = Pattern.compile("^([A-Za-z][A-Za-z0-9]{1,9})-\\d{1,9}$");
    private static final Pattern REVIEW = Pattern.compile("^([A-Za-z][A-Za-z0-9]{1,9})-(\\d{1,9})@review$",
            Pattern.CASE_INSENSITIVE);
    static final String AGENT = "autoloop";
    private final ProjectService projects;
    private final UnitLeaseService leases;
    private final AgentWorkService agentWork;
    private final Map<String, Lit> lit = new ConcurrentHashMap<>();

    private record Lit(UUID projectId, String unit, String card, UUID cardId, boolean sweep) {
        boolean namedIn(List<String> cards) {
            return cards != null && cards.stream().anyMatch(named -> named.equalsIgnoreCase(card)
                    || named.equalsIgnoreCase(unit) || named.equalsIgnoreCase(cardId.toString()));
        }
    }

    @Inject
    public LeasedUnitLight(ProjectService projects, UnitLeaseService leases, AgentWorkService agentWork) {
        this.projects = projects;
        this.leases = leases;
        this.agentWork = agentWork;
    }

    public synchronized boolean light(UUID accountId, String machine, String unit) {
        Lit before = machine == null ? null : lit.get(slotOf(accountId, machine));
        List<String> prepared = prepare(accountId, machine, List.of(), unit);
        return !prepared.isEmpty() && (before == null || !before.card().equals(prepared.getFirst()));
    }

    /** Resolve once for this activity operation, then use that same identity for the beat's filter. */
    public synchronized List<String> prepare(UUID accountId, String machine, List<String> cards, String start) {
        if (machine == null || machine.isBlank())
            return cards;
        if (start == null) {
            moveOn(accountId, machine, cards);
            return cards;
        }
        var review = REVIEW.matcher(start.strip());
        if (review.matches()) {
            return prepareReview(accountId, machine, cards, review.group(1).toUpperCase(Locale.ROOT) + "-"
                    + review.group(2) + EpicUnit.REVIEW_SUFFIX);
        }
        if (start.strip().toLowerCase(Locale.ROOT).endsWith(EpicUnit.REVIEW_SUFFIX)) {
            return List.of();
        }
        var key = KEY.matcher(start.strip());
        if (!key.matches())
            return List.of();
        String unit = start.strip().toUpperCase(Locale.ROOT);
        try {
            for (ProjectView project : projects.list(accountId, null, false, false)) {
                if (key.group(1).equalsIgnoreCase(project.keyPrefix())) {
                    return prepareIn(accountId, project.id(), unit, machine, cards);
                }
            }
        } catch (RuntimeException failed) {
            LOG.warnf(failed, "not lit from the beat: %s on %s", unit, machine.strip());
        }
        return List.of();
    }

    /**
     * card://JAVA-2547: an in-flight reviewer leases the epic's review unit, but its activity belongs to the
     * epic's current Review checkpoint. Only this machine's current lease lights it; an explicit card list wins.
     */
    private List<String> prepareReview(UUID accountId, String machine, List<String> cards, String unit) {
        try {
            for (ProjectView project : projects.list(accountId, null, false, false)) {
                if (unit.regionMatches(true, 0, project.keyPrefix() + "-", 0, project.keyPrefix().length() + 1)) {
                    return prepareReviewIn(accountId, project.id(), unit, machine, cards);
                }
            }
        } catch (RuntimeException failed) {
            LOG.warnf(failed, "review not lit from the beat: %s on %s", unit, machine.strip());
        }
        return List.of();
    }

    private List<String> prepareReviewIn(UUID accountId, UUID projectId, String unit, String machine,
            List<String> cards) {
        String slot = slotOf(accountId, machine);
        Lit was = lit.get(slot);
        String target = null;
        if (leases.holder(projectId, unit).filter(lease -> lease.machine().equals(UnitLeaseService.normal(machine)))
                .isPresent()) {
            WorkPick pick = agentWork.unit(accountId, projectId, unit);
            if (pick.sweep() != null && "review".equals(pick.sweep().phase())) {
                target = pick.sweep().checkpoints().stream().filter(child -> "review".equals(child.status()))
                        .map(CheckpointView::key).findFirst().orElse(null);
            }
        }
        closeStaleReviews(accountId, projectId, machine, unit, target);
        if (target == null) {
            lit.remove(slot, was);
            return List.of();
        }
        String live = target;
        if (cards != null && !cards.isEmpty() && cards.stream().noneMatch(named -> named.equalsIgnoreCase(unit)
                || named.equalsIgnoreCase(EpicUnit.epicKeyOf(unit).orElse("")) || named.equalsIgnoreCase(
                        lit.get(slot) == null ? "" : lit.get(slot).card())
                || named.equalsIgnoreCase(live))) {
            moveOn(accountId, machine, cards);
            return cards;
        }
        String key = live;
        var active = agentWork.active(accountId, projectId).stream().filter(view -> view.cardKey().equals(key))
                .findFirst();
        if (active.isPresent() && !owns(active.get(), accountId, machine))
            return List.of();
        UUID id = active.map(AgentWorkView::cardId).orElseGet(() -> agentWork.setActivelyWorking(accountId,
                projectId, key, true, Actor.agent(accountId, AGENT, machine.strip())).orElseThrow().cardId());
        lit.put(slot, new Lit(projectId, unit, target, id, false));
        return List.of(target);
    }

    /** Close this machine's earlier review lights of the epic, also after a restart cleared the handoff map. */
    private void closeStaleReviews(UUID accountId, UUID projectId, String machine, String unit, String target) {
        WorkPick parent = agentWork.unit(accountId, projectId, EpicUnit.epicKeyOf(unit).orElseThrow());
        if (parent.sweep() == null)
            return;
        for (var active : agentWork.active(accountId, projectId)) {
            if (!active.cardKey().equals(target) && owns(active, accountId, machine)
                    && AGENT.equals(active.actor().agentName()) && parent.sweep().checkpoints().stream()
                            .anyMatch(child -> child.id().equals(active.cardId()))) {
                close(accountId, machine, new Lit(projectId, unit, active.cardKey(), active.cardId(), false));
                lit.remove(slotOf(accountId, machine));
            }
        }
    }

    /** Known-project entry used by the flow lab and the first-beat contract. */
    synchronized boolean lightIn(UUID accountId, UUID projectId, String unit, String machine) {
        var before = agentWork.active(accountId, projectId);
        var review = REVIEW.matcher(unit.strip());
        var prepared = review.matches()
                ? prepareReviewIn(accountId, projectId, review.group(1).toUpperCase(Locale.ROOT) + "-"
                        + review.group(2) + EpicUnit.REVIEW_SUFFIX, machine, List.of(unit))
                : prepareIn(accountId, projectId, unit, machine, List.of(unit));
        return !prepared.isEmpty() && before.stream()
                .noneMatch(view -> view.cardKey().equals(prepared.getFirst()) && owns(view, accountId, machine));
    }

    private List<String> prepareIn(UUID accountId, UUID projectId, String unit, String machine, List<String> cards) {
        String slot = slotOf(accountId, machine);
        Lit was = lit.get(slot);
        try {
            if (leases.holder(projectId, unit).filter(lease -> lease.machine().equals(UnitLeaseService.normal(machine)))
                    .isEmpty()) {
                recoverAndClose(accountId, projectId, unit, machine);
                close(accountId, machine, was);
                lit.remove(slot);
                return List.of();
            }
            WorkPick pick = agentWork.unit(accountId, projectId, unit);
            boolean sweep = pick.sweep() != null && "action".equals(pick.sweep().phase());
            String target = sweep
                    ? pick.sweep().next()
                    : Category.EPIC.wire().equals(pick.card().category()) ? null : pick.card().key();
            if (target == null) {
                recoverAndClose(accountId, projectId, unit, machine);
                close(accountId, machine, was);
                lit.remove(slot);
                return List.of();
            }
            if (was != null && (!was.card().equals(target) || !was.projectId().equals(projectId))) {
                close(accountId, machine, was);
            }
            // A restart may restore an old parent/child run without this process's handoff map.
            if (sweep) {
                for (var active : agentWork.active(accountId, projectId)) {
                    if (!active.cardKey().equals(target) && owns(active, accountId, machine)
                            && (active.cardKey().equals(unit) || pick.sweep().checkpoints().stream()
                                    .anyMatch(child -> child.id().equals(active.cardId())))) {
                        close(accountId, machine, new Lit(projectId, unit, active.cardKey(), active.cardId(), true));
                    }
                }
            }
            var active = agentWork.active(accountId, projectId).stream()
                    .filter(view -> view.cardKey().equals(target)).findFirst();
            if (active.isPresent() && !owns(active.get(), accountId, machine))
                return List.of();
            UUID id = active.map(AgentWorkView::cardId).orElseGet(() -> agentWork.setActivelyWorking(
                    accountId, projectId, target, true, Actor.agent(accountId, AGENT, machine.strip()))
                    .orElseThrow().cardId());
            lit.put(slot, new Lit(projectId, unit, target, id, sweep));
            if (!sweep && cards != null && !cards.isEmpty() && !lit.get(slot).namedIn(cards)) {
                moveOn(accountId, machine, cards);
                return cards;
            }
            return List.of(target);
        } catch (RuntimeException refused) {
            LOG.warnf(refused, "not lit from the beat: %s on %s", unit, machine.strip());
            return List.of();
        }
    }

    public synchronized boolean moveOn(UUID accountId, String machine, List<String> cards) {
        if (cards == null || cards.isEmpty() || machine == null || machine.isBlank())
            return false;
        String slot = slotOf(accountId, machine);
        Lit was = lit.get(slot);
        if (was == null || was.namedIn(cards))
            return false;
        close(accountId, machine, was);
        lit.remove(slot, was);
        return true;
    }

    private void recoverAndClose(UUID accountId, UUID projectId, String unit, String machine) {
        // card://JAVA-2652: the map is only a cache; a stop must also recover expired persisted runs.
        var active = agentWork.active(accountId, projectId);
        for (var run : agentWork.runs.latestOfUnit(projectId, agentWork.card(accountId, projectId, unit).id())) {
            var actor = run.agent();
            if (run.endedAt() != null
                    || !accountId.equals(actor.accountId()) || actor.machine() == null
                    || !UnitLeaseService.normal(machine).equals(UnitLeaseService.normal(actor.machine())))
                continue;
            var card = agentWork.card(accountId, projectId, run.cardId().toString());
            boolean reviewing = "review".equals(card.status());
            if (reviewing && !AGENT.equals(actor.agentName()))
                continue;
            var live = active.stream().filter(view -> view.cardId().equals(run.cardId())).findFirst();
            if (live.isPresent() && (!owns(live.get(), accountId, machine)
                    || reviewing && !AGENT.equals(live.get().actor().agentName())))
                continue;
            close(accountId, machine, new Lit(projectId, unit, card.key(), card.id(), false));
        }
    }

    private void close(UUID accountId, String machine, Lit was) {
        if (was == null)
            return;
        var active = agentWork.active(accountId, was.projectId()).stream()
                .filter(view -> view.cardId().equals(was.cardId())).findFirst();
        if (active.isEmpty() || owns(active.get(), accountId, machine)) {
            agentWork.setActivelyWorking(accountId, was.projectId(), was.card(), false,
                    Actor.agent(accountId, AGENT, machine.strip()));
        }
    }

    private static boolean owns(AgentWorkView view, UUID accountId, String machine) {
        return accountId.equals(view.actor().accountId()) && view.actor().machine() != null
                && machine.strip().equalsIgnoreCase(view.actor().machine());
    }

    private static String slotOf(UUID accountId, String machine) {
        return accountId + "|" + UnitLeaseService.normal(machine);
    }
}
