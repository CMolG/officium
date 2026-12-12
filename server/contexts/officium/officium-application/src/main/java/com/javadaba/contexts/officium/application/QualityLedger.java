package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.HoldoutCheck;
import com.javadaba.contexts.officium.domain.ports.EscapedDefectRepository;
import com.javadaba.contexts.officium.domain.ports.HoldoutCheckRepository;
import com.javadaba.contexts.officium.domain.ports.PhaseRunRepository;
import com.javadaba.contexts.officium.domain.ports.QualitySettingsRepository;
import com.javadaba.contexts.officium.domain.ports.ReviewOutcomeRepository;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.util.List;
import java.util.UUID;

/**
 * The logs that say how good a card's delivery was and who ran it: its escaped defects (card://JAVA-1525), its
 * review exits (card://JAVA-1526) and its phase runs (card://JAVA-1527). One injection point for the card writes and views that keep and read them, so a new log
 * does not widen every constructor in between. It also holds the holdout checks (card://JAVA-2156) and the project's
 * switch for them: absent (a test double built without them) means off.
 */
@Singleton
public class QualityLedger {

    private final EscapedDefectRepository escapedDefects;
    private final ReviewOutcomeRepository reviewOutcomes;
    private final PhaseRunRepository phaseRuns;
    private final HoldoutCheckRepository holdout;
    private final QualitySettingsRepository settings;

    @Inject
    public QualityLedger(EscapedDefectRepository escapedDefects, ReviewOutcomeRepository reviewOutcomes,
            PhaseRunRepository phaseRuns, HoldoutCheckRepository holdout, QualitySettingsRepository settings) {
        this.escapedDefects = escapedDefects;
        this.reviewOutcomes = reviewOutcomes;
        this.phaseRuns = phaseRuns;
        this.holdout = holdout;
        this.settings = settings;
    }

    QualityLedger(EscapedDefectRepository escapedDefects, ReviewOutcomeRepository reviewOutcomes,
            PhaseRunRepository phaseRuns) {
        this(escapedDefects, reviewOutcomes, phaseRuns, null, null);
    }

    public EscapedDefectRepository escapedDefects() {
        return escapedDefects;
    }

    public ReviewOutcomeRepository reviewOutcomes() {
        return reviewOutcomes;
    }

    public PhaseRunRepository phaseRuns() {
        return phaseRuns;
    }

    /** The holdout store, or null when this ledger was built without one. */
    public HoldoutCheckRepository holdout() {
        return holdout;
    }

    /** Whether the project turned holdout checks on. */
    public boolean holdoutEnabled(UUID projectId) {
        return holdout != null && settings != null && settings.holdoutChecksEnabled(projectId);
    }

    /** Whether the project turned testable plans on (card://JAVA-2847); a ledger built without settings means off. */
    public boolean testablePlansEnabled(UUID projectId) {
        return settings != null && settings.testablePlansEnabled(projectId);
    }

    /** Whether the project turned exhaustive review on (card://JAVA-2848); a ledger built without settings means off. */
    public boolean exhaustiveReviewEnabled(UUID projectId) {
        return settings != null && settings.exhaustiveReviewEnabled(projectId);
    }

    /** The card's checks when the project has the mechanism on, else none: what a contract and an exit read. */
    public List<HoldoutCheck> holdoutChecksOf(UUID projectId, UUID cardId) {
        return holdoutEnabled(projectId) ? holdout.listByCard(cardId) : List.of();
    }
}
