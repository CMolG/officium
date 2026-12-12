package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocGraph;
import com.javadaba.contexts.officium.domain.ports.DocGraphPort;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The link neighbourhood of a page over {@code officium_doc_link} (JAVA-2245), one breadth-first level per round:
 * at most two levels, so a handful of statements. A page the caller cannot read is never named by an in-edge, and
 * an out-edge to one is a {@code missing} node that carries only the path the linking page wrote.
 */
@ApplicationScoped
public class JdbcDocGraph implements DocGraphPort {

    private static final String PAGE_COLUMNS = "p.id, p.path, p.title, p.published_at, p.archived_at";
    private static final String VISIBLE = " and " + DocVisibility.LISTED + " and " + DocVisibility.READABLE;

    private final DataSource dataSource;

    public JdbcDocGraph(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** A readable page as the graph names it. */
    private record Page(UUID id, String path, String title, String state) {
    }

    /** One walk: the nodes and edges so far, and the pages of the level being expanded. */
    private static final class Walk {
        final Map<String, DocGraph.Node> nodes = new LinkedHashMap<>();
        final Set<DocGraph.Edge> edges = new LinkedHashSet<>();
        Map<UUID, String> frontier = new LinkedHashMap<>();
        Map<UUID, String> next = new LinkedHashMap<>();
        boolean truncated;

        /** Adds the edge and its far node, unless the node cap is full; true when the node is new. */
        boolean add(DocGraph.Node node, DocGraph.Edge edge) {
            boolean known = nodes.containsKey(node.path());
            if (!known && nodes.size() >= DocGraph.MAX_NODES) {
                truncated = true;
                return false;
            }
            edges.add(edge);
            nodes.putIfAbsent(node.path(), node);
            return !known;
        }
    }

    @Override
    public DocGraph graph(UUID projectId, UUID accountId, UUID pageId, String path, int depth,
            DocGraph.Direction direction) {
        Walk walk = new Walk();
        walk.nodes.put(path, new DocGraph.Node(path, null, null, false));
        walk.frontier.put(pageId, path);
        try (Connection connection = dataSource.getConnection()) {
            Page root = pages(connection, projectId, accountId, "p.id = any(?)", "uuid", List.of(pageId)).stream()
                    .findFirst().orElse(null);
            if (root != null) {
                walk.nodes.put(path, new DocGraph.Node(path, root.title(), root.state(), false));
            }
            for (int level = 0; level < depth && !walk.frontier.isEmpty(); level++) {
                walk.next = new LinkedHashMap<>();
                if (direction.out()) {
                    follow(connection, projectId, accountId, walk);
                }
                if (direction.in()) {
                    followBack(connection, projectId, accountId, walk);
                }
                walk.frontier = walk.next;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the links around " + path, ex);
        }
        return new DocGraph(path, List.copyOf(walk.nodes.values()), List.copyOf(walk.edges), walk.truncated);
    }

    private record Link(UUID from, String to, int line) {
    }

    private static void follow(Connection connection, UUID projectId, UUID accountId, Walk walk)
            throws SQLException {
        List<Link> links = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "select from_page_id, to_path, line from officium_doc_link where from_page_id = any(?) "
                        + "order by to_path")) {
            statement.setArray(1, connection.createArrayOf("uuid", walk.frontier.keySet().toArray()));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    links.add(new Link(rs.getObject(1, UUID.class), rs.getString(2), rs.getInt(3)));
                }
            }
        }
        Map<String, Page> targets = targets(connection, projectId, accountId,
                links.stream().map(Link::to).distinct().toList());
        for (Link link : links) {
            Page target = targets.get(link.to());
            String from = walk.frontier.get(link.from());
            if (target == null) {
                walk.add(new DocGraph.Node(link.to(), null, null, true),
                        new DocGraph.Edge(from, link.to(), link.line()));
            } else if (!target.path().equals(from)
                    && walk.add(new DocGraph.Node(target.path(), target.title(), target.state(), false),
                            new DocGraph.Edge(from, target.path(), link.line()))) {
                walk.next.put(target.id(), target.path());
            }
        }
    }

    private static void followBack(Connection connection, UUID projectId, UUID accountId, Walk walk)
            throws SQLException {
        Map<String, UUID> byPath = new HashMap<>();
        walk.frontier.forEach((id, path) -> byPath.put(path, id));
        try (PreparedStatement statement = connection.prepareStatement(
                "select from_path, page_id from officium_doc_redirect where project_id = ? and page_id = any(?)")) {
            statement.setObject(1, projectId);
            statement.setArray(2, connection.createArrayOf("uuid", walk.frontier.keySet().toArray()));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    byPath.putIfAbsent(rs.getString(1), rs.getObject(2, UUID.class));
                }
            }
        }
        String sql = "select " + PAGE_COLUMNS + ", l.to_path, l.line from officium_doc_link l "
                + "join officium_doc_page p on p.id = l.from_page_id where p.project_id = ? and l.to_path = any(?)"
                + VISIBLE + " order by p.path";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setArray(2, connection.createArrayOf("text", byPath.keySet().toArray()));
            statement.setString(3, accountId.toString());
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    Page source = page(rs);
                    String to = walk.frontier.get(byPath.get(rs.getString("to_path")));
                    if (!source.path().equals(to)
                            && walk.add(new DocGraph.Node(source.path(), source.title(), source.state(), false),
                                    new DocGraph.Edge(source.path(), to, rs.getInt("line")))) {
                        walk.next.put(source.id(), source.path());
                    }
                }
            }
        }
    }

    /** The readable page behind each written path: the page holding it, else the one it was moved to. */
    private static Map<String, Page> targets(Connection connection, UUID projectId, UUID accountId,
            List<String> paths) throws SQLException {
        Map<String, Page> found = new HashMap<>();
        if (paths.isEmpty()) {
            return found;
        }
        for (Page page : pages(connection, projectId, accountId, "p.path = any(?)", "text", paths)) {
            found.put(page.path(), page);
        }
        String sql = "select " + PAGE_COLUMNS + ", r.from_path from officium_doc_redirect r "
                + "join officium_doc_page p on p.id = r.page_id where r.project_id = ? and r.from_path = any(?)"
                + VISIBLE;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setArray(2, connection.createArrayOf("text", paths.toArray()));
            statement.setString(3, accountId.toString());
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    found.putIfAbsent(rs.getString("from_path"), page(rs));
                }
            }
        }
        return found;
    }

    private static List<Page> pages(Connection connection, UUID projectId, UUID accountId, String where,
            String type, List<?> values) throws SQLException {
        String sql = "select " + PAGE_COLUMNS + " from officium_doc_page p where p.project_id = ? and " + where
                + VISIBLE;
        List<Page> pages = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setArray(2, connection.createArrayOf(type, values.toArray()));
            statement.setString(3, accountId.toString());
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    pages.add(page(rs));
                }
            }
        }
        return pages;
    }

    private static Page page(ResultSet rs) throws SQLException {
        String state = rs.getTimestamp("archived_at") != null
                ? "archived"
                : rs.getTimestamp("published_at") == null ? "draft" : "published";
        return new Page(rs.getObject("id", UUID.class), rs.getString("path"), rs.getString("title"), state);
    }
}
