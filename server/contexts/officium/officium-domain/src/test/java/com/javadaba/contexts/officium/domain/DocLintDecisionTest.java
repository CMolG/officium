package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class DocLintDecisionTest {
    static final String CLEAN = """
            ---
            title: Use one decision record
            description: Record the reasons for using one decision page, the alternatives considered, and the consequences so future authors can understand the choice.
            type: decision
            status: accepted
            audience:
              - developer
            last_updated: 2026-12-09
            date: 2026-12-09
            card: JAVA-2888
            supersedes: null
            supersededBy: null
            ---

            # Use one decision record

            Authors record a choice and its reasons so future changes can build on it.

            ## Context

            Authors need a durable record of each choice.

            ## Decision

            Keep one page for each choice.

            ## Alternatives weighed

            A comment is easy to write but difficult to discover later.

            ## Consequences

            Authors can find the choice and its reasons together.
            """;

    @ParameterizedTest
    @ValueSource(strings = {"proposed", "accepted", "superseded", "deprecated"})
    void accepts_each_decision_status_without_an_ordinary_status_notice(String status) {
        String page = CLEAN.replace("status: accepted", "status: " + status);
        if (status.equals("accepted")) {
            page = page.replace("supersedes: null", "supersedes: adr/0001-old-choice");
        } else if (status.equals("superseded")) {
            page = page.replace("supersededBy: null", "supersededBy: adr/0003-new-choice");
        }
        assertThat(DocLint.lint(page)).isEmpty();
    }

    // card://JAVA-2888: decision statuses must not escape the shared body-status check.
    @ParameterizedTest
    @ValueSource(strings = {"proposed", "accepted", "superseded", "deprecated"})
    void a_decision_status_before_the_first_h2_is_reported_at_its_line(String status) {
        String page = CLEAN.replace("status: accepted", "status: " + status)
                .replace("## Context", "**Status:** " + status + "\n\n## Context");
        assertThat(DocLint.lint(page)).filteredOn(finding -> finding.rule().equals("status.inline"))
                .singleElement().satisfies(finding -> {
                    assertThat(finding.line()).isEqualTo(19);
                    assertThat(finding.message()).contains("frontmatter", "status");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"proposed", "accepted", "superseded", "deprecated"})
    void a_quoted_decision_status_after_an_h2_is_reported(String status) {
        String page = CLEAN.replace("status: accepted", "status: " + status)
                .replace("## Context", "## Context\n\n> **Status:** " + status);
        assertThat(DocLint.lint(page)).filteredOn(finding -> finding.rule().equals("status.inline"))
                .singleElement().satisfies(finding -> assertThat(finding.line()).isEqualTo(21));
    }

    @ParameterizedTest
    @ValueSource(strings = {"proposed", "accepted", "superseded", "deprecated"})
    void decision_status_values_in_inline_code_remain_examples(String status) {
        String page = CLEAN.replace("status: accepted", "status: " + status)
                .replace("## Context", "**Status:** `" + status + "`\n\n## Context\n\n> **Status:** `" + status + "`");
        assertThat(DocLint.lint(page)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"status", "date", "card", "supersedes", "supersededBy"})
    void names_each_omitted_decision_field(String field) {
        assertThat(DocLint.lint(CLEAN.replaceAll("(?m)^" + field + ":.*\n", "")))
                .anySatisfy(finding -> {
                    assertThat(finding.rule()).isEqualTo("frontmatter.required");
                    assertThat(finding.message()).contains("`" + field + "`");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"Context", "Decision", "Alternatives weighed", "Consequences"})
    void names_each_omitted_decision_section(String heading) {
        assertThat(DocLint.lint(CLEAN.replace("## " + heading + "\n", "")))
                .anySatisfy(finding -> {
                    assertThat(finding.rule()).isEqualTo("section.required");
                    assertThat(finding.message()).contains("\"" + heading + "\"");
                });
    }

    @Test
    void an_unknown_decision_status_is_reported_at_its_line() {
        assertThat(DocLint.lint(CLEAN.replace("status: accepted", "status: stable")))
                .anySatisfy(finding -> {
                    assertThat(finding.rule()).isEqualTo("frontmatter.enum");
                    assertThat(finding.line()).isEqualTo(5);
                    assertThat(finding.message()).contains("status", "stable");
                });
    }

    @Test
    void a_heading_inside_a_fence_does_not_supply_a_required_section() {
        assertThat(DocLint.lint(CLEAN.replace("## Context", "```text\n## Context\n```")))
                .anySatisfy(finding -> {
                    assertThat(finding.rule()).isEqualTo("section.required");
                    assertThat(finding.message()).contains("Context");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"date: 2026-02-30", "date: 09-12-2026", "card: invalid", "card: null",
            "supersedes: ", "supersededBy: https://example.com/adr/1", "supersedes: ../other",
            "supersedes: \"null\""})
    void rejects_malformed_decision_metadata(String replacement) {
        String field = replacement.substring(0, replacement.indexOf(':'));
        assertThat(DocLint.lint(CLEAN.replaceAll("(?m)^" + field + ":.*$", replacement)))
                .anySatisfy(finding -> {
                    assertThat(finding.rule()).startsWith("frontmatter.");
                    assertThat(finding.message()).contains("`" + field + "`");
                });
    }

    @Test
    void an_explanation_keeps_its_sections_and_status_vocabulary() {
        String page = CLEAN.replace("type: decision", "type: explanation")
                .replace("status: accepted", "status: stable")
                .replace("## Context", "## Key concepts").replace("## Decision", "## Overview")
                .replace("## Alternatives weighed", "## FAQ").replace("## Consequences", "## Next steps");
        assertThat(DocLint.lint(page)).isEmpty();
        assertThat(DocLint.lint(page.replace("status: stable", "status: accepted")))
                .anySatisfy(finding -> {
                    assertThat(finding.rule()).isEqualTo("frontmatter.enum");
                    assertThat(finding.message()).contains("status", "accepted");
                });
    }
}
