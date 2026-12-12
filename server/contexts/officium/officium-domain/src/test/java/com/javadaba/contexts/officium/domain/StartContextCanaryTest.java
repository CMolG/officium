package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.StartContextCanary.Alarm;
import com.javadaba.contexts.officium.domain.StartContextCanary.Start;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class StartContextCanaryTest {

    private static final Instant T0 = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-10T00:00:00Z");

    /** The 2026-10-23 loop starts ranged 72-89K; the flip took them to about 200K. */
    private static List<Start> flip(int before, int after, String beforeVersion, String afterVersion) {
        List<Start> sessions = new ArrayList<>();
        for (int i = 0; i < before; i++) {
            sessions.add(new Start(T0.plusSeconds(3600L * i), beforeVersion, 72_000 + (i * 800L)));
        }
        for (int i = 0; i < after; i++) {
            sessions.add(new Start(T0.plusSeconds(3600L * (before + i)), afterVersion, 200_000 + i * 100L));
        }
        return sessions;
    }

    @Test
    void theRecordedFlipRaisesOneAlarmThatNamesTheClientChange() {
        Optional<Alarm> alarm = StartContextCanary.check(flip(20, 3, "2.1.300", "2.1.325"), null, NOW);

        assertThat(alarm).isPresent();
        assertThat(alarm.get().fromVersions()).containsExactly("2.1.300");
        assertThat(alarm.get().toVersions()).containsExactly("2.1.325");
        assertThat(alarm.get().cause()).contains("2.1.300 -> 2.1.325");
    }

    @Test
    void aFourthSessionAfterTheJumpRaisesNoSecondAlarm() {
        List<Start> sessions = flip(20, 3, "2.1.300", "2.1.325");
        Alarm first = StartContextCanary.check(sessions, null, NOW).orElseThrow();
        sessions.add(new Start(T0.plusSeconds(3600L * 23), "2.1.325", 201_000));

        assertThat(StartContextCanary.check(sessions, first.jumpStart(), NOW)).isEmpty();
    }

    @Test
    void theSessionsAfterAJumpBecomeTheBaselineAndAnotherJumpAlarmsOnce() {
        List<Start> sessions = flip(20, 3, "2.1.300", "2.1.325");
        Alarm first = StartContextCanary.check(sessions, null, NOW).orElseThrow();
        for (int i = 0; i < 5; i++) {
            sessions.add(new Start(T0.plusSeconds(3600L * (23 + i)), "2.1.325", 200_500));
        }
        assertThat(StartContextCanary.check(sessions, first.jumpStart(), NOW)).isEmpty();
        for (int i = 0; i < 3; i++) {
            sessions.add(new Start(T0.plusSeconds(3600L * (28 + i)), "2.1.326", 400_000));
        }
        assertThat(StartContextCanary.check(sessions, first.jumpStart(), NOW)).isPresent();
    }

    @Test
    void aSmallJumpOrASmallPercentGivesNothing() {
        assertThat(StartContextCanary.check(flip(20, 3, "2.1.300", "2.1.325").stream()
                .map(s -> s.totalTokens() > 150_000 ? new Start(s.at(), s.clientVersion(), 84_000) : s)
                .toList(), null, NOW)).isEmpty();
        // +30% but only 10K on a 33K baseline.
        List<Start> small = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            small.add(new Start(T0.plusSeconds(3600L * i), "a", 33_000));
        }
        for (int i = 20; i < 23; i++) {
            small.add(new Start(T0.plusSeconds(3600L * i), "a", 43_000));
        }
        assertThat(StartContextCanary.check(small, null, NOW)).isEmpty();
    }

    @Test
    void aJumpOfOnlyTwelveThousandGivesNothing() {
        List<Start> sessions = flip(20, 3, "a", "a").stream()
                .map(s -> s.totalTokens() > 150_000 ? new Start(s.at(), "a", 84_000 + 12_000) : s).toList();
        assertThat(StartContextCanary.check(sessions, null, NOW)).isEmpty();
    }

    @Test
    void fewerThanFiveBaselineSessionsGiveNothing() {
        assertThat(StartContextCanary.check(flip(4, 3, "a", "b"), null, NOW)).isEmpty();
        assertThat(StartContextCanary.check(flip(5, 3, "a", "b"), null, NOW)).isPresent();
    }

    @Test
    void theSameVersionWithAJumpSaysTheClientIsUnchanged() {
        Alarm alarm = StartContextCanary.check(flip(20, 3, "2.1.300", "2.1.300"), null, NOW).orElseThrow();

        assertThat(alarm.toVersions()).isEmpty();
        assertThat(alarm.cause()).contains("client unchanged");
    }

    @Test
    void aBaselineOlderThanFourteenDaysDoesNotCount() {
        Instant later = T0.plusSeconds(86_400L * 20);
        assertThat(StartContextCanary.check(flip(20, 3, "a", "b"), null, later)).isEmpty();
    }
}
