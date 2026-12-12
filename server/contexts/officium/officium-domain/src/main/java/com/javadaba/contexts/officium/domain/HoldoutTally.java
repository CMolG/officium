package com.javadaba.contexts.officium.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What a period's holdout verdicts say (card://JAVA-2156): how many exits from review answered holdout checks, how many
 * of those found a failure, and how many of the failures are ones only a holdout check caught (the send-back said the
 * visible acceptance criteria were met). A check nobody could verify is counted apart from one that passed or failed.
 */
public final class HoldoutTally {

    /** The counts. {@code checksAnswered} is the passes and the failures; {@code checksNotVerified} is the rest. */
    public record Counts(int reviewExits, int exitsWithFailure, int holdoutOnlyFailures, int checksAnswered,
            int checksFailed, int checksNotVerified) {
    }

    private HoldoutTally() {
    }

    public static Counts of(List<HoldoutVerdict> verdicts) {
        Set<UUID> exits = new HashSet<>();
        Set<UUID> failed = new HashSet<>();
        Set<UUID> holdoutOnly = new HashSet<>();
        int answered = 0;
        int failures = 0;
        int notVerified = 0;
        for (HoldoutVerdict row : verdicts) {
            exits.add(row.exitId());
            switch (row.verdict()) {
                case "fail" -> {
                    answered++;
                    failures++;
                    failed.add(row.exitId());
                    if (Boolean.TRUE.equals(row.visibleCriteriaMet())) {
                        holdoutOnly.add(row.exitId());
                    }
                }
                case "pass" -> answered++;
                default -> notVerified++;
            }
        }
        return new Counts(exits.size(), failed.size(), holdoutOnly.size(), answered, failures, notVerified);
    }
}
