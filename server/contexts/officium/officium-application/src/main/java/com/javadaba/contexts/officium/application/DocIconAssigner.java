package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocIconRules;
import com.javadaba.contexts.officium.domain.DocFrontmatter;
import com.javadaba.contexts.officium.domain.DocNode;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.DocPageSummary;
import com.javadaba.contexts.officium.domain.DocSortMode;
import com.javadaba.contexts.officium.domain.IconSource;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.DocHistoryRepository;
import com.javadaba.contexts.officium.domain.ports.DocNodeRepository;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Gives documentation nodes the icon and colour the rules choose from their subject (JAVA-1767,
 * {@code doc://contracts/doc-iconography}). It only ever writes a node that is automatic (no icon, the seed default,
 * or one the rules wrote), so a person's choice survives every pass, a backfill and a change of culture.
 */
@ApplicationScoped
public class DocIconAssigner {

    private final DocIconRules rules;
    private final DocNodeRepository nodes;
    private final DocPageRepository pages;
    private final DocHistoryRepository history;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public DocIconAssigner(DocIconRulesLoader loader, DocNodeRepository nodes, DocPageRepository pages,
            DocHistoryRepository history, ProjectAccessGuard guard) {
        this(loader.rules(), nodes, pages, history, guard, Clock.systemUTC());
    }

    DocIconAssigner(DocIconRules rules, DocNodeRepository nodes, DocPageRepository pages, DocHistoryRepository history,
            ProjectAccessGuard guard, Clock clock) {
        this.rules = rules;
        this.nodes = nodes;
        this.pages = pages;
        this.history = history;
        this.guard = guard;
        this.clock = clock;
    }

    /** What an owner's backfill did (or, in a dry run, would do). */
    public record Backfill(int changed, int skippedPerson, int uncovered, Map<String, Integer> byIconColor) {
    }

    /** Called when a page is created or its type, status or tags may have changed. */
    public void assign(DocPage page) {
        assign(page.projectId(), page.path(), DocFrontmatter.of(page.body()));
    }

    /** Re-reads the path's own page, if any, and runs the rules again: a new collection, or a node given back to them. */
    public void reassign(UUID projectId, String path) {
        assign(projectId, path, pages.find(projectId, path).map(p -> DocFrontmatter.of(p.body())).orElse(Map.of()));
    }

    private boolean assign(UUID projectId, String path, Map<String, Object> frontmatter) {
        Optional<DocIconRules.Resolved> resolved = rules.resolve(path, frontmatter);
        return resolved.isPresent() && write(projectId, path, resolved.get(), culture(projectId), false);
    }

    /** Re-colours every rules-chosen node of the project from its role; a person's nodes stay as they are. */
    public int recolor(UUID projectId, String culture) {
        Instant now = Instant.now(clock);
        List<DocNode> changed = new ArrayList<>();
        for (DocNode node : nodes.list(projectId)) {
            if (node.iconSource() == IconSource.RULES && node.iconRole() != null) {
                String color = rules.color(node.iconRole(), culture);
                if (!color.equals(node.iconColor())) {
                    changed.add(node.resolved(node.icon(), color, node.iconRole(), now));
                }
            }
        }
        nodes.upsertAll(changed);
        return changed.size();
    }

    /** {@code docs.icons.backfill}: runs the rules over every page and collection; idempotent. Owner only. */
    public Backfill backfill(UUID accountId, UUID projectId, boolean dryRun) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        String culture = culture(projectId);
        TreeSet<String> paths = new TreeSet<>();
        pages.list(projectId, accountId).stream().map(DocPageSummary::path).forEach(paths::add);
        nodes.list(projectId).forEach(node -> paths.add(node.path()));
        int changed = 0;
        int skippedPerson = 0;
        int uncovered = 0;
        Map<String, Integer> byIconColor = new TreeMap<>();
        for (String path : paths) {
            Map<String, Object> frontmatter = pages.find(projectId, path).map(p -> DocFrontmatter.of(p.body()))
                    .orElse(Map.of());
            Optional<DocIconRules.Resolved> resolved = rules.resolve(path, frontmatter);
            if (resolved.isEmpty()) {
                uncovered++;
            } else if (nodes.find(projectId, path).filter(node -> !node.automatic()).isPresent()) {
                skippedPerson++;
            } else if (write(projectId, path, resolved.get(), culture, dryRun)) {
                changed++;
                String color = resolved.get().role() == null ? "default" : rules.color(resolved.get().role(), culture);
                byIconColor.merge(resolved.get().icon() + "/" + color, 1, Integer::sum);
            }
        }
        return new Backfill(changed, skippedPerson, uncovered, byIconColor);
    }

    /** True when the node was (or, in a dry run, would be) written. */
    private boolean write(UUID projectId, String path, DocIconRules.Resolved resolved, String culture, boolean dryRun) {
        DocNode row = nodes.find(projectId, path).orElse(null);
        Instant now = Instant.now(clock);
        DocNode base = row != null
                ? row
                : new DocNode(projectId, path, null, null, DocSortMode.MANUAL, null, 0, now, false);
        if (!base.automatic()) {
            return false;
        }
        String color = resolved.role() == null ? null : rules.color(resolved.role(), culture);
        boolean same = base.iconSource() == IconSource.RULES && resolved.icon().equals(base.icon())
                && java.util.Objects.equals(color, base.iconColor())
                && java.util.Objects.equals(resolved.role(), base.iconRole());
        if (same) {
            return false;
        }
        if (!dryRun) {
            DocNode next = base.resolved(resolved.icon(), color, resolved.role(), now);
            // A lost race means somebody styled the node meanwhile: theirs wins, the next pass retries.
            if (row == null ? !nodes.insert(next) : !nodes.updateIfVersion(next, row.version())) {
                return false;
            }
        }
        return true;
    }

    public String normalizedCulture(String culture) {
        return rules.normalizedCulture(culture);
    }

    private String culture(UUID projectId) {
        return rules.normalizedCulture(history.settings(projectId).iconCulture());
    }
}
