package com.javadaba.contexts.officium.domain.writing;

import com.javadaba.contexts.officium.domain.DocLint.Finding;
import com.javadaba.contexts.officium.domain.writing.WritingCheck.TermNames;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WritingCheckTest {

    private static List<String> rules(String text, TermNames... terms) {
        return WritingCheck.check(text, List.of(terms)).stream().map(Finding::rule).toList();
    }

    @Test
    void aThirtyWordStepGetsOneLengthWarningNamingTheSentence() {
        String step = "1. Open the settings page of the project and then choose the option that turns the checker on "
                + "for every member of the team before you save the change to the project today";
        List<Finding> findings = WritingCheck.check(step, List.of());
        assertEquals(1, findings.stream().filter(f -> f.rule().equals("writing.W1")).count());
        assertTrue(findings.get(0).message().contains("Open the settings page"));
    }

    @Test
    void aShortSentenceIsClean() {
        assertEquals(List.of(), rules("The checker warns. It never refuses a write."));
    }

    @Test
    void aSemicolonWarnsOutsideCodeAndQuotes() {
        assertEquals(List.of("writing.W5"), rules("The card moves; the owner is told."));
        assertEquals(List.of(), rules("Run `a; b` now."));
        assertEquals(List.of(), rules("He wrote \"a; b\" in the log."));
        assertEquals(List.of(), rules("```\na; b\n```\nDone."));
    }

    @Test
    void aSynonymNamesTheCanonicalTerm() {
        List<Finding> findings = WritingCheck.check("Ask the worker to start.",
                List.of(new TermNames("agent", List.of("worker", "bot"))));
        assertEquals(1, findings.size());
        assertEquals("writing.W7", findings.get(0).rule());
        assertTrue(findings.get(0).message().contains("agent"));
        assertEquals(List.of(), rules("Networkers and workers-of-art.", new TermNames("agent", List.of("worker"))));
    }

    @Test
    void shouldAndMayWarnButAMonthDoesNot() {
        assertEquals(List.of("writing.W8"), rules("The page should list the cards."));
        assertEquals(List.of(), rules("It ships on May 5 for all."));
    }

    @Test
    void anAsideOfTwoWordsWarnsButAKeyDoesNot() {
        assertEquals(List.of("writing.W9"), rules("The card (the one in review) moves."));
        assertEquals(List.of(), rules("The card (JAVA-12) moves."));
    }

    @Test
    void passiveVoiceIsFlaggedAndGreenIsNot() {
        assertEquals(List.of("writing.W4"), rules("The card was moved by the loop."));
        assertEquals(List.of(), rules("The build is green."));
    }

    @Test
    void aStepWithItsConditionLastIsFlagged() {
        assertEquals(List.of("writing.W3"), rules("1. Restart the server if the port is busy."));
        assertEquals(List.of(), rules("1. If the port is busy, restart the server."));
    }

    @Test
    void frontmatterAndHeadingsAreSkipped() {
        assertEquals(List.of(), rules("---\ntitle: a; b\n---\n# A heading; with a semicolon\nShort text."));
    }
}
