package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.javadaba.contexts.officium.domain.DocFrontmatterPolicy;
import com.javadaba.contexts.officium.domain.DocSettings;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The SQL of {@code officium_doc_settings} (JAVA-794, JAVA-1767, JAVA-2244), kept out of the history repository.
 * The tag vocabulary is a jsonb array read through Jackson's tree model, like {@link OfficiumJson}.
 */
final class JdbcDocSettings {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JdbcDocSettings() {
    }

    static DocSettings read(Connection connection, UUID projectId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "select history_days, version, updated_by, updated_at, icon_culture, agent_frontmatter, "
                        + "cast(tag_vocabulary as text) as tag_vocabulary from officium_doc_settings "
                        + "where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return DocSettings.defaults(projectId);
                }
                return new DocSettings(projectId, rs.getInt("history_days"), rs.getInt("version"),
                        OfficiumJson.readActor(rs.getString("updated_by")), rs.getTimestamp("updated_at").toInstant(),
                        rs.getString("icon_culture"), DocFrontmatterPolicy.of(rs.getString("agent_frontmatter"),
                                readTags(rs.getString("tag_vocabulary"))));
            }
        }
    }

    static boolean insert(Connection connection, DocSettings settings) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "insert into officium_doc_settings (project_id, history_days, version, updated_by, updated_at, "
                        + "icon_culture, agent_frontmatter, tag_vocabulary) "
                        + "values (?, ?, ?, cast(? as jsonb), ?, ?, ?, cast(? as jsonb)) on conflict do nothing")) {
            statement.setObject(1, settings.projectId());
            statement.setInt(2, settings.historyDays());
            statement.setInt(3, settings.version());
            statement.setString(4, OfficiumJson.writeActor(settings.updatedBy()));
            statement.setTimestamp(5, Timestamp.from(settings.updatedAt()));
            statement.setString(6, settings.iconCulture());
            statement.setString(7, settings.policy().modeName());
            statement.setString(8, writeTags(settings.policy().tagVocabulary()));
            return statement.executeUpdate() == 1;
        }
    }

    static boolean update(Connection connection, DocSettings settings, int expectedVersion) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "update officium_doc_settings set history_days = ?, version = ?, updated_by = cast(? as jsonb), "
                        + "icon_culture = ?, agent_frontmatter = ?, tag_vocabulary = cast(? as jsonb), "
                        + "updated_at = ? where project_id = ? and version = ?")) {
            statement.setInt(1, settings.historyDays());
            statement.setInt(2, settings.version());
            statement.setString(3, OfficiumJson.writeActor(settings.updatedBy()));
            statement.setString(4, settings.iconCulture());
            statement.setString(5, settings.policy().modeName());
            statement.setString(6, writeTags(settings.policy().tagVocabulary()));
            statement.setTimestamp(7, Timestamp.from(settings.updatedAt()));
            statement.setObject(8, settings.projectId());
            statement.setInt(9, expectedVersion);
            return statement.executeUpdate() == 1;
        }
    }

    private static String writeTags(List<String> tags) {
        ArrayNode array = MAPPER.createArrayNode();
        tags.forEach(array::add);
        return array.toString();
    }

    private static List<String> readTags(String json) {
        List<String> tags = new ArrayList<>();
        try {
            for (JsonNode node : MAPPER.readTree(json == null ? "[]" : json)) {
                tags.add(node.asText());
            }
        } catch (Exception unreadable) {
            throw new IllegalStateException("Unable to read the tag vocabulary " + json, unreadable);
        }
        return tags;
    }
}
