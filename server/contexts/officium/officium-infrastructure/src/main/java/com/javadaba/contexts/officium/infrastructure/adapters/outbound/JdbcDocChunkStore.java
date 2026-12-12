package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocSearchQuery;
import com.javadaba.contexts.officium.domain.ports.DocChunkStore;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** JAVA-1669: the section chunks and their vectors in {@code officium_doc_chunk}, the day spend in {@code officium_doc_embed_usage}. */
@ApplicationScoped
public class JdbcDocChunkStore implements DocChunkStore {

    private final DataSource dataSource;

    public JdbcDocChunkStore(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<Unchunked> unchunked(int limit) {
        String sql = "select id, project_id, body, version, published_at is not null as published "
                + "from officium_doc_page "
                + "where chunk_version is distinct from version and deleted_at is null and not template "
                + "order by updated_at desc limit ?";
        List<Unchunked> pages = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    pages.add(new Unchunked(rs.getObject("id", UUID.class), rs.getObject("project_id", UUID.class),
                            rs.getString("body"), rs.getInt("version"), rs.getBoolean("published")));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the pages without chunks", ex);
        }
        return pages;
    }

    @Override
    public long unchunkedCount() {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select count(*) from officium_doc_page "
                        + "where chunk_version is distinct from version and deleted_at is null and not template");
                ResultSet rs = statement.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to count the pages without chunks", ex);
        }
    }

    @Override
    public Map<String, float[]> vectorsOf(UUID pageId) {
        Map<String, float[]> vectors = new HashMap<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select heading, chunk_text, embedding from officium_doc_chunk where page_id = ?")) {
            statement.setObject(1, pageId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    vectors.put(DocChunkStore.key(rs.getString("heading"), rs.getString("chunk_text")),
                            unboxed((Float[]) rs.getArray("embedding").getArray()));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the vectors of " + pageId, ex);
        }
        return vectors;
    }

    @Override
    public boolean replace(UUID pageId, UUID projectId, int version, List<Stored> chunks) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                boolean current = mark(connection, pageId, version);
                if (current) {
                    rewrite(connection, pageId, projectId, version, chunks);
                }
                connection.commit();
                return current;
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to store the chunks of " + pageId, ex);
        }
    }

    private static boolean mark(Connection connection, UUID pageId, int version) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "update officium_doc_page set chunk_version = ? where id = ? and version = ?")) {
            statement.setInt(1, version);
            statement.setObject(2, pageId);
            statement.setInt(3, version);
            return statement.executeUpdate() == 1;
        }
    }

    private static void rewrite(Connection connection, UUID pageId, UUID projectId, int version,
            List<Stored> chunks) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "delete from officium_doc_chunk where page_id = ?")) {
            delete.setObject(1, pageId);
            delete.executeUpdate();
        }
        String sql = "insert into officium_doc_chunk (id, project_id, page_id, page_version, ord, heading, anchor, "
                + "chunk_text, embedding, created_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?, now())";
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            for (Stored chunk : chunks) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, projectId);
                insert.setObject(3, pageId);
                insert.setInt(4, version);
                insert.setInt(5, chunk.ord());
                insert.setString(6, chunk.heading());
                insert.setString(7, chunk.anchor());
                insert.setString(8, chunk.text());
                insert.setArray(9, connection.createArrayOf("float4", boxed(chunk.vector())));
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    @Override
    public List<Candidate> candidates(UUID projectId, UUID accountId, DocSearchQuery filters) {
        try (Connection connection = dataSource.getConnection()) {
            List<Object> params = new ArrayList<>();
            StringBuilder sql = new StringBuilder("select p.id, p.path, c.anchor, c.embedding "
                    + "from officium_doc_chunk c join officium_doc_page p on p.id = c.page_id "
                    + "where p.project_id = ? and p.deleted_at is null and not p.template "
                    + "and p.published_at is not null and c.page_version = p.version ");
            params.add(projectId);
            JdbcDocSearch.pageFilters(connection, sql, params, filters, accountId.toString());
            List<Candidate> chunks = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) {
                    statement.setObject(i + 1, params.get(i));
                }
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        chunks.add(new Candidate(rs.getObject("id", UUID.class), rs.getString("path"),
                                rs.getString("anchor"), unboxed((Float[]) rs.getArray("embedding").getArray())));
                    }
                }
            }
            return chunks;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the chunks of " + projectId, ex);
        }
    }

    @Override
    public long tokensOn(LocalDate day) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select tokens from officium_doc_embed_usage where day = ?")) {
            statement.setObject(1, day);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the embedding spend of " + day, ex);
        }
    }

    @Override
    public void addTokens(LocalDate day, long tokens) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into officium_doc_embed_usage (day, tokens) values (?, ?) on conflict (day) "
                                + "do update set tokens = officium_doc_embed_usage.tokens + excluded.tokens")) {
            statement.setObject(1, day);
            statement.setLong(2, tokens);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to record the embedding spend of " + day, ex);
        }
    }

    private static Float[] boxed(float[] vector) {
        Float[] out = new Float[vector.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = vector[i];
        }
        return out;
    }

    private static float[] unboxed(Float[] vector) {
        float[] out = new float[vector.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = vector[i];
        }
        return out;
    }
}
