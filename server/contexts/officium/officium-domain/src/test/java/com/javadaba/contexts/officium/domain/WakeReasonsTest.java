package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JAVA-1831: a project's closed list of wake reasons, and the contract that makes an agent's human card name one. */
class WakeReasonsTest {

    private static final WakeReasons.Listing LIST = WakeReasons.of(List.of(
            new WakeReasons.Reason("decision", "A decision only a person can make", "Product, spend"),
            new WakeReasons.Reason("secret", "A secret to hand over", null)));

    @Test
    void the_list_keeps_the_owners_order_and_trims_names() {
        WakeReasons.Listing list = WakeReasons.of(List.of(new WakeReasons.Reason("b", " Beta ", null),
                new WakeReasons.Reason("a", "Alpha", " h ")));
        assertThat(list.reasons()).extracting(WakeReasons.Reason::id).containsExactly("b", "a");
        assertThat(list.reasons().get(0).name()).isEqualTo("Beta");
        assertThat(list.reasons().get(1).hint()).isEqualTo("h");
    }

    @Test
    void a_broken_list_is_refused_with_the_field_that_broke() {
        assertInvalid(List.of(new WakeReasons.Reason("Bad Id", "x", null)), "reasons[0].id");
        assertInvalid(List.of(new WakeReasons.Reason("a", "x", null), new WakeReasons.Reason("a", "y", null)),
                "reasons[1].id");
        assertInvalid(List.of(new WakeReasons.Reason("a", "Same", null), new WakeReasons.Reason("b", "same", null)),
                "reasons[1].name");
        assertInvalid(List.of(new WakeReasons.Reason("a", " ", null)), "reasons[0].name");
        assertInvalid(List.of(new WakeReasons.Reason("a", "x", "h".repeat(301))), "reasons[0].hint");
        assertInvalid(java.util.stream.IntStream.range(0, 21)
                .mapToObj(i -> new WakeReasons.Reason("r" + i, "n" + i, null)).toList(), "reasons");
    }

    private static void assertInvalid(List<WakeReasons.Reason> input, String field) {
        assertThatThrownBy(() -> WakeReasons.of(input)).isInstanceOfSatisfying(WakeReasons.InvalidException.class,
                ex -> {
                    assertThat(ex.field()).isEqualTo(field);
                    assertThat(ex.code()).isEqualTo("wake_reasons_invalid");
                    assertThat(ex.httpStatus()).isEqualTo(422);
                });
    }

    @Test
    void the_wakes_a_person_line_matches_by_id_or_name_ignoring_case_and_decoration() {
        assertThat(WakeReasons.named(LIST, "Why.\n\nWakes a person: decision").orElseThrow().id())
                .isEqualTo("decision");
        assertThat(WakeReasons.named(LIST, "- **Wakes a person**: a SECRET to hand over.").orElseThrow().id())
                .isEqualTo("secret");
        assertThat(WakeReasons.named(LIST, "Wakes a person: 2. secret").orElseThrow().id()).isEqualTo("secret");
        assertThat(WakeReasons.named(LIST, "Wakes a person: boredom")).isEmpty();
        assertThat(WakeReasons.named(LIST, "No line here")).isEmpty();
    }

    @Test
    void an_agents_human_card_naming_no_reason_is_refused_with_the_list() {
        assertThatThrownBy(() -> HumanCardContract.requireReason(ActorKind.AGENT, Executor.HUMAN, LIST, null,
                "Decide the price."))
                .isInstanceOfSatisfying(WakeReasons.RequiredException.class, ex -> {
                    assertThat(ex.code()).isEqualTo("contract_unmet");
                    assertThat(ex.httpStatus()).isEqualTo(409);
                    assertThat(ex.reasons()).isEqualTo(LIST.reasons());
                    assertThat(ex.getMessage()).contains("decision (A decision only a person can make)")
                            .contains("Wakes a person: <reason>");
                });
        assertThatThrownBy(() -> HumanCardContract.requireReason(ActorKind.AGENT, Executor.HUMAN, LIST, "nope", ""))
                .isInstanceOf(WakeReasons.RequiredException.class).hasMessageContaining("not on the project's list");
    }

    @Test
    void a_reason_argument_or_a_line_passes_and_the_argument_comes_back_as_the_name_to_write() {
        assertThat(HumanCardContract.requireReason(ActorKind.AGENT, Executor.HUMAN, LIST, "secret", null))
                .isEqualTo("A secret to hand over");
        assertThat(HumanCardContract.requireReason(ActorKind.AGENT, Executor.HUMAN, LIST, null,
                "Wakes a person: decision")).isNull();
    }

    @Test
    void a_person_a_non_human_card_and_an_empty_list_are_never_refused() {
        assertThatCode(() -> HumanCardContract.requireReason(ActorKind.PERSON, Executor.HUMAN, LIST, null, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> HumanCardContract.requireReason(ActorKind.AGENT, Executor.AI, LIST, null, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> HumanCardContract.requireReason(ActorKind.AGENT, Executor.HUMAN,
                WakeReasons.Listing.OFF, null, null)).doesNotThrowAnyException();
    }
}
