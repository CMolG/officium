package com.javadaba.contexts.officium.application.github;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The parts of an {@code issues} webhook delivery the intake reads (JAVA-2158), taken with {@link JsonNode#path}. */
public final class GithubIssueEvents {

    private GithubIssueEvents() {
    }

    /** {@code label} is the label a {@code labeled} action added; {@code labels} every label on the issue. */
    public record Issue(String action, String repo, long id, int number, String title, String body, String url,
            String author, String label, List<String> labels, String sender, boolean senderIsBot) {
    }

    public static Issue issue(JsonNode payload) {
        JsonNode issue = payload.path("issue");
        List<String> labels = new ArrayList<>();
        for (JsonNode label : issue.path("labels")) {
            labels.add(label.path("name").asText("").toLowerCase(Locale.ROOT));
        }
        JsonNode sender = payload.path("sender");
        String login = sender.path("login").asText("");
        boolean bot = "Bot".equalsIgnoreCase(sender.path("type").asText("")) || login.endsWith("[bot]");
        return new Issue(payload.path("action").asText(""),
                payload.path("repository").path("full_name").asText("").toLowerCase(Locale.ROOT),
                issue.path("id").asLong(0), issue.path("number").asInt(0), issue.path("title").asText(""),
                issue.path("body").asText(""), issue.path("html_url").asText(""),
                issue.path("user").path("login").asText(""),
                payload.path("label").path("name").asText("").toLowerCase(Locale.ROOT), labels, login, bot);
    }
}
