package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Who ran the phase a card just left (card://JAVA-1527): kept on every status change, so Contributions can say
 * which work profile, role, model and effort delivered each phase. {@code profileId} is the project's active
 * profile at that moment (null under Officium's defaults); {@code role} is the one the mover named (null when it
 * named none); {@code model} and {@code effort} are that role's cell in the matrix then in force.
 *
 * <p>The rest is the execution point (card://JAVA-2193), all null on a row written before it: {@code pointId} is the
 * {@link ExecutionPoint#id()} of the configured cell; {@code executedModel} and {@code executedEffort} are what the
 * mover's live session ran on, when known (a relaunch can change them, never the point); {@code arm} is the
 * experiment arm, filled by its own card.
 */
public record PhaseRun(UUID id, UUID projectId, UUID cardId, Instant at, ActorKind actorKind, Status from, Status to,
        Category category, String profileId, String role, String model, String effort, String pointId, String mods,
        String toolTier, String workflowRef, String harnessRevision, String officiumRelease, String executedModel,
        String executedEffort, String arm, String provider) {

    public PhaseRun(UUID id, UUID projectId, UUID cardId, Instant at, ActorKind actorKind, Status from, Status to,
            Category category, String profileId, String role, String model, String effort) {
        this(id, projectId, cardId, at, actorKind, from, to, category, profileId, role, model, effort, null);
    }

    public PhaseRun(UUID id, UUID projectId, UUID cardId, Instant at, ActorKind actorKind, Status from, Status to,
            Category category, String profileId, String role, String model, String effort, String provider) {
        this(id, projectId, cardId, at, actorKind, from, to, category, profileId, role, model, effort, null, null,
                null, null, null, null, null, null, null, provider);
    }

    /** The executed run is known and is not the configured one; unknown is not a mismatch. */
    public boolean executedMismatch() {
        boolean modelDiffers = executedModel != null && model != null && !executedModel.equals(model);
        boolean effortDiffers = executedEffort != null && effort != null && !executedEffort.equals(effort);
        return modelDiffers || effortDiffers;
    }

    public boolean executedKnown() {
        return executedModel != null || executedEffort != null;
    }

    public PhaseRun {
        provider = provider == null ? Provider.CLAUDE_CODE : provider;
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(projectId, "projectId");
        Objects.requireNonNull(cardId, "cardId");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(actorKind, "actorKind");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
    }
}
