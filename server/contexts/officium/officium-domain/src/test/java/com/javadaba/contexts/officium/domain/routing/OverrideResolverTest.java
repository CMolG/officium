package com.javadaba.contexts.officium.domain.routing;

import com.javadaba.contexts.officium.domain.routing.CellDemand.Complexity;
import com.javadaba.contexts.officium.domain.routing.CellDemand.Requirements;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static com.javadaba.contexts.officium.domain.routing.RouterTest.FULL;
import static com.javadaba.contexts.officium.domain.routing.RouterTest.cell;
import static com.javadaba.contexts.officium.domain.routing.RouterTest.model;
import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2609: a machine's overrides of a canonical lockfile, by asymmetric distance, cached by two hashes. */
class OverrideResolverTest {

    private static final CellDemand CELL = cell(0.6, Complexity.MEDIUM, Requirements.NONE);
    private static final ModelProfile TARGET = model("target", "anthropic", 0.85, 600, 60, 3, 15, 0, FULL);
    private static final ModelProfile BACKUP = model("backup", "openai", 0.80, 500, 70, 2, 10, 0, FULL);
    private static final List<ModelProfile> REGISTRY = List.of(TARGET, BACKUP);

    private static RoutingLockfile lockfile(RoutingProfile profile) {
        return new RoutingLockfile(profile, RoutingLockfile.SemVer.FIRST, null, null, "sha256:matrix", "sha256:policy",
                RoutingLockfile.Status.ACTIVE, Map.of(CELL.key(), new RoutingLockfile.Cell("target", List.of("backup"),
                        null, null, null)),
                true);
    }

    private static LocalInventory.LocalModel local(String id, double q, double ttft, double tps) {
        return new LocalInventory.LocalModel(id, "ollama", q, q, q, ttft, tps, FULL);
    }

    @Test
    void aMachineWithTheTargetOrAFallbackRunsTheLockfileAsWrittenWithNoOverride() {
        var primary = OverrideResolver.resolve(lockfile(RoutingProfile.ECO), List.of(CELL), REGISTRY,
                new LocalInventory(Set.of("anthropic"), List.of())).cells().get(CELL.key());
        var fallback = OverrideResolver.resolve(lockfile(RoutingProfile.ECO), List.of(CELL), REGISTRY,
                new LocalInventory(Set.of("openai"), List.of())).cells().get(CELL.key());

        assertThat(primary.executed()).isEqualTo("target");
        assertThat(primary.override()).isFalse();
        assertThat(fallback.executed()).isEqualTo("backup");
        assertThat(fallback.override()).as("a lockfile fallback is canonical routing").isFalse();
    }

    @RepeatedTest(40)
    void aLocalModelAtLeastAsGoodOnEveryAxisIsAtDistanceZero() {
        Random random = new Random(System.nanoTime());
        double q = 0.85 + random.nextDouble() * 0.15;
        double ttft = 100 + random.nextInt(500);
        double tps = 60 + random.nextInt(300);
        var superior = local("superior", q, ttft, tps);
        var resolved = OverrideResolver.resolve(lockfile(RoutingProfile.values()[random.nextInt(4)]), List.of(CELL),
                REGISTRY, new LocalInventory(Set.of(), List.of(superior))).cells().get(CELL.key());

        assertThat(resolved.executed()).isEqualTo("superior");
        assertThat(resolved.override()).isTrue();
        assertThat(resolved.distance()).isZero();
        assertThat(resolved.degradedQuality()).isFalse();
    }

    @Test
    void ecoTakesTheNearestCheapModelAndQualityTheNearestInCapability() {
        var weakFast = local("weak-fast", 0.70, 100, 300);
        var closeSlow = local("close-slow", 0.84, 2_000, 15);
        LocalInventory inventory = new LocalInventory(Set.of(), List.of(weakFast, closeSlow));

        String quality = OverrideResolver.resolve(lockfile(RoutingProfile.QUALITY), List.of(CELL), REGISTRY, inventory)
                .cells().get(CELL.key()).executed();
        String speed = OverrideResolver.resolve(lockfile(RoutingProfile.SPEED), List.of(CELL), REGISTRY, inventory)
                .cells().get(CELL.key()).executed();

        assertThat(quality).as("only the capability deficit counts").isEqualTo("close-slow");
        assertThat(speed).as("the latency excess dominates").isEqualTo("weak-fast");
    }

    @Test
    void belowTheFloorTheNearestModelIsStillAssignedButFlaggedDegraded() {
        var weak = local("weak", 0.40, 200, 80);
        var resolved = OverrideResolver.resolve(lockfile(RoutingProfile.STANDARD), List.of(CELL), REGISTRY,
                new LocalInventory(Set.of(), List.of(weak))).cells().get(CELL.key());

        assertThat(resolved.executed()).isEqualTo("weak");
        assertThat(resolved.degradedQuality()).isTrue();
    }

    @Test
    void withNoViableModelTheCellIsBlockedWithWhatToSetUp() {
        CellDemand strict = cell(0.6, Complexity.MEDIUM, new Requirements(true, true, 128_000, false));
        RoutingLockfile lock = new RoutingLockfile(RoutingProfile.ECO, RoutingLockfile.SemVer.FIRST, null, null,
                "sha256:m", "sha256:p", RoutingLockfile.Status.ACTIVE, Map.of(strict.key(),
                        new RoutingLockfile.Cell("target", List.of("backup"), null, null, null)),
                true);
        var shortContext = new LocalInventory.LocalModel("tiny", "ollama", 0.9, 0.9, 0.9, 100, 100,
                new ModelProfile.Capabilities(true, true, 8_000, false));

        var overrides = OverrideResolver.resolve(lock, List.of(strict), REGISTRY,
                new LocalInventory(Set.of(), List.of(shortContext)));

        assertThat(overrides.cells().get(strict.key()).blockedBecause()).contains("configure");
        assertThat(overrides.diagnostics().blocked()).isEqualTo(1);
        assertThat(overrides.diagnostics().missingProvider()).isIn("anthropic", "openai");
        assertThat(overrides.diagnostics().resolvesShare()).isEqualTo(1.0);
    }

    @Test
    void theCacheKeyChangesWithTheInventoryOrTheLockfileAndOnlyWithThem() {
        LocalInventory a = new LocalInventory(Set.of("anthropic", "openai"), List.of(local("m", 0.7, 210, 40)));
        LocalInventory sameInOtherOrder = new LocalInventory(Set.of("openai", "anthropic"),
                List.of(local("m", 0.7, 220, 40.4)));
        LocalInventory faster = new LocalInventory(Set.of("anthropic", "openai"), List.of(local("m", 0.7, 210, 80)));
        LocalInventory fewer = new LocalInventory(Set.of("anthropic"), List.of(local("m", 0.7, 210, 40)));

        assertThat(a.hash()).isEqualTo(sameInOtherOrder.hash());
        assertThat(a.hash()).isNotEqualTo(faster.hash()).isNotEqualTo(fewer.hash());
        var overrides = OverrideResolver.resolve(lockfile(RoutingProfile.ECO), List.of(CELL), REGISTRY, a);
        assertThat(overrides.baseMatrixHash()).isEqualTo("sha256:matrix");
        assertThat(overrides.inventoryHash()).isEqualTo(a.hash());
    }
}
