package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * card://JAVA-2246: a status line in the body is a second state beside the frontmatter's. A value in inline code
 * ({@code **Status:** `PARTIAL`}) is never seen, because inline code is removed before the check; this is accepted.
 */
class DocLintStatusLineTest {

    private static String page(String lead, String... sections) {
        return "---\ntitle: \"Status\"\ndescription: \"" + "d".repeat(130) + "\"\n"
                + "status: stable\naudience:\n  - developer\nlast_updated: 2026-10-21\n---\n\n"
                + "# Status\n\n" + lead + "\n\n" + String.join("\n\n", sections) + "\n";
    }

    private static List<DocLint.Finding> inline(String body) {
        return DocLint.lint(body).stream().filter(finding -> finding.rule().equals("status.inline")).toList();
    }

    private static int lineOf(String body, String text) {
        String[] lines = body.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].equals(text)) {
                return i + 1;
            }
        }
        throw new AssertionError("no line " + text);
    }

    @Test
    void aQuotedStatusLabelBeforeTheFirstH2IsFlaggedOnItsLine() {
        String body = page("> **Status:** PARTIAL", "## Part\n\nText.");

        assertThat(inline(body)).singleElement()
                .satisfies(finding -> assertThat(finding.line()).isEqualTo(lineOf(body, "> **Status:** PARTIAL")));
    }

    @Test
    void aQuotedLocalizedLabelWithAnEmojiAfterAnH2IsFlagged() {
        assertThat(inline(page("A lead.", "## Part\n\n> **Estado:** 🟡 PARCIAL (2026-08-06)"))).hasSize(1); // lang:es
    }

    @Test
    void proseAboutTheStatusFieldReportsNothing() {
        String prose = "The status field says what the page is.";

        assertThat(inline(page(prose, "## Part\n\n" + prose))).isEmpty();
    }

    @Test
    void aStatusLineInsideAFencedBlockReportsNothing() {
        assertThat(inline(page("A lead.", "## Part\n\n```text\n**Status:** PARTIAL\n```"))).isEmpty();
    }

    @Test
    void anUnquotedStatusParagraphAfterTheFirstH2IsOutOfScope() {
        assertThat(inline(page("A lead.", "## Part\n\nStatus: draft"))).isEmpty();
    }

    @Test
    void anotherLabelOrALabelWithNoStateWordReportsNothing() {
        assertThat(inline(page("**Cause:** the token expired\n\n**Status:** see the table below",
                "## Part\n\nText."))).isEmpty();
    }
}
