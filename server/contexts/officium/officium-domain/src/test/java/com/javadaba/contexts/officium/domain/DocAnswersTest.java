package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The pure rules of AI answers over the documentation (JAVA-812). */
class DocAnswersTest {

    private static final Instant NOW = Instant.parse("2026-11-14T10:00:00Z");

    private static DocPageSummary page(DocLifecycle life, boolean template) {
        return new DocPageSummary(UUID.randomUUID(), "a/b", "B", 1, null, NOW, life, template);
    }

    @Test
    void onlyPublishedPagesMayBeSources() {
        assertThat(DocAnswers.mayBeSource(page(DocLifecycle.publishedAt(NOW), false))).isTrue();
        assertThat(DocAnswers.mayBeSource(page(DocLifecycle.unpublishedDraft(), false))).isFalse();
        assertThat(DocAnswers.mayBeSource(page(DocLifecycle.publishedAt(NOW), true))).isFalse();
    }

    @Test
    void aCitationOutsideTheSentSourcesIsDropped() {
        List<DocSource> sent = List.of(new DocSource("a/one", "One", "x"), new DocSource("a/two", "Two", "y"));
        assertThat(DocAnswers.realCitations(List.of("a/two", "invented", "a/two"), sent))
                .containsExactly(new DocAnswer.Citation("a/two", "Two"));
    }

    @Test
    void theMonthlyCountStartsOverOnTheFirstOfNextMonthUtc() {
        assertThat(DocAnswers.resetsAt(NOW)).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
        assertThat(DocAnswers.monthStart(NOW)).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThat(DocAnswers.resetsAt(Instant.parse("2026-12-31T23:59:59Z")))
                .isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void theQuotaErrorIs429AndNamesTheResetDate() {
        OfficiumException error = DocAnswers.quotaReached(NOW);
        assertThat(error.httpStatus()).isEqualTo(429);
        assertThat(error.code()).isEqualTo("quota_reached");
        assertThat(error.getMessage()).contains("2026-12-01");
    }

    @Test
    void aProviderFailureIsRetryable() {
        assertThat(DocAnswers.unavailable().httpStatus()).isEqualTo(503);
    }

    @Test
    void theQuestionIsTrimmedAndBounded() {
        assertThat(DocAnswers.question("  how do I deploy?  ")).isEqualTo("how do I deploy?");
        assertThatThrownBy(() -> DocAnswers.question("  ")).isInstanceOf(OfficiumException.class);
        assertThatThrownBy(() -> DocAnswers.question("x".repeat(DocAnswers.MAX_QUESTION + 1)))
                .isInstanceOf(OfficiumException.class);
    }
}
