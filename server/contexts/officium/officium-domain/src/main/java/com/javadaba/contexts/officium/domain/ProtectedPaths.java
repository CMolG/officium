package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A project's protected paths (card://JAVA-2159): globs of files no agent's card may change without a person, each with
 * its reason. Off until the owner sets it; {@link #OFF} is what a project with no row reads as.
 */
public record ProtectedPaths(boolean enabled, List<Entry> entries) {

    public static final ProtectedPaths OFF = new ProtectedPaths(false, List.of());
    public static final int ENTRIES_MAX = 50;
    public static final int REASON_MAX = 200;
    /** Hits kept on one hold; the rest are counted, since the paths come from whoever pushed. */
    public static final int HITS_MAX = 20;
    private static final int PATH_MAX = 300;

    /** What the owner sends. */
    public record Input(String glob, String reason) {
    }

    /** One stored entry, with the regular expression the server compiled from its glob. */
    public record Entry(String glob, String reason, String regex) {
    }

    /** A reported path that an entry covers. */
    public record Hit(String path, String glob, String reason) {
    }

    /** The paths a report matched, at most {@link #HITS_MAX} of them, and how many more there were. */
    public record Judgment(List<Hit> hits, int more) {

        public boolean held() {
            return !hits.isEmpty();
        }
    }

    public ProtectedPaths {
        entries = List.copyOf(entries);
    }

    /** The setting from the owner's input, every entry checked; refused naming the entry that is wrong. */
    public static ProtectedPaths of(boolean enabled, List<Input> input) {
        List<Input> given = input == null ? List.of() : input;
        if (given.size() > ENTRIES_MAX) {
            throw new OfficiumException("protected_paths_invalid", "At most " + ENTRIES_MAX + " protected paths", 422);
        }
        List<Entry> entries = new ArrayList<>();
        for (Input entry : given) {
            String glob = entry.glob() == null ? "" : entry.glob().strip();
            String reason = entry.reason() == null ? "" : entry.reason().strip();
            if (reason.isEmpty() || reason.length() > REASON_MAX) {
                throw new OfficiumException("protected_paths_invalid", "Protected path \"" + glob + "\" needs a reason "
                        + "of 1 to " + REASON_MAX + " characters", 422);
            }
            entries.add(new Entry(glob, reason, ProtectedPathGlob.regex(glob)));
        }
        return new ProtectedPaths(enabled, entries);
    }

    /** What {@code paths} touch: nothing when off or when the card already has them {@code allowed}. */
    public Judgment judge(List<String> paths, Set<String> allowed) {
        List<Hit> hits = new ArrayList<>();
        int more = 0;
        if (!enabled) {
            return new Judgment(List.of(), 0);
        }
        for (String raw : paths) {
            String path = ThirdPartyText.singleLine(raw, PATH_MAX);
            if (path.isEmpty() || allowed.contains(path)) {
                continue;
            }
            for (Entry entry : entries) {
                if (ProtectedPathGlob.matches(entry.regex(), path)) {
                    if (hits.size() < HITS_MAX) {
                        hits.add(new Hit(path, entry.glob(), entry.reason()));
                    } else {
                        more++;
                    }
                    break;
                }
            }
        }
        return new Judgment(List.copyOf(hits), more);
    }
}
