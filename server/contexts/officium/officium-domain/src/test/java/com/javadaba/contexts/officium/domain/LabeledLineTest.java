package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JAVA-849: the bold markers around a labeled line are not its value. */
class LabeledLineTest {

    private static final List<String> EMPTY = List.of(
            "**%s:**", "**%s:**   ", "**%s:**\t", "- **%s:**", "**%s:**\nnext line of text", "%s:", "- **%s**:");
    private static final List<String> VALUED = List.of(
            "%s: JAVA-30", "- %s: x", "**%s:** JAVA-30", "**%s**: x", "- **%s:** x", "%s: *see JAVA-30*",
            "**%s:** *italic*");

    private static boolean matches(Pattern pattern, String text) {
        return pattern.matcher(text).find();
    }

    @Test
    void an_empty_bold_line_has_no_value_for_an_entry_label_and_an_exit_label() {
        for (String label : List.of("Runbook", "Public contracts")) {
            Pattern line = CategoryContracts.labeledLine(label);
            for (String form : EMPTY) {
                assertThat(matches(line, form.formatted(label))).as(form.formatted(label)).isFalse();
            }
        }
    }

    @Test
    void every_form_with_a_value_still_passes() {
        for (String label : List.of("Runbook", "Public contracts")) {
            Pattern line = CategoryContracts.labeledLine(label);
            for (String form : VALUED) {
                assertThat(matches(line, form.formatted(label))).as(form.formatted(label)).isTrue();
            }
        }
    }

    @Test
    void the_fix_holds_for_a_line_built_with_alternation() {
        Pattern line = CategoryContracts.labeledLine("Slows down|Risk");
        assertThat(matches(line, "**Risk:**")).isFalse();
        assertThat(matches(line, "**Slows down:**  ")).isFalse();
        assertThat(matches(line, "**Risk:** the build")).isTrue();
    }

    @Test
    void an_agents_routine_card_with_an_empty_bold_runbook_is_refused_at_entry() {
        assertThat(CategoryContracts.namesRunbook("**Runbook:**")).isFalse();
        assertThatThrownBy(() -> CategoryContracts.requireEntry(ActorKind.AGENT, Executor.AI, Category.ROUTINE,
                null, Status.TODO, "Rotate the keys.\n\n**Runbook:**"))
                .isInstanceOf(OfficiumException.class)
                .satisfies(ex -> assertThat(((OfficiumException) ex).code()).isEqualTo("contract_unmet"));
        CategoryContracts.requireEntry(ActorKind.AGENT, Executor.AI, Category.ROUTINE, null, Status.TODO,
                "Rotate the keys.\n\n**Runbook:** JAVA-30");
    }
}
