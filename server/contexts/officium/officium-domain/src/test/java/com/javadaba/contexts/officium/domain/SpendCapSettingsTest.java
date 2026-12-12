package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2157: the cap decision, with no I/O. */
class SpendCapSettingsTest {

    private static final SpendCapSettings USD = new SpendCapSettings(true, SpendCapSettings.Unit.USD, null,
            Map.of("feature", 20.0));

    @Test
    void aProjectWithNoSettingNeverStops() {
        assertThat(SpendCapSettings.OFF.decide("feature", null, 1_000_000)).isEqualTo(SpendCapSettings.Verdict.WITHIN);
        assertThat(SpendCapSettings.OFF.decide("feature", 1.0, 1_000_000)).isEqualTo(SpendCapSettings.Verdict.WITHIN);
    }

    @Test
    void stopsAtTheCapNotBelowIt() {
        assertThat(USD.decide("feature", null, 19.99)).isEqualTo(SpendCapSettings.Verdict.WITHIN);
        assertThat(USD.decide("feature", null, 20.0)).isEqualTo(SpendCapSettings.Verdict.STOP);
        assertThat(USD.decide("feature", null, 35.0)).isEqualTo(SpendCapSettings.Verdict.STOP);
    }

    @Test
    void aCardOverrideBeatsItsCategoryDefault() {
        assertThat(USD.decide("feature", 50.0, 30.0)).isEqualTo(SpendCapSettings.Verdict.WITHIN);
        assertThat(USD.decide("feature", 5.0, 6.0)).isEqualTo(SpendCapSettings.Verdict.STOP);
    }

    @Test
    void aCategoryWithNoDefaultAndNoOverrideHasNoCap() {
        assertThat(USD.capFor("bug", null)).isEmpty();
        assertThat(USD.decide("bug", null, 500.0)).isEqualTo(SpendCapSettings.Verdict.WITHIN);
    }

    @Test
    void quotaShareCountsPercentOfTheDeclaredQuota() {
        SpendCapSettings share = new SpendCapSettings(true, SpendCapSettings.Unit.QUOTA_SHARE, 200.0,
                Map.of("feature", 5.0));

        assertThat(share.inUnit(10.0)).isEqualTo(5.0);
        assertThat(share.decide("feature", null, 9.99)).isEqualTo(SpendCapSettings.Verdict.WITHIN);
        assertThat(share.decide("feature", null, 10.0)).isEqualTo(SpendCapSettings.Verdict.STOP);
    }

    @Test
    void quotaShareWithoutAQuotaIsRefused() {
        assertThatThrownBy(() -> new SpendCapSettings(true, SpendCapSettings.Unit.QUOTA_SHARE, null, Map.of()))
                .isInstanceOf(OfficiumException.class).hasMessageContaining("quotaUsd");
    }

    @Test
    void aZeroOrNegativeDefaultIsRefused() {
        assertThatThrownBy(() -> new SpendCapSettings(true, SpendCapSettings.Unit.USD, null, Map.of("bug", 0.0)))
                .isInstanceOf(OfficiumException.class);
    }

    @Test
    void theUnitRoundTripsThroughItsWireName() {
        assertThat(SpendCapSettings.Unit.fromWire("quota-share")).isEqualTo(SpendCapSettings.Unit.QUOTA_SHARE);
        assertThat(SpendCapSettings.Unit.QUOTA_SHARE.wire()).isEqualTo("quota-share");
        assertThatThrownBy(() -> SpendCapSettings.Unit.fromWire("eur")).isInstanceOf(OfficiumException.class);
    }
}
