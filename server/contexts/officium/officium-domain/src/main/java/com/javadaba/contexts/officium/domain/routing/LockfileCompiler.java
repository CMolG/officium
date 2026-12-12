package com.javadaba.contexts.officium.domain.routing;

import com.javadaba.contexts.officium.domain.routing.RoutingLockfile.Change;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile.SemVer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Compiles a routing profile into a lockfile (card://JAVA-2608). Each cell is routed with calibrated quality; a cell
 * whose parent had a primary keeps it until the hysteresis lets a challenger in. The version is derived, never chosen:
 * a changed policy (utility weights, quality floors, hard requirements) is MAJOR, a model promoted or demoted in a cell
 * MINOR, a changed fallback chain PATCH, nothing NONE (no new lockfile). The expected deltas are against the anchor's
 * primary in the same cell. A lockfile that routes to a provisional model is not promotable.
 */
public final class LockfileCompiler {

    private LockfileCompiler() {
    }

    /** The lockfile, the hysteresis state of every cell to keep for the next compile, and the change it is. */
    public record Compiled(RoutingLockfile lockfile, Map<String, Hysteresis.State> states, Change change) {
    }

    public static Compiled compile(RoutingProfile profile, Collection<CellDemand> cells,
            Collection<ModelProfile> models, Calibration calibration, RoutingLockfile parent, RoutingLockfile anchor,
            Map<String, Hysteresis.State> states, Hysteresis hysteresis) {
        Map<String, ModelProfile> byId = models.stream()
                .collect(Collectors.toMap(ModelProfile::id, m -> m, (a, b) -> a, TreeMap::new));
        Map<String, RoutingLockfile.Cell> routed = new TreeMap<>();
        Map<String, Hysteresis.State> next = new TreeMap<>(states);
        for (CellDemand cell : cells) {
            Router.Route route = Router.route(cell, profile, models, calibration);
            if (route.blocked()) {
                routed.put(cell.key(), new RoutingLockfile.Cell(null, List.of(), null, null, route.blockedBecause()));
                next.remove(cell.key());
                continue;
            }
            Candidate best = route.primary().orElseThrow();
            String primary = keep(cell, profile, route, best, parent, calibration, byId, next, hysteresis);
            List<String> fallbacks = (primary.equals(best.model().id())
                    ? route.fallbacks().stream().map(c -> c.model().id())
                    : java.util.stream.Stream.concat(java.util.stream.Stream.of(best.model().id()),
                            route.fallbacks().stream().map(c -> c.model().id()).filter(id -> !id.equals(primary))))
                    .limit(Router.FALLBACKS).toList();
            routed.put(cell.key(), new RoutingLockfile.Cell(primary, fallbacks,
                    delta(cell, byId.get(primary), anchor, byId, calibration, true),
                    delta(cell, byId.get(primary), anchor, byId, calibration, false), null));
        }
        String policyHash = sha256(policy(profile, cells));
        String matrixHash = sha256(matrix(cells, routed));
        Change change = parent == null ? Change.MAJOR : change(parent, policyHash, routed);
        SemVer version = parent == null ? SemVer.FIRST : parent.version().bump(change);
        boolean promotable = routed.values().stream()
                .flatMap(c -> c.blocked()
                        ? java.util.stream.Stream.<String>empty()
                        : java.util.stream.Stream.concat(java.util.stream.Stream.of(c.primary()),
                                c.fallbacks().stream()))
                .map(byId::get).noneMatch(m -> m == null || m.provisional());
        RoutingLockfile lockfile = new RoutingLockfile(profile, version, parent == null ? null : parent.version(),
                anchor == null ? null : anchor.ref(), "sha256:" + matrixHash, "sha256:" + policyHash,
                RoutingLockfile.Status.CANDIDATE, routed, promotable);
        return new Compiled(lockfile, next, parent == null ? Change.MAJOR : change);
    }

    /** The parent's primary while the hysteresis holds it, else the route's best. Updates the cell's state. */
    private static String keep(CellDemand cell, RoutingProfile profile, Router.Route route, Candidate best,
            RoutingLockfile parent, Calibration calibration, Map<String, ModelProfile> byId,
            Map<String, Hysteresis.State> states, Hysteresis hysteresis) {
        // A primary that left the registry has no incumbent to hold: the cell takes the route's best at once.
        String incumbent = Optional.ofNullable(parent).map(p -> p.cells().get(cell.key()))
                .filter(c -> !c.blocked()).map(RoutingLockfile.Cell::primary).filter(byId::containsKey).orElse(null);
        Optional<Candidate> held = Optional.ofNullable(incumbent).flatMap(id -> route.frontier().stream()
                .filter(c -> c.model().id().equals(id)).findFirst()
                .or(() -> Router.route(cell, profile, List.of(byId.get(id)), calibration).primary()));
        if (incumbent == null || held.isEmpty()) {
            states.put(cell.key(), Hysteresis.State.of(best.model().id()));
            return best.model().id();
        }
        double incumbentUtility = profile.utility(cell, held.get());
        double bestUtility = profile.utility(cell, best);
        Hysteresis.State state = hysteresis.step(states.getOrDefault(cell.key(), Hysteresis.State.of(incumbent)),
                best.model().id(), bestUtility, incumbentUtility);
        states.put(cell.key(), state);
        return state.incumbent();
    }

    private static Double delta(CellDemand cell, ModelProfile model, RoutingLockfile anchor,
            Map<String, ModelProfile> byId, Calibration calibration, boolean cost) {
        RoutingLockfile.Cell base = anchor == null ? null : anchor.cells().get(cell.key());
        ModelProfile against = base == null || base.blocked() ? null : byId.get(base.primary());
        if (model == null || against == null) {
            return null;
        }
        if (cost) {
            double was = cell.cost(against);
            return was == 0 ? 0 : round(1 - cell.cost(model) / was);
        }
        double was = calibration.quality(cell, against);
        return was == 0 ? null : round(calibration.quality(cell, model) / was);
    }

    static Change change(RoutingLockfile parent, String policyHash, Map<String, RoutingLockfile.Cell> routed) {
        if (!("sha256:" + policyHash).equals(parent.policyHash())) {
            return Change.MAJOR;
        }
        if (!parent.cells().keySet().equals(routed.keySet())) {
            return Change.MINOR;
        }
        boolean primaries = routed.entrySet().stream().anyMatch(e -> !java.util.Objects.equals(e.getValue().primary(),
                parent.cells().get(e.getKey()).primary()));
        if (primaries) {
            return Change.MINOR;
        }
        boolean fallbacks = routed.entrySet().stream()
                .anyMatch(e -> !e.getValue().fallbacks().equals(parent.cells().get(e.getKey()).fallbacks()));
        return fallbacks ? Change.PATCH : Change.NONE;
    }

    /** What a MAJOR change is made of, in canonical text: the profile's rule, each cell's floor and requirements. */
    static String policy(RoutingProfile profile, Collection<CellDemand> cells) {
        Map<String, String> byCell = new TreeMap<>();
        for (CellDemand c : cells) {
            byCell.put(c.key(), c.qMin() + "|" + c.requires() + "|" + c.weights() + "|" + c.complexity() + "|"
                    + c.latency());
        }
        return profile.wire() + "|" + RoutingProfile.ALPHA + "|" + RoutingProfile.BETA + "|"
                + RoutingProfile.THINK_PENALTY + "|" + RoutingProfile.QUALITY_TIE + "|" + byCell;
    }

    /** The cells and their routing in canonical text: the order of the input never changes the hash. */
    static String matrix(Collection<CellDemand> cells, Map<String, RoutingLockfile.Cell> routed) {
        Map<String, String> canonical = new LinkedHashMap<>();
        new TreeMap<>(routed).forEach((key, cell) -> canonical.put(key, cell.primary() + "<" + cell.fallbacks()));
        Map<String, String> demand = new TreeMap<>();
        cells.forEach(c -> demand.put(c.key(), c.tIn() + "/" + c.tOut()));
        return canonical + "#" + demand;
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static double round(double v) {
        return Math.round(v * 1e4) / 1e4;
    }
}
