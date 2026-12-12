package com.javadaba.contexts.officium.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Everything that decided how a phase of a card ran (card://JAVA-2193): the project, the profile, the category, the
 * phase, the role and its model and effort, the mods, the tool tier, the workflow that governed it, and the harness
 * revision and Officium release in force. Two phase runs with the same point are comparable; any difference is a
 * different point. Time and card are left out on purpose, so the same configuration on two days is one point.
 */
public record ExecutionPoint(String projectId, String profileId, String category, String phase, String role,
        String model, String effort, List<String> mods, String toolTier, String workflowRef, String harnessRevision,
        String officiumRelease) {

    private static final String SEPARATOR = "\u001f";
    private static final String ABSENT = "\u0000";

    public ExecutionPoint {
        mods = mods == null ? List.of() : mods.stream().filter(Objects::nonNull).distinct().sorted().toList();
    }

    /** A hex SHA-256 over the fields in a fixed order: stable across days, JVMs and the order the mods came in. */
    public String id() {
        String canonical = Stream.of(projectId, profileId, category, phase, role, model, effort,
                String.join(",", mods), toolTier, workflowRef, harnessRevision, officiumRelease)
                .map(value -> value == null ? ABSENT : value).collect(Collectors.joining(SEPARATOR));
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is part of every JVM", ex);
        }
    }

    /** The mods as one column value: comma-joined, sorted (null when there are none). */
    public String modsColumn() {
        return mods.isEmpty() ? null : String.join(",", mods);
    }

    public static List<String> modsOf(String column) {
        return column == null || column.isBlank() ? List.of() : List.of(column.split(","));
    }
}
