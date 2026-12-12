package com.javadaba.contexts.officium.domain.routing;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A compiled routing profile, immutable once written (card://JAVA-2608): {@code <profile>@<version>}, its parent and
 * the anchor it is compared with, the hash of the cells it routed, its lifecycle status, and per cell the primary
 * model, its fallback chain and the deltas expected against the anchor. A routed model that is still provisional
 * keeps the whole lockfile from leaving {@code candidate}.
 */
public record RoutingLockfile(RoutingProfile profile, SemVer version, SemVer parentVersion, String anchorRef,
        String matrixHash, String policyHash, Status status, Map<String, Cell> cells, boolean promotable) {

    public enum Status {
        CANDIDATE, CANARY, ACTIVE, ARCHIVED;

        /** The lifecycle: candidate -> canary -> active -> archived; a rollback archives the active one. */
        public boolean canMoveTo(Status next) {
            return switch (this) {
                case CANDIDATE -> next == CANARY || next == ARCHIVED;
                case CANARY -> next == ACTIVE || next == ARCHIVED;
                case ACTIVE -> next == ARCHIVED;
                case ARCHIVED -> false;
            };
        }
    }

    /** One cell's routing: {@code primary} and its fallbacks, or blocked; the deltas expected against the anchor. */
    public record Cell(String primary, List<String> fallbacks, Double costReduction, Double qualityRetention,
            String blockedBecause) {

        public Cell {
            fallbacks = List.copyOf(fallbacks);
        }

        public boolean blocked() {
            return primary == null;
        }
    }

    public RoutingLockfile {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(status, "status");
        cells = new TreeMap<>(cells);
    }

    /** {@code eco@1.4.0}. */
    public String ref() {
        return profile.wire() + "@" + version;
    }

    /** This lockfile in the next lifecycle status; refused when the lifecycle does not allow it or it cannot leave candidate. */
    public RoutingLockfile moveTo(Status next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException(ref() + " cannot move from " + status + " to " + next);
        }
        if (status == Status.CANDIDATE && next == Status.CANARY && !promotable) {
            throw new IllegalStateException(ref() + " routes to a provisional model: it stays a candidate");
        }
        return new RoutingLockfile(profile, version, parentVersion, anchorRef, matrixHash, policyHash, next, cells,
                promotable);
    }

    /** A semantic version: MAJOR for policy, MINOR for a model moved between cells, PATCH for fallbacks and flags. */
    public record SemVer(int major, int minor, int patch) implements Comparable<SemVer> {

        public static final SemVer FIRST = new SemVer(1, 0, 0);

        public static SemVer parse(String text) {
            String[] parts = text.strip().split("\\.");
            if (parts.length != 3) {
                throw new IllegalArgumentException("a version is MAJOR.MINOR.PATCH: " + text);
            }
            return new SemVer(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }

        public SemVer bump(Change change) {
            return switch (change) {
                case MAJOR -> new SemVer(major + 1, 0, 0);
                case MINOR -> new SemVer(major, minor + 1, 0);
                case PATCH -> new SemVer(major, minor, patch + 1);
                case NONE -> this;
            };
        }

        @Override
        public int compareTo(SemVer o) {
            return major != o.major
                    ? Integer.compare(major, o.major)
                    : minor != o.minor ? Integer.compare(minor, o.minor) : Integer.compare(patch, o.patch);
        }

        @Override
        public String toString() {
            return major + "." + minor + "." + patch;
        }
    }

    /** What changed from the parent, largest first. */
    public enum Change {
        NONE, PATCH, MINOR, MAJOR
    }
}
