package com.javadaba.contexts.officium.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DocLintVocabularyTest {

    private static String page(String tagsBlock) {
        return "---\ntitle: T\ndescription: d\ntype: reference\nstatus: draft\naudience:\n  - developer\n"
                + tagsBlock + "---\n\n# T\n\nBody.\n";
    }

    @Test
    void noVocabularyNeverFinds() {
        assertTrue(DocLintVocabulary.check(page("tags:\n  - anything\n"), List.of()).isEmpty());
    }

    @Test
    void tagInsideTheVocabularyIsQuiet() {
        assertTrue(DocLintVocabulary.check(page("tags:\n  - docs\n"), List.of("docs", "api")).isEmpty());
    }

    @Test
    void tagOutsideTheVocabularyIsFoundOnTheTagsLine() {
        var findings = DocLintVocabulary.check(page("tags:\n  - docs\n  - odd\n"), List.of("docs"));
        assertEquals(1, findings.size());
        assertEquals("frontmatter.tag-vocabulary", findings.get(0).rule());
        assertTrue(findings.get(0).message().contains("`odd`"));
        assertTrue(findings.get(0).line() > 0);
    }

    @Test
    void pageWithoutTagsOrFrontmatterHasNoVocabularyFinding() {
        assertTrue(DocLintVocabulary.check(page(""), List.of("docs")).isEmpty());
        assertTrue(DocLintVocabulary.check("# Plain\n", List.of("docs")).isEmpty());
    }

    @Test
    void policyLintAddsTheFindingToTheRegularOnes() {
        var policy = DocFrontmatterPolicy.of("warn", List.of("docs"));
        var findings = DocLintVocabulary.lint(page("tags:\n  - odd\n"), policy);
        assertTrue(findings.stream().anyMatch(f -> f.rule().equals("frontmatter.tag-vocabulary")));
        assertEquals(DocLint.lint(page("tags:\n  - odd\n")).size() + 1, findings.size());
    }
}
