package com.javadaba.contexts.officium.domain;

import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Markdown a public link shows (JAVA-807): the page's body with everything that points into the
 * project taken out. A mention becomes "@member"; a link to another page becomes its plain text; the page's
 * own files point at the public file address; any other page's file is dropped. Web links stay.
 */
public final class PublicDocBody {

    private static final Pattern LINK = Pattern.compile("(!?)\\[([^\\]\\n]*)]\\(\\s*<?([^)\\s>]*)>?[^)]*\\)");
    private static final Pattern AUTOLINK = Pattern.compile("<(?:doc|member)://[^>\\s]*>");
    private static final Pattern DEFINITION = Pattern
            .compile("(?m)^( {0,3}\\[[^\\]\\n]+]:[ \\t]*)<?([^\\s>]*)>?([^\\n]*)\\n?");
    private static final Pattern WEB = Pattern.compile("(?i)^(https?://|mailto:|#).*");

    private PublicDocBody() {
    }

    /** {@code fileUrl} maps one of this page's file names to the address the public page serves it from. */
    public static String of(String body, String pagePath, UnaryOperator<String> fileUrl) {
        if (body == null || body.isEmpty()) {
            return "";
        }
        String ownFiles = "doc://" + pagePath + "/_files/";
        String withoutAutolinks = AUTOLINK.matcher(body).replaceAll("");
        Matcher matcher = LINK.matcher(definitions(withoutAutolinks, ownFiles, fileUrl));
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    rewrite(matcher.group(1), matcher.group(2), matcher.group(3), ownFiles, fileUrl)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** A reference definition ({@code [id]: target}) is a link too: its target is held to the same rule. */
    private static String definitions(String body, String ownFiles, UnaryOperator<String> fileUrl) {
        return DEFINITION.matcher(body).replaceAll(match -> {
            String target = match.group(2);
            String kept = null;
            if (target.startsWith(ownFiles) && target.length() > ownFiles.length()) {
                kept = fileUrl.apply(target.substring(ownFiles.length()));
            } else if (WEB.matcher(target).matches()) {
                kept = target;
            }
            return kept == null ? "" : Matcher.quoteReplacement(match.group(1) + kept + match.group(3) + "\n");
        });
    }

    private static String rewrite(String bang, String text, String target, String ownFiles,
            UnaryOperator<String> fileUrl) {
        if (target.startsWith("member://")) {
            return "@member";
        }
        if (target.startsWith(ownFiles) && target.length() > ownFiles.length()) {
            return bang + "[" + text + "](" + fileUrl.apply(target.substring(ownFiles.length())) + ")";
        }
        if (WEB.matcher(target).matches()) {
            return bang + "[" + text + "](" + target + ")";
        }
        return text;
    }
}
