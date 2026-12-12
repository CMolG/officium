package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.javadaba.contexts.officium.application.CardDetailView;
import com.javadaba.contexts.officium.application.CardView;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code cards.get} {@code view: "changes"} (card://JAVA-3113). A card's version is not bumped by every write (a board
 * write, a comment, an outcome), so the version alone never says "unchanged". The {@code cursor} is opaque: the version
 * plus one short digest per section of what this caller sees (card fields, plan, review evidence, comments, time,
 * attachments, development, the rest). {@code unchanged} is claimed only when the whole cursor matches the current
 * digests. No snapshot is kept, so a mismatch names the sections that differ and answers the current plan and review
 * evidence; a cursor that cannot be read, or none, answers the same without naming sections and asserts nothing.
 */
final class McpCardChanges {

    private static final String PREFIX = "c1.";
    private static final List<String> SECTIONS = List.of("card", "plan", "review", "comments", "timeEntries",
            "attachments", "development", "other");
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    private McpCardChanges() {
    }

    static Map<String, Object> of(CardDetailView detail, String cursor, Map<String, Object> header) {
        CardView card = detail.card();
        List<String> digests = digests(detail);
        String current = PREFIX + Base64.getUrlEncoder().withoutPadding()
                .encodeToString((card.version() + ":" + String.join(",", digests)).getBytes(StandardCharsets.UTF_8));
        Map<String, Object> out = new LinkedHashMap<>(header);
        out.put("cursor", current);
        if (cursor != null && cursor.equals(current)) {
            out.put("unchanged", true);
            return out;
        }
        out.put("unchanged", false);
        List<String> previous = decode(cursor);
        if (previous == null) {
            out.put("changedSections", null);
            out.put("note", cursor == null
                    ? "No cursor given: nothing is asserted unchanged. Send this cursor back next time."
                    : "The cursor is not one this server issued (or an older format): the whole current state is "
                            + "answered. Send the new cursor next time.");
        } else {
            List<String> changed = new ArrayList<>();
            for (int i = 0; i < SECTIONS.size(); i++) {
                if (!digests.get(i).equals(previous.get(i))) {
                    changed.add(SECTIONS.get(i));
                }
            }
            out.put("changedSections", changed);
            out.put("note", "No snapshot of the earlier state is kept: the changed sections are named, and the "
                    + "current plan and review evidence follow. Re-read the sections in full for the rest.");
        }
        out.put("current", summary(detail));
        out.put("plan", McpCardViews.plan(detail));
        out.put("review", McpCardViews.review(detail));
        out.put("reread", Map.of("operation", "cards.get", "params",
                Map.of("projectId", card.projectId().toString(), "keyOrId", card.key(), "view", "full")));
        return out;
    }

    private static ObjectNode summary(CardDetailView detail) {
        CardView card = detail.card();
        ObjectNode current = MAPPER.createObjectNode();
        current.put("key", card.key());
        current.put("title", card.title());
        current.put("status", card.status());
        current.put("runState", card.runState());
        current.put("updatedAt", String.valueOf(card.updatedAt()));
        current.put("comments", detail.comments().size());
        current.put("lastCommentAt", detail.comments().isEmpty()
                ? null
                : String.valueOf(detail.comments().stream().map(c -> c.createdAt()).max(java.util.Comparator
                        .naturalOrder()).orElse(null)));
        current.put("sendBacks", card.reviewReturns() == null ? 0 : card.reviewReturns().size());
        current.put("outcomes", card.reviewOutcomes() == null ? 0 : card.reviewOutcomes().size());
        return current;
    }

    /** One digest per section, in {@link #SECTIONS} order. Holdout checks are never viewed, so never digested. */
    private static List<String> digests(CardDetailView detail) {
        ObjectNode card = MAPPER.valueToTree(detail.card());
        ObjectNode plan = MAPPER.createObjectNode();
        for (String field : List.of("title", "actionPlan", "workflow", "workflowFrom", "workflowProblems",
                "checkpointProgress")) {
            plan.set(field, card.remove(field));
        }
        ObjectNode review = MAPPER.createObjectNode();
        for (String field : List.of("reviewReturns", "reviewOutcomes", "reviewRework")) {
            review.set(field, card.remove(field));
        }
        ObjectNode other = MAPPER.createObjectNode();
        other.set("epicChildren", MAPPER.valueToTree(detail.epicChildren()));
        other.set("epicChildrenOpen", MAPPER.valueToTree(detail.epicChildrenOpen()));
        other.set("form", MAPPER.valueToTree(detail.form()));
        other.set("checkpoints", MAPPER.valueToTree(detail.checkpoints()));
        return List.of(digest(card), digest(plan), digest(review), digest(MAPPER.valueToTree(detail.comments())),
                digest(MAPPER.valueToTree(detail.timeEntries())), digest(MAPPER.valueToTree(detail.attachments())),
                digest(MAPPER.valueToTree(detail.development())), digest(other));
    }

    private static String digest(JsonNode node) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(MAPPER.writeValueAsString(node).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 5; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException | com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The per-section digests of a cursor this server issued; null for anything else. */
    private static List<String> decode(String cursor) {
        if (cursor == null || !cursor.startsWith(PREFIX)) {
            return null;
        }
        try {
            String body = new String(Base64.getUrlDecoder().decode(cursor.substring(PREFIX.length())),
                    StandardCharsets.UTF_8);
            List<String> parts = List.of(body.substring(body.indexOf(':') + 1).split(",", -1));
            return body.contains(":") && parts.size() == SECTIONS.size() ? parts : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
