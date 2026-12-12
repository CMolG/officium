package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.DocLinks;
import java.sql.*;

/** A page and its derived indexes, within the caller's transaction. */
final class DocPageInsert {
    private DocPageInsert() {
    }
    static void insert(Connection connection, DocPage page) throws SQLException {
        String sql = "insert into officium_doc_page (id, project_id, path, title, body, version, created_by, "
                + "updated_by, created_at, updated_at, published_at, template) values (?, ?, ?, ?, ?, ?, "
                + "cast(? as jsonb), cast(? as jsonb), ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, page.id());
            statement.setObject(2, page.projectId());
            statement.setString(3, page.path());
            statement.setString(4, page.title());
            statement.setString(5, page.body());
            statement.setInt(6, page.version());
            statement.setString(7, OfficiumJson.writeActor(page.createdBy()));
            statement.setString(8, OfficiumJson.writeActor(page.updatedBy()));
            statement.setTimestamp(9, Timestamp.from(page.createdAt()));
            statement.setTimestamp(10, Timestamp.from(page.updatedAt()));
            statement.setTimestamp(11,
                    page.lifecycle().publishedAt() == null ? null : Timestamp.from(page.lifecycle().publishedAt()));
            statement.setBoolean(12, page.template());
            statement.executeUpdate();
            DocRedirectWrites.drop(connection, page);
            DocLinkWrites.replace(connection, page.projectId(), page.id(), page.version(),
                    DocLinks.extract(page.path(), page.body()));
            DocFrontmatterWrites.replace(connection, page.id(), page.version(), page.body());
        }
    }
}
