package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2156: the whole matrix of who reads and writes holdout checks, by actor kind and status. */
class HoldoutVisibilityTest {

    @Test
    void anAgentIsDeniedInTheActionPhaseOnly() {
        for (Status status : Status.values()) {
            boolean action = status == Status.TODO || status == Status.DOING;
            assertThat(HoldoutVisibility.visible(ActorKind.AGENT, status)).as("agent in %s", status)
                    .isEqualTo(!action);
        }
    }

    @Test
    void aPersonReadsInEveryStatus() {
        for (Status status : Status.values()) {
            assertThat(HoldoutVisibility.visible(ActorKind.PERSON, status)).isTrue();
        }
    }

    @Test
    void anAgentWritesOnlyInRefineAndAPersonAnytime() {
        for (Status status : Status.values()) {
            assertThat(HoldoutVisibility.writable(ActorKind.AGENT, status)).isEqualTo(status == Status.REFINE);
            assertThat(HoldoutVisibility.writable(ActorKind.PERSON, status)).isTrue();
        }
    }
}
