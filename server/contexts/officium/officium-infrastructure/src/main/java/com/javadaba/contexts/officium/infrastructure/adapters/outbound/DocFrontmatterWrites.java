package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocFrontmatterFields;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.UUID;

/** JAVA-2245: rewrites one page's {@code fm_*} columns, inside the caller's transaction. */
final class DocFrontmatterWrites {

    private DocFrontmatterWrites() {
    }

    /** The page's frontmatter, read from its body as it now stands. */
    static void replace(Connection connection, UUID pageId, int version, String body) throws SQLException {
        replace(connection, pageId, version, DocFrontmatterFields.of(body));
    }

    static void replace(Connection connection, UUID pageId, int version, DocFrontmatterFields fields)
            throws SQLException {
        try (PreparedStatement update = connection.prepareStatement("update officium_doc_page set fm_type = ?, "
                + "fm_status = ?, fm_tags = ?, fm_audience = ?, fm_description = ?, fm_version = ? where id = ?")) {
            update.setObject(1, fields == null ? null : fields.type(), Types.VARCHAR);
            update.setObject(2, fields == null ? null : fields.status(), Types.VARCHAR);
            update.setArray(3, array(connection, fields == null ? null : fields.tags()));
            update.setArray(4, array(connection, fields == null ? null : fields.audience()));
            update.setObject(5, fields == null ? null : fields.description(), Types.VARCHAR);
            update.setInt(6, version);
            update.setObject(7, pageId);
            update.executeUpdate();
        }
    }

    private static java.sql.Array array(Connection connection, java.util.List<String> values) throws SQLException {
        return values == null || values.isEmpty() ? null : connection.createArrayOf("text", values.toArray());
    }
}
