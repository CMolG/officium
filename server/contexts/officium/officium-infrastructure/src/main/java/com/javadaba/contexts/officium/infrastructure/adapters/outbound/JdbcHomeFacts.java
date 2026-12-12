package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ActivityEntry;
import com.javadaba.contexts.officium.domain.DeliveryFlow;
import com.javadaba.contexts.officium.domain.ports.HomeFacts;
import jakarta.enterprise.context.ApplicationScoped;
import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@ApplicationScoped
public class JdbcHomeFacts implements HomeFacts {
    private final DataSource dataSource;

    public JdbcHomeFacts(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<DeliveryFlow.Move> movesOfCardsMovedSince(Collection<UUID> ids, Instant cutoff) {
        List<DeliveryFlow.Move> result = new ArrayList<>();
        if (ids.isEmpty())
            return result;
        String sql = """
                with candidates as (
                    select distinct a.card_id from officium_activity a
                    join officium_card c on c.id = a.card_id and c.project_id = a.project_id
                    where a.project_id = any(?) and a.operation = 'card.moved' and a.at >= ?
                    and c.deleted_at is null
                )
                select a.* from candidates c join officium_activity a on a.card_id = c.card_id
                where a.operation = 'card.moved' order by a.at, a.id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setArray(1, connection.createArrayOf("uuid", ids.toArray()));
            statement.setTimestamp(2, Timestamp.from(cutoff));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    DeliveryFlow.moveOf(new ActivityEntry(rs.getObject("id", UUID.class),
                            rs.getObject("project_id", UUID.class), rs.getObject("card_id", UUID.class),
                            rs.getString("card_key"), OfficiumJson.readActor(rs.getString("actor")),
                            rs.getString("operation"), rs.getString("summary"), rs.getTimestamp("at").toInstant()))
                            .ifPresent(result::add);
                }
            }
            return result;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read home move histories", ex);
        }
    }

    @Override
    public AwayFacts awayFacts(Collection<UUID> ids, UUID account, Instant since, Instant until) {
        if (ids.isEmpty())
            return new AwayFacts(List.of(), List.of(), Set.of());
        Map<UUID, AwayCard> cards = new LinkedHashMap<>();
        List<ActivityEntry> history = new ArrayList<>();
        String sql = """
                select c.id as live_id, c.status as live_status, c.created_at as live_created_at,
                    c.created_by as live_created_by, a.*
                from officium_card c left join officium_activity a on a.card_id = c.id and a.project_id = c.project_id
                    and a.operation in ('card.created', 'card.moved')
                where c.project_id = any(?) and c.deleted_at is null and (
                    (c.created_at >= ? and c.created_at < ?) or exists (
                        select 1 from officium_activity recent where recent.card_id = c.id
                        and recent.project_id = c.project_id and recent.operation = 'card.moved'
                        and recent.at >= ? and recent.at < ?))
                order by a.at, a.id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setArray(1, connection.createArrayOf("uuid", ids.toArray()));
            statement.setTimestamp(2, Timestamp.from(since));
            statement.setTimestamp(3, Timestamp.from(until));
            statement.setTimestamp(4, Timestamp.from(since));
            statement.setTimestamp(5, Timestamp.from(until));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    UUID id = rs.getObject("live_id", UUID.class);
                    cards.putIfAbsent(id,
                            new AwayCard(id,
                                    com.javadaba.contexts.officium.domain.Status.fromWire(rs.getString("live_status")),
                                    rs.getTimestamp("live_created_at").toInstant(),
                                    OfficiumJson.readActor(rs.getString("live_created_by"))));
                    if (rs.getObject("id") != null)
                        history.add(new ActivityEntry(rs.getObject("id", UUID.class),
                                rs.getObject("project_id", UUID.class), id, rs.getString("card_key"),
                                OfficiumJson.readActor(rs.getString("actor")),
                                rs.getString("operation"), rs.getString("summary"), rs.getTimestamp("at").toInstant()));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read home away histories", ex);
        }
        return new AwayFacts(List.copyOf(cards.values()), history, waitingCardIds(ids, account, since, until));
    }

    @Override
    public Map<UUID, Double> activeSprintHours(Collection<UUID> ids, LocalDate today) {
        Map<UUID, Double> result = new LinkedHashMap<>();
        if (ids.isEmpty())
            return result;
        String sql = """
                select s.project_id, coalesce(sum(e.hours), 0) as hours
                from officium_sprint s
                left join officium_card c on c.project_id = s.project_id
                left join officium_card_time_entry e on e.card_id = c.id
                    and e.entry_date >= (s.started_at at time zone 'UTC')::date and e.entry_date <= ?
                where s.project_id = any(?) and s.state = 'active' and s.started_at is not null
                group by s.project_id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, today);
            statement.setArray(2, connection.createArrayOf("uuid", ids.toArray()));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next())
                    result.put(rs.getObject("project_id", UUID.class), rs.getDouble("hours"));
            }
            return result;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read home sprint hours", ex);
        }
    }

    @Override
    public Set<UUID> waitingCardIds(Collection<UUID> ids, UUID account) {
        return waitingCardIds(ids, account, null, null);
    }

    private Set<UUID> waitingCardIds(Collection<UUID> ids, UUID account, Instant since, Instant until) {
        Set<UUID> result = new HashSet<>();
        if (ids.isEmpty())
            return result;
        // Request visibility is CardVisibility + ProjectAccessGuard's best effective role.
        String sql = """
                with caller as (select ?::uuid as id)
                select c.id from officium_card c join officium_project p on p.id = c.project_id
                cross join caller u
                where c.project_id = any(?) and c.deleted_at is null and (
                    (c.executor = 'human' and c.status in ('refine', 'todo', 'doing') %s)
                    or (exists (select 1 from officium_card_request r where r.card_id = c.id
                        and r.project_id = c.project_id and r.status = 'open' %s)
                        and (c.category is distinct from 'security' or c.status = 'done'
                            or exists (select 1 from officium_card_restriction_lift l where l.card_id = c.id)
                            or p.owner_account_id = u.id
                            or exists (select 1 from officium_organization_admin a
                                where a.organization_id = p.owner_account_id and a.account_id = u.id)
                            or exists (select 1 from officium_project_member m where m.project_id = p.id
                                and m.account_id = u.id and m.role in ('owner', 'editor'))
                            or exists (select 1 from officium_team_project tp join officium_team_member tm
                                on tm.team_id = tp.team_id where tp.project_id = p.id and tm.account_id = u.id
                                and tp.role in ('owner', 'editor')))))
                """;
        sql = sql.formatted(since == null ? "" : "and c.created_at >= ? and c.created_at < ?",
                since == null ? "" : "and r.created_at >= ? and r.created_at < ?");
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, account);
            statement.setArray(2, connection.createArrayOf("uuid", ids.toArray()));
            if (since != null) {
                statement.setTimestamp(3, Timestamp.from(since));
                statement.setTimestamp(4, Timestamp.from(until));
                statement.setTimestamp(5, Timestamp.from(since));
                statement.setTimestamp(6, Timestamp.from(until));
            }
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next())
                    result.add(rs.getObject(1, UUID.class));
            }
            return result;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read home waiting cards", ex);
        }
    }

    @Override
    public Map<UUID, GlanceCounts> glanceCounts(Collection<UUID> ids) {
        Map<UUID, GlanceCounts> result = new LinkedHashMap<>();
        if (ids.isEmpty())
            return result;
        String sql = """
                select p.id,
                    count(c.id) filter (where c.status = 'doing') as doing,
                    count(c.id) filter (where c.status = 'review') as review,
                    count(c.id) filter (where c.sprint_id = s.id) as sprint_cards,
                    count(c.id) filter (where c.sprint_id = s.id and c.status in ('deploy', 'done')) as finished
                from officium_project p left join officium_sprint s on s.project_id = p.id and s.state = 'active'
                left join officium_card c on c.project_id = p.id and c.deleted_at is null
                where p.id = any(?) group by p.id
                """;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setArray(1, connection.createArrayOf("uuid", ids.toArray()));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next())
                    result.put(rs.getObject("id", UUID.class), new GlanceCounts(rs.getInt("doing"),
                            rs.getInt("review"), rs.getInt("sprint_cards"), rs.getInt("finished")));
            }
            return result;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read home project glances", ex);
        }
    }
}
