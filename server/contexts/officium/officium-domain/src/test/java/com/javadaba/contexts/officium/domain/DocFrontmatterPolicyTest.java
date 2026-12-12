package com.javadaba.contexts.officium.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DocFrontmatterPolicyTest {

    @Test
    void defaultsWarnWithNoVocabulary() {
        var policy = DocFrontmatterPolicy.defaults();
        assertFalse(policy.refuses());
        assertEquals("warn", policy.modeName());
        assertTrue(policy.tagVocabulary().isEmpty());
    }

    @Test
    void refuseIsParsed() {
        assertTrue(DocFrontmatterPolicy.of("refuse", List.of("a")).refuses());
    }

    @Test
    void unknownModeIsRejected() {
        var e = assertThrows(OfficiumException.class, () -> DocFrontmatterPolicy.of("block", List.of()));
        assertEquals("invalid_agent_frontmatter", e.code());
    }

    @Test
    void vocabularyBoundsOnCount() {
        assertEquals(0, DocFrontmatterPolicy.of("warn", List.of()).tagVocabulary().size());
        assertEquals(200, DocFrontmatterPolicy.of("warn", tags(200)).tagVocabulary().size());
        assertInvalid(tags(201));
    }

    @Test
    void vocabularyBoundsOnLength() {
        assertEquals(1, DocFrontmatterPolicy.of("warn", List.of("a".repeat(40))).tagVocabulary().size());
        assertInvalid(List.of("a".repeat(41)));
        assertInvalid(List.of(""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Foo", "a--b", "-a", "a-", "a b", "a_b"})
    void vocabularyMustBeKebabCase(String tag) {
        assertInvalid(List.of(tag));
    }

    @Test
    void duplicatesAreRejected() {
        assertInvalid(List.of("a", "b", "a"));
    }

    private static void assertInvalid(List<String> vocabulary) {
        var e = assertThrows(OfficiumException.class, () -> DocFrontmatterPolicy.of("warn", vocabulary));
        assertEquals("invalid_tag_vocabulary", e.code());
    }

    private static List<String> tags(int n) {
        return IntStream.range(0, n).mapToObj(i -> "t" + i).toList();
    }
}
