package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.javadaba.contexts.officium.domain.Term;
import com.javadaba.contexts.officium.domain.ports.TermRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The term store (JAVA-1830, changeset 071), table {@code officium_term}. Columns are read one by one and the
 * synonyms, a jsonb array, through the tree model, so a native build needs no reflective deserialization.
 */
@ApplicationScoped
public class JdbcTermRepository implements TermRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String COLUMNS = "id, project_id, canonical, kind, category, synonyms, note, owner, source, "
            + "version, created_at, updated_at, updated_by";

    private final DataSource dataSource;

    public JdbcTermRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<Term> list(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select " + COLUMNS
                        + " from officium_term where project_id = ? order by canonical_key")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                List<Term> terms = new ArrayList<>();
                while (rs.next()) {
                    terms.add(read(rs));
                }
                return terms;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the terms of " + projectId, ex);
        }
    }

    @Override
    public Optional<Term> find(UUID projectId, String canonicalKey) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select " + COLUMNS
                        + " from officium_term where project_id = ? and canonical_key = ?")) {
            statement.setObject(1, projectId);
            statement.setString(2, canonicalKey);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(read(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read a term of " + projectId, ex);
        }
    }

    @Override
    public boolean insert(Term term) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("insert into officium_term (" + COLUMNS
                        + ", canonical_key) values (?, ?, ?, ?, ?, cast(? as jsonb), ?, ?, ?, ?, ?, ?, "
                        + "cast(? as jsonb), ?) on conflict (project_id, canonical_key) do nothing")) {
            statement.setObject(1, term.id());
            statement.setObject(2, term.projectId());
            statement.setString(3, term.canonical());
            statement.setString(4, term.kind());
            statement.setString(5, term.category());
            statement.setString(6, synonyms(term.synonyms()));
            statement.setString(7, term.note());
            statement.setString(8, term.owner());
            statement.setString(9, term.source());
            statement.setInt(10, term.version());
            statement.setTimestamp(11, Timestamp.from(term.createdAt()));
            statement.setTimestamp(12, Timestamp.from(term.updatedAt()));
            statement.setString(13, PrecedenceWire.actor(term.updatedBy()));
            statement.setString(14, Term.keyOf(term.canonical()));
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to insert a term of " + term.projectId(), ex);
        }
    }

    @Override
    public boolean updateIfVersion(Term term, int expectedVersion) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("update officium_term set canonical = ?, "
                        + "kind = ?, category = ?, synonyms = cast(? as jsonb), note = ?, owner = ?, source = ?, "
                        + "version = ?, updated_at = ?, updated_by = cast(? as jsonb) "
                        + "where project_id = ? and canonical_key = ? and version = ?")) {
            statement.setString(1, term.canonical());
            statement.setString(2, term.kind());
            statement.setString(3, term.category());
            statement.setString(4, synonyms(term.synonyms()));
            statement.setString(5, term.note());
            statement.setString(6, term.owner());
            statement.setString(7, term.source());
            statement.setInt(8, term.version());
            statement.setTimestamp(9, Timestamp.from(term.updatedAt()));
            statement.setString(10, PrecedenceWire.actor(term.updatedBy()));
            statement.setObject(11, term.projectId());
            statement.setString(12, Term.keyOf(term.canonical()));
            statement.setInt(13, expectedVersion);
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to update a term of " + term.projectId(), ex);
        }
    }

    @Override
    public boolean delete(UUID projectId, String canonicalKey) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "delete from officium_term where project_id = ? and canonical_key = ?")) {
            statement.setObject(1, projectId);
            statement.setString(2, canonicalKey);
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to delete a term of " + projectId, ex);
        }
    }

    private static Term read(ResultSet rs) throws SQLException {
        String by = rs.getString("updated_by");
        return new Term(rs.getObject("id", UUID.class), rs.getObject("project_id", UUID.class),
                rs.getString("canonical"), rs.getString("kind"), rs.getString("category"),
                readSynonyms(rs.getString("synonyms")), rs.getString("note"), rs.getString("owner"),
                rs.getString("source"), rs.getInt("version"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), by == null ? null : PrecedenceWire.readActor(by));
    }

    static String synonyms(List<String> synonyms) {
        ArrayNode array = MAPPER.createArrayNode();
        synonyms.forEach(array::add);
        try {
            return MAPPER.writeValueAsString(array);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to write the synonyms", ex);
        }
    }

    static List<String> readSynonyms(String json) {
        try {
            List<String> synonyms = new ArrayList<>();
            for (JsonNode node : MAPPER.readTree(json)) {
                synonyms.add(node.asText());
            }
            return List.copyOf(synonyms);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unreadable synonyms", ex);
        }
    }
}
