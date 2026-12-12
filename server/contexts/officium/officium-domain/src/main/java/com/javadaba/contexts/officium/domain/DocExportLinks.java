package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites a page's {@code doc://} references into relative paths for a collection archive (JAVA-811): a
 * file reference becomes the path of that file inside the archive, a link to another page of the archive
 * becomes a relative {@code .md} path, and anything pointing outside the archive stays {@code doc://}.
 * Code (fenced blocks and inline spans) is left as written: a reference there is an example.
 */
public final class DocExportLinks {

    private static final Pattern REF = Pattern.compile(
            "doc://((?:[a-z0-9]+(?:-[a-z0-9]+)*/)*[a-z0-9]+(?:-[a-z0-9]+)*)(?:/_files/([a-z0-9][a-z0-9.-]*))?");
    private static final Pattern FENCE = Pattern.compile("^\s*(`{3,}|~{3,})");

    private DocExportLinks() {
    }

    /** The archive entry of a page. */
    public static String pageEntry(String pagePath) {
        return pagePath + ".md";
    }

    /** The archive entry of a page's file. */
    public static String fileEntry(String pagePath, String name) {
        return pagePath + "/_files/" + name;
    }

    /**
     * @param pagePath the page the body belongs to
     * @param pages    the paths of the pages in the archive
     * @param files    the entries ({@link #fileEntry}) of the files in the archive
     */
    public static String rewrite(String pagePath, String body, Set<String> pages, Set<String> files) {
        if (body == null || !body.contains("doc://")) {
            return body;
        }
        String dir = pagePath.contains("/") ? pagePath.substring(0, pagePath.lastIndexOf('/')) : "";
        List<String> out = new ArrayList<>();
        String fence = null;
        for (String line : body.split("\n", -1)) {
            Matcher marker = FENCE.matcher(line);
            if (marker.find()) {
                String run = marker.group(1);
                if (fence == null) {
                    fence = run;
                } else if (run.charAt(0) == fence.charAt(0) && run.length() >= fence.length()) {
                    fence = null;
                }
                out.add(line);
            } else {
                out.add(fence == null ? prose(line, dir, pages, files) : line);
            }
        }
        return String.join("\n", out);
    }

    /** Odd segments between backticks are inline code: they are copied untouched. */
    private static String prose(String line, String dir, Set<String> pages, Set<String> files) {
        if (!line.contains("doc://")) {
            return line;
        }
        String[] parts = line.split("`", -1);
        for (int i = 0; i < parts.length; i += 2) {
            parts[i] = replace(parts[i], dir, pages, files);
        }
        return String.join("`", parts);
    }

    private static String replace(String text, String dir, Set<String> pages, Set<String> files) {
        Matcher m = REF.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String page = m.group(1);
            String name = m.group(2);
            String target = null;
            String tail = "";
            if (name == null) {
                target = pages.contains(page) ? pageEntry(page) : null;
            } else {
                String trimmed = name.replaceAll("[.-]+$", "");
                tail = name.substring(trimmed.length());
                target = files.contains(fileEntry(page, trimmed)) ? fileEntry(page, trimmed) : null;
            }
            m.appendReplacement(sb,
                    Matcher.quoteReplacement(target == null ? m.group() : relative(dir, target) + tail));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String relative(String fromDir, String target) {
        String[] from = fromDir.isEmpty() ? new String[0] : fromDir.split("/");
        String[] to = target.split("/");
        int common = 0;
        while (common < from.length && common < to.length - 1 && from[common].equals(to[common])) {
            common++;
        }
        StringBuilder rel = new StringBuilder();
        for (int i = common; i < from.length; i++) {
            rel.append("../");
        }
        for (int i = common; i < to.length; i++) {
            rel.append(to[i]).append(i < to.length - 1 ? "/" : "");
        }
        return rel.toString();
    }
}
