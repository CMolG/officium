package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The frontmatter filters of a search and the graph's bounds (JAVA-2245). */
class DocFrontmatterSearchTest {

    private static final String BODY = "---\ntype: reference\nstatus: stable\ntags: [a, b]\naudience: [developer]\n"
            + "description: What it promises\n---\n# Title\n";

    private static DocSearchQuery filtered(String text, String type, String status, List<String> tags) {
        return DocSearchQuery.of(text, null, null, null, null, null, null, null, type, status, tags, List.of());
    }

    @Test
    void aPageWithoutFrontmatterHasNoFields() {
        assertThat(DocFrontmatterFields.of("# Title\n")).isNull();
    }

    @Test
    void aValueOutsideTheClosedListIsDropped() {
        DocFrontmatterFields fields = DocFrontmatterFields.of("---\ntype: nonsense\ntags: [x]\n---\n");
        assertThat(fields.type()).isNull();
        assertThat(fields.tags()).containsExactly("x");
    }

    @Test
    void everyTagMustMatch() {
        DocFrontmatterFields fields = DocFrontmatterFields.of(BODY);
        assertThat(fields.type()).isEqualTo("reference");
        assertThat(DocFrontmatterFields.matches(fields, "reference", null, List.of("a", "b"), List.of())).isTrue();
        assertThat(DocFrontmatterFields.matches(fields, null, null, List.of("a", "z"), List.of())).isFalse();
        assertThat(DocFrontmatterFields.matches(null, null, null, List.of("a"), List.of())).isFalse();
        assertThat(DocFrontmatterFields.matches(null, null, null, List.of(), List.of())).isTrue();
    }

    @Test
    void aBlankTextNeedsAFilter() {
        assertThatThrownBy(() -> filtered("", null, null, List.of())).isInstanceOfSatisfying(OfficiumException.class,
                ex -> assertThat(ex.code()).isEqualTo("text_required"));
        assertThat(filtered(null, "reference", null, List.of()).textless()).isTrue();
        assertThat(filtered("deploy", "reference", null, List.of()).textless()).isFalse();
    }

    @Test
    void aValueOutsideTheListIsInvalidFilter() {
        assertThatThrownBy(() -> filtered(null, "nonsense", null, List.of()))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("invalid_filter"));
    }

    @Test
    void depthThreeIsRefused() {
        assertThat(DocGraph.depth(null)).isEqualTo(1);
        assertThat(DocGraph.depth(2)).isEqualTo(2);
        assertThatThrownBy(() -> DocGraph.depth(3)).isInstanceOfSatisfying(OfficiumException.class,
                ex -> assertThat(ex.code()).isEqualTo("invalid_depth"));
    }

    @Test
    void directionDefaultsToBoth() {
        assertThat(DocGraph.Direction.of(null)).isEqualTo(DocGraph.Direction.BOTH);
        assertThat(DocGraph.Direction.of("in").out()).isFalse();
    }
}
