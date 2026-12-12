package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DevicePresence;
import com.javadaba.contexts.officium.domain.ports.PresenceRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class JdbcPresenceRepository implements PresenceRepository {

    private static final String BEAT = """
            insert into officium_presence (account_id, device_id, tab_id, label, visible, focused, first_seen_at,
                                           last_seen_at)
            values (?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (account_id, device_id, tab_id) do update
              set label = excluded.label, visible = excluded.visible, focused = excluded.focused,
                  last_seen_at = excluded.last_seen_at
              where officium_presence.closed_at is null""";

    /**
     * A tab's close is final: the first one wins and a later beat cannot reopen it. It inserts when the tab
     * has no row yet, because a close beacon can overtake the beat that was in flight when the page went away.
     */
    private static final String CLOSE = """
            insert into officium_presence (account_id, device_id, tab_id, visible, focused, first_seen_at,
                                           last_seen_at, closed_at)
            values (?, ?, ?, false, false, ?, ?, ?)
            on conflict (account_id, device_id, tab_id) do update
              set closed_at = excluded.closed_at
              where officium_presence.closed_at is null""";

    private static final String PRUNE = """
            delete from officium_presence p
             where p.account_id = ?
               and (p.last_seen_at < ?
                    or (p.closed_at < ? and exists (select 1 from officium_presence o
                                                     where o.account_id = p.account_id
                                                       and o.device_id = p.device_id
                                                       and o.last_seen_at > p.last_seen_at))
                    or (p.device_id, p.tab_id) in (select r.device_id, r.tab_id from officium_presence r
                                                    where r.account_id = ?
                                                    order by r.last_seen_at desc, r.device_id, r.tab_id offset ?))""";

    private final DataSource dataSource;

    public JdbcPresenceRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void beat(UUID accountId, UUID deviceId, UUID tabId, String label, boolean visible, boolean focused,
            Instant at) {
        run(BEAT, accountId, deviceId, tabId, label, visible, focused, Timestamp.from(at), Timestamp.from(at));
    }

    @Override
    public void close(UUID accountId, UUID deviceId, UUID tabId, Instant at) {
        Timestamp when = Timestamp.from(at);
        run(CLOSE, accountId, deviceId, tabId, when, when, when);
    }

    @Override
    public List<DevicePresence> list(UUID accountId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select device_id, tab_id, label, visible, focused, first_seen_at, last_seen_at, closed_at "
                                + "from officium_presence where account_id = ?")) {
            statement.setObject(1, accountId);
            try (ResultSet rs = statement.executeQuery()) {
                List<DevicePresence> devices = new ArrayList<>();
                while (rs.next()) {
                    Timestamp closed = rs.getTimestamp("closed_at");
                    devices.add(new DevicePresence(accountId, rs.getObject("device_id", UUID.class),
                            rs.getObject("tab_id", UUID.class), rs.getString("label"), rs.getBoolean("visible"),
                            rs.getBoolean("focused"),
                            rs.getTimestamp("first_seen_at").toInstant(), rs.getTimestamp("last_seen_at").toInstant(),
                            closed == null ? null : closed.toInstant()));
                }
                return devices;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the presence of " + accountId, ex);
        }
    }

    @Override
    public void prune(UUID accountId, Instant unseenBefore, Instant closedBefore, int keep) {
        run(PRUNE, accountId, Timestamp.from(unseenBefore), Timestamp.from(closedBefore), accountId, keep);
    }

    private void run(String sql, Object... params) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to update the presence rows", ex);
        }
    }
}
