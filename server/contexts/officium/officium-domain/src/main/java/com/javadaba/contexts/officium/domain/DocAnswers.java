package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The rules of AI answers over the documentation (JAVA-812), kept pure so each is asserted without a provider. */
public final class DocAnswers {

    /** Answers one project may be given per calendar month (UTC), on its owner's plan; a "no answer" is not counted. */
    public static final int MONTHLY_CAP = 200;
    /** Pages sent to the provider for one question. */
    public static final int MAX_SOURCES = 6;
    /** Characters of one page sent to the provider. */
    public static final int SOURCE_CHARS = 6000;
    public static final int MAX_QUESTION = 500;
    public static final int TIMEOUT_SECONDS = 15;

    private DocAnswers() {
    }

    public static String question(String raw) {
        if (raw == null || raw.isBlank()) {
            throw OfficiumException.badRequest("question_required", "Write the question to ask the pages");
        }
        String question = raw.strip();
        if (question.length() > MAX_QUESTION) {
            throw OfficiumException.badRequest("question_too_long",
                    "A question is at most " + MAX_QUESTION + " characters");
        }
        return question;
    }

    /** What is kept of a question: a digest, never the text. */
    public static String hash(String question) {
        try {
            byte[] text = question.strip().toLowerCase(java.util.Locale.ROOT)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(text));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is part of every JDK", ex);
        }
    }

    /** The first instant of next month, UTC: when the monthly count starts over. */
    public static Instant resetsAt(Instant now) {
        ZonedDateTime utc = now.atZone(ZoneOffset.UTC);
        return utc.toLocalDate().withDayOfMonth(1).plusMonths(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    public static Instant monthStart(Instant now) {
        return now.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    public static OfficiumException quotaReached(Instant now) {
        return new OfficiumException("quota_reached", "This project used its " + MONTHLY_CAP
                + " AI answers for this month; they start over on "
                + resetsAt(now).atZone(ZoneOffset.UTC).toLocalDate(),
                429);
    }

    public static OfficiumException unavailable() {
        return new OfficiumException("ai_unavailable", "The AI could not answer right now. Try again in a moment", 503);
    }

    /** A page may be sent to the provider only when it is published: never a draft, an archived, template or deleted one. */
    public static boolean mayBeSource(DocPageSummary page) {
        DocLifecycle life = page.lifecycle();
        return life.published() && !life.archived() && !life.trashed() && !page.template();
    }

    /** The cited paths that really were among the sources sent, in order and without repeats. */
    public static List<DocAnswer.Citation> realCitations(List<String> cited, List<DocSource> sent) {
        Set<String> seen = new LinkedHashSet<>();
        for (String path : cited) {
            seen.add(path);
        }
        return seen.stream()
                .flatMap(path -> sent.stream().filter(source -> source.path().equals(path)).findFirst().stream())
                .map(source -> new DocAnswer.Citation(source.path(), source.title(), source.anchor())).toList();
    }
}
