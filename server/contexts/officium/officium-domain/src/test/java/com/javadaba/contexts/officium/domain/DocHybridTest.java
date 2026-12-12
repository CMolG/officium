package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocHybridTest {

    @Test
    void aPageBothListsRankHighBeatsOneOnlyOneListFound() {
        List<String> fused = DocHybrid.fuse(List.of("a", "b", "c"), List.of("c", "d", "a"), 10);

        assertThat(fused).containsExactly("a", "c", "b", "d");
    }

    @Test
    void theLimitCutsTheFusedListAndTiesKeepTheLexicalOrder() {
        assertThat(DocHybrid.fuse(List.of("x", "y"), List.of("z"), 2)).containsExactly("x", "z");
    }

    @Test
    void anEmptySideLeavesTheOtherSidesOrder() {
        assertThat(DocHybrid.fuse(List.of(), List.of("s1", "s2"), 5)).containsExactly("s1", "s2");
        assertThat(DocHybrid.fuse(List.of("l1", "l2"), List.of(), 5)).containsExactly("l1", "l2");
    }
}
