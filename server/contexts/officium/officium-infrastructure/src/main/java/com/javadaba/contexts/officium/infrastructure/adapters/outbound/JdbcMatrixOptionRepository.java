package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.MatrixOption;
import com.javadaba.contexts.officium.domain.MatrixOptionKind;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.ports.MatrixOptionRepository;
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

@ApplicationScoped
public class JdbcMatrixOptionRepository implements MatrixOptionRepository {

    private static final String COLUMNS = "kind, item_key, version, phase, imported_by, imported_at";

    private final DataSource dataSource;

    public JdbcMatrixOptionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<MatrixOption> list(UUID projectId) {
        String sql = "select " + COLUMNS + " from officium_project_matrix_option where project_id = ? "
                + "order by imported_at, kind, item_key, phase";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                List<MatrixOption> options = new ArrayList<>();
                while (rs.next()) {
                    options.add(map(rs));
                }
                return options;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the matrix options of " + projectId, ex);
        }
    }

    @Override
    public Optional<MatrixOption> find(UUID projectId, MatrixOptionKind kind, String key, Phase phase) {
        String sql = "select " + COLUMNS + " from officium_project_matrix_option "
                + "where project_id = ? and kind = ? and item_key = ? and phase = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setString(2, kind.wire());
            statement.setString(3, key);
            statement.setString(4, phase.wire());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read a matrix option of " + projectId, ex);
        }
    }

    @Override
    public void save(UUID projectId, MatrixOption option) {
        String sql = "insert into officium_project_matrix_option "
                + "(project_id, kind, item_key, phase, version, imported_by, imported_at) values (?, ?, ?, ?, ?, ?, ?) "
                + "on conflict (project_id, kind, item_key, phase) do update set version = excluded.version, "
                + "imported_by = excluded.imported_by, imported_at = excluded.imported_at";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setString(2, option.kind().wire());
            statement.setString(3, option.key());
            statement.setString(4, option.phase().wire());
            statement.setInt(5, option.version());
            statement.setObject(6, option.importedBy());
            statement.setTimestamp(7, Timestamp.from(option.importedAt()));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save a matrix option of " + projectId, ex);
        }
    }

    private static MatrixOption map(ResultSet rs) throws SQLException {
        return new MatrixOption(MatrixOptionKind.fromWire(rs.getString(1)), rs.getString(2), rs.getInt(3),
                Phase.fromWire(rs.getString(4)), rs.getObject(5, UUID.class), rs.getTimestamp(6).toInstant());
    }
}
