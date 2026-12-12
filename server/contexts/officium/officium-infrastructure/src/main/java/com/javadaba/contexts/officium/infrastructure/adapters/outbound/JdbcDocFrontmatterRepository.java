package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocFrontmatterFields;
import com.javadaba.contexts.officium.domain.ports.DocFrontmatterRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** JAVA-2245: the backfill side of the {@code fm_*} columns of {@code officium_doc_page}. */
@ApplicationScoped
public class JdbcDocFrontmatterRepository implements DocFrontmatterRepository {

    private final DataSource dataSource;

    public JdbcDocFrontmatterRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<Unindexed> unindexed(int limit) {
        String sql = "select id, body, version from officium_doc_page "
                + "where fm_version is distinct from version order by updated_at limit ?";
        List<Unindexed> pages = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    pages.add(new Unindexed(rs.getObject("id", UUID.class), rs.getString("body"),
                            rs.getInt("version")));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the pages without frontmatter columns", ex);
        }
        return pages;
    }

    @Override
    public boolean index(UUID pageId, int version, DocFrontmatterFields fields) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement lock = connection.prepareStatement(
                    "select 1 from officium_doc_page where id = ? and version = ? for update")) {
                lock.setObject(1, pageId);
                lock.setInt(2, version);
                try (ResultSet rs = lock.executeQuery()) {
                    if (!rs.next()) {
                        connection.rollback();
                        return false;
                    }
                }
                DocFrontmatterWrites.replace(connection, pageId, version, fields);
                connection.commit();
                return true;
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to index the frontmatter of " + pageId, ex);
        }
    }
}
