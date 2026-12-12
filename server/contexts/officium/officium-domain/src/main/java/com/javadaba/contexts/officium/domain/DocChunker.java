package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cuts a page into the chunks semantic search embeds (JAVA-1669): one per H2/H3 section, the text before the
 * first heading as the page's lead, and a section over {@link #MAX_CHARS} cut on paragraph breaks. Frontmatter
 * and fenced code never open a section. Each chunk carries the heading's anchor, so an answer can link to the
 * section and not only to the page.
 */
public final class DocChunker {

    /** A chunk's ceiling, in characters: about 500 tokens, well inside the embedding model's input. */
    public static final int MAX_CHARS = 2000;

    /** One chunk: the heading it sits under ({@code ""} for the lead), its anchor and its text. */
    public record Chunk(String heading, String anchor, String text) {
    }

    private DocChunker() {
    }

    public static List<Chunk> split(String body) {
        if (body == null || body.isBlank()) {
            return List.of();
        }
        String text = body.replaceFirst("(?s)\\A---\\r?\\n.*?\\r?\\n---\\r?\\n", "");
        List<Chunk> chunks = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        String heading = "";
        String anchor = "";
        StringBuilder section = new StringBuilder();
        boolean fenced = false;
        for (String line : text.split("\\r?\\n", -1)) {
            if (line.stripLeading().startsWith("```")) {
                fenced = !fenced;
            }
            if (!fenced && (line.startsWith("## ") || line.startsWith("### "))) {
                flush(chunks, heading, anchor, section);
                heading = line.replaceFirst("^#+\\s+", "").strip();
                anchor = unique(slug(heading), seen);
                section = new StringBuilder();
            } else {
                section.append(line).append('\n');
            }
        }
        flush(chunks, heading, anchor, section);
        return List.copyOf(chunks);
    }

    private static void flush(List<Chunk> chunks, String heading, String anchor, StringBuilder section) {
        String text = section.toString().strip();
        if (text.isEmpty() && heading.isEmpty()) {
            return;
        }
        for (String part : cut(text)) {
            chunks.add(new Chunk(heading, anchor, part));
        }
    }

    /** Whole paragraphs up to the ceiling; one paragraph over it is cut hard. */
    private static List<String> cut(String text) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : text.split("\\n\\s*\\n")) {
            for (String piece : hard(paragraph)) {
                if (current.length() > 0 && current.length() + piece.length() + 2 > MAX_CHARS) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
                current.append(current.length() > 0 ? "\n\n" : "").append(piece);
            }
        }
        parts.add(current.toString());
        return parts;
    }

    private static List<String> hard(String paragraph) {
        List<String> pieces = new ArrayList<>();
        for (int at = 0; at < paragraph.length(); at += MAX_CHARS) {
            pieces.add(paragraph.substring(at, Math.min(paragraph.length(), at + MAX_CHARS)));
        }
        return pieces.isEmpty() ? List.of("") : pieces;
    }

    private static String slug(String heading) {
        return heading.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
    }

    /** A second {@code a} becomes {@code a-1}, the way the page renderer numbers its anchors. */
    private static String unique(String slug, Map<String, Integer> seen) {
        int count = seen.merge(slug, 1, Integer::sum) - 1;
        return count == 0 ? slug : slug + "-" + count;
    }
}
