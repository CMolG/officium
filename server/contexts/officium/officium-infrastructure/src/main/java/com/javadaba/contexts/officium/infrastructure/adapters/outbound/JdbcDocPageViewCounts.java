package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.DocPageViewCounts;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** JAVA-810: a page's anonymous daily open counts, in {@code officium_doc_page_view_count}. */
@ApplicationScoped
public class JdbcDocPageViewCounts implements DocPageViewCounts {

    private final DataSource dataSource;

    public JdbcDocPageViewCounts(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void count(UUID projectId, UUID pageId, LocalDate day, boolean newReader) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement upsert = connection.prepareStatement("insert into officium_doc_page_view_count "
                        + "(page_id, project_id, day, views, readers) values (?, ?, ?, 1, ?) "
                        + "on conflict (page_id, day) do update set views = officium_doc_page_view_count.views + 1, "
                        + "readers = officium_doc_page_view_count.readers + excluded.readers")) {
            upsert.setObject(1, pageId);
            upsert.setObject(2, projectId);
            upsert.setDate(3, Date.valueOf(day));
            upsert.setInt(4, newReader ? 1 : 0);
            upsert.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to count a view of " + pageId, ex);
        }
    }

    @Override
    public List<Day> days(UUID pageId, LocalDate from) {
        List<Day> days = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select day, views, readers from "
                        + "officium_doc_page_view_count where page_id = ? and day >= ? order by day")) {
            statement.setObject(1, pageId);
            statement.setDate(2, Date.valueOf(from));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    days.add(new Day(rs.getDate("day").toLocalDate(), rs.getInt("views"), rs.getInt("readers")));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the views of " + pageId, ex);
        }
        return days;
    }

    @Override
    public LocalDate firstCountedDay(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select min(day) from officium_doc_page_view_count where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() && rs.getDate(1) != null ? rs.getDate(1).toLocalDate() : null;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the first counted day", ex);
        }
    }

    @Override
    public void deleteBefore(LocalDate cutoff) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement delete = connection.prepareStatement(
                        "delete from officium_doc_page_view_count where day < ?")) {
            delete.setDate(1, Date.valueOf(cutoff));
            delete.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to trim the view counts", ex);
        }
    }
}
