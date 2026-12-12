package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.PriorFailureSettings;
import com.javadaba.contexts.officium.domain.ProfileRecommendationSettings;
import com.javadaba.contexts.officium.domain.WritingSettings;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** The per-project quality settings (card://JAVA-1803): a project stores a feature's settings only when it sets them. */
public interface QualitySettingsRepository {

    /** The prior-failure settings the project stores, or empty when it stores none (the defaults apply). */
    Optional<PriorFailureSettings> priorFailures(UUID projectId);

    /** Replaces the project's prior-failure settings, recording who and when. */
    void savePriorFailures(UUID projectId, PriorFailureSettings settings, Actor by, Instant at);

    /** Drops the project's prior-failure settings, so the defaults apply again. */
    void resetPriorFailures(UUID projectId, Actor by, Instant at);

    /** The profile-recommendation bar the project stores, or empty when it stores none (the default applies). */
    Optional<ProfileRecommendationSettings> profileRecommendations(UUID projectId);

    /** Replaces the project's profile-recommendation bar, recording who and when. */
    void saveProfileRecommendations(UUID projectId, ProfileRecommendationSettings settings, Actor by, Instant at);

    /** Drops the project's profile-recommendation bar, so the default applies again. */
    void resetProfileRecommendations(UUID projectId, Actor by, Instant at);

    /** The writing-checker switch the project stores, or empty when it stores none (the checker is off). */
    Optional<WritingSettings> writing(UUID projectId);

    /** Replaces the project's writing-checker switch, recording who and when. */
    void saveWriting(UUID projectId, WritingSettings settings, Actor by, Instant at);

    /** Drops the project's writing-checker switch, so the checker is off again. */
    void resetWriting(UUID projectId, Actor by, Instant at);

    /** Whether the project turned holdout checks on (card://JAVA-2156); no stored setting means off. */
    boolean holdoutChecksEnabled(UUID projectId);

    /** Turns the project's holdout checks on or off, recording who and when. */
    void saveHoldoutChecksEnabled(UUID projectId, boolean enabled, Actor by, Instant at);

    /** Whether the project turned testable plans on (card://JAVA-2847); no stored setting means off. */
    boolean testablePlansEnabled(UUID projectId);

    /** Turns the project's testable plans on or off, recording who and when. */
    void saveTestablePlansEnabled(UUID projectId, boolean enabled, Actor by, Instant at);

    /** Whether the project turned exhaustive review on (card://JAVA-2848); no stored setting means off. */
    boolean exhaustiveReviewEnabled(UUID projectId);

    /** Turns the project's exhaustive review on or off, recording who and when. */
    void saveExhaustiveReviewEnabled(UUID projectId, boolean enabled, Actor by, Instant at);
}
