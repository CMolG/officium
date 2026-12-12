package com.javadaba.contexts.officium.domain;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * The one glob dialect of a project's protected paths (card://JAVA-2159, decision 8). {@code **}{@code /} is any run
 * of directories, none included; {@code **} any run of characters; {@code *} any run without a slash; {@code ?} one
 * character without a slash. No braces, no negation. The pattern covers the whole repository-relative path, with
 * forward slashes. It compiles to an anchored regular expression in the subset bash's ERE and .NET share, which the
 * server serves beside the glob so the hooks match with the same expression.
 */
public final class ProtectedPathGlob {

    public static final int GLOB_MAX = 200;

    private ProtectedPathGlob() {
    }

    /** The anchored regular expression of {@code glob}; refused with the reason when the glob is not in the dialect. */
    public static String regex(String glob) {
        if (glob == null || glob.isBlank() || glob.length() > GLOB_MAX) {
            throw invalid(glob, "a glob is 1 to " + GLOB_MAX + " characters");
        }
        if (glob.startsWith("!") || glob.contains("{") || glob.contains("}") || glob.contains("\\")
                || glob.startsWith("/")) {
            throw invalid(glob, "no braces, negation, backslashes or leading slash: a path relative to the repository");
        }
        StringBuilder regex = new StringBuilder("^");
        int i = 0;
        while (i < glob.length()) {
            char c = glob.charAt(i);
            if (glob.startsWith("**/", i)) {
                regex.append("(.*/)?");
                i += 3;
            } else if (glob.startsWith("**", i)) {
                regex.append(".*");
                i += 2;
            } else {
                regex.append(c == '*' ? "[^/]*" : c == '?' ? "[^/]" : quote(c));
                i++;
            }
        }
        String compiled = regex.append('$').toString();
        try {
            Pattern.compile(compiled);
        } catch (PatternSyntaxException ex) {
            throw invalid(glob, "it does not compile");
        }
        return compiled;
    }

    /** Whether the repository-relative {@code path} is covered by a regular expression {@link #regex} made. */
    public static boolean matches(String regex, String path) {
        return Pattern.compile(regex).matcher(path).matches();
    }

    private static String quote(char c) {
        return ".+()[]^$|".indexOf(c) >= 0 ? "\\" + c : String.valueOf(c);
    }

    private static OfficiumException invalid(String glob, String why) {
        return new OfficiumException("protected_paths_invalid", "Protected path \"" + glob + "\": " + why, 422);
    }
}
