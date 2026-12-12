package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocPublicLink;
import com.javadaba.contexts.officium.domain.ports.DocPublicLinkRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;

/** JAVA-807: the public links of pages, in {@code officium_doc_public_link}. Only a token's hash is stored. */
@ApplicationScoped
public class JdbcDocPublicLinkRepository implements DocPublicLinkRepository {

    private static final String COLUMNS = "id, project_id, page_id, token_hash, created_by, created_at";

    private final DataSource dataSource;

    public JdbcDocPublicLinkRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<DocPublicLink> findByPage(UUID pageId) {
        return one("select " + COLUMNS + " from officium_doc_public_link where page_id = ?", pageId);
    }

    @Override
    public Optional<DocPublicLink> findByTokenHash(String tokenHash) {
        return one("select " + COLUMNS + " from officium_doc_public_link where token_hash = ?", tokenHash);
    }

    @Override
    public boolean insert(DocPublicLink link) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into officium_doc_public_link (" + COLUMNS + ") values (?, ?, ?, ?, ?, ?) "
                                + "on conflict do nothing")) {
            statement.setObject(1, link.id());
            statement.setObject(2, link.projectId());
            statement.setObject(3, link.pageId());
            statement.setString(4, link.tokenHash());
            statement.setObject(5, link.createdBy());
            statement.setTimestamp(6, Timestamp.from(link.createdAt()));
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save a public link", ex);
        }
    }

    @Override
    public boolean deleteByPage(UUID pageId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "delete from officium_doc_public_link where page_id = ?")) {
            statement.setObject(1, pageId);
            return statement.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to remove a public link", ex);
        }
    }

    private Optional<DocPublicLink> one(String sql, Object key) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, key);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read a public link", ex);
        }
    }

    private static DocPublicLink map(ResultSet rs) throws SQLException {
        return new DocPublicLink(rs.getObject("id", UUID.class), rs.getObject("project_id", UUID.class),
                rs.getObject("page_id", UUID.class), rs.getString("token_hash"),
                rs.getObject("created_by", UUID.class), rs.getTimestamp("created_at").toInstant());
    }
}
