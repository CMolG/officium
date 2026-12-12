package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocDecision;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.ports.DocHistoryRepository.SaveResult;
import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/** Both directions and their histories commit together (card://JAVA-2889). */
final class JdbcDocDecisionWrites {
    private final DataSource source;
    private final JdbcDocHistoryRepository history;

    JdbcDocDecisionWrites(DataSource source, JdbcDocHistoryRepository history) {
        this.source = source;
        this.history = history;
    }

    SaveResult save(DocPage successor, int expectedVersion, DocPage predecessor, long room, int days, Instant now) {
        try (Connection connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Map<UUID, DocPage> locked = new HashMap<>();
                for (UUID id : java.util.stream.Stream.of(successor.id(), predecessor.id()).sorted().toList()) {
                    locked.put(id, DocPageLock.of(connection, id));
                }
                DocPage old = locked.get(predecessor.id());
                DocPage current = locked.get(successor.id());
                if (!matches(old, predecessor, predecessor.version() - 1)
                        || (expectedVersion == 0 ? current != null : !matches(current, successor, expectedVersion))) {
                    connection.rollback();
                    return new SaveResult(false, false, null);
                }
                if (!Objects.equals(DocDecision.predecessor(successor), old.path())
                        || !DocDecision.accepting(current, successor)) {
                    connection.rollback();
                    return new SaveResult(false, false, null);
                }
                DocDecision.requireEdit(current, successor);
                DocDecision.requirePredecessor(old, successor);
                if (!predecessor.body().equals(DocDecision.superseded(old, successor.path()))) {
                    connection.rollback();
                    return new SaveResult(false, false, null);
                }
                SaveResult saved;
                if (expectedVersion == 0) {
                    DocPageInsert.insert(connection, successor);
                    saved = new SaveResult(true, true, null);
                } else {
                    saved = history.save(connection, successor, expectedVersion, room / 2, days, now);
                }
                SaveResult retired = history.save(connection, predecessor, old.version(), room / 2, days, now);
                if (!saved.updated() || !retired.updated()) {
                    connection.rollback();
                    return new SaveResult(false, false, null);
                }
                connection.commit();
                return new SaveResult(true, saved.historyKept() && retired.historyKept(), saved.revisionId());
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            if ("23505".equals(ex.getSQLState())) {
                return new SaveResult(false, false, null);
            }
            throw new IllegalStateException("Unable to save decision succession", ex);
        }
    }

    private static boolean matches(DocPage current, DocPage edited, int version) {
        return current != null && !current.lifecycle().trashed() && !current.lifecycle().archived()
                && current.version() == version && current.path().equals(edited.path())
                && current.projectId().equals(edited.projectId()) && current.lifecycle().equals(edited.lifecycle())
                && current.template() == edited.template();
    }
}
