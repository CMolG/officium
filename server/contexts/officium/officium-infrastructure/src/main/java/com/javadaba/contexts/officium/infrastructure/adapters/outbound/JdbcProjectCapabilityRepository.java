package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.ProjectCapability;
import com.javadaba.contexts.officium.domain.ports.ProjectCapabilityRepository;
import jakarta.enterprise.context.ApplicationScoped;
import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class JdbcProjectCapabilityRepository implements ProjectCapabilityRepository {
    // Temporary ceiling until production db.client.operation.duration measures the capability query tail. No retry.
    private static final int QUERY_TIMEOUT_SECONDS = 10;
    private final DataSource dataSource;
    private final ObjectMapper json = new ObjectMapper();

    public JdbcProjectCapabilityRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public ProjectCapability upsert(UUID projectId, String id, Map<String, Object> manifest) {
        String sql = "insert into officium_project_capability (project_id, id, manifest, revision) "
                + "values (?, ?, cast(? as jsonb), 1) on conflict (project_id, id) do update set "
                + "revision = officium_project_capability.revision + case when officium_project_capability.manifest "
                + "= excluded.manifest then 0 else 1 end, manifest = excluded.manifest returning id, revision, manifest";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.setObject(1, projectId);
            statement.setString(2, id);
            statement.setString(3, json.writeValueAsString(manifest));
            try (var rows = statement.executeQuery()) {
                rows.next();
                return read(rows);
            }
        } catch (SQLException | JsonProcessingException failure) {
            throw new IllegalStateException("Could not save project capability", failure);
        }
    }

    @Override
    public List<ProjectCapability> list(UUID projectId) {
        String sql = "select id, revision, manifest from officium_project_capability where project_id = ? order by id";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.setObject(1, projectId);
            try (var rows = statement.executeQuery()) {
                List<ProjectCapability> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(read(rows));
                }
                return result;
            }
        } catch (SQLException | JsonProcessingException failure) {
            throw new IllegalStateException("Could not read project capabilities", failure);
        }
    }

    private ProjectCapability read(ResultSet row) throws SQLException, JsonProcessingException {
        Map<String, Object> manifest = json.readValue(row.getString("manifest"),
                new TypeReference<Map<String, Object>>() {
                });
        return new ProjectCapability(row.getString("id"), row.getInt("revision"), manifest);
    }
}
