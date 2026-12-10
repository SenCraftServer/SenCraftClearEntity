package com.sencraft.clearentity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.util.BoundingBox;

/**
 * Density-triggered cleanup using the {@code Dense} and {@code Gather} settings.
 *
 * <p>Both rule sets share a maximum-range count and a delayed candidate snapshot.
 * Classification, safety checks, removal and announcements stay on the server thread.</p>
 */
final class DensityCleanupService {
    /** Limits the extra removals per pass. */
    private static final int EXTRA_CLEAR_SLACK = 8;

    private final Plugin plugin;
    private final Server server;
    private final BukkitScheduler scheduler;
    private final Set<ChunkKey> pendingChunks = new HashSet<>();
    private volatile RulesSnapshot rules = new RulesSnapshot(DenseSettings.disabled(), GatherSettings.disabled());

    DensityCleanupService(Plugin plugin) {
        this.plugin = plugin;
        server = plugin.getServer();
        scheduler = server.getScheduler();
    }

    void updateRules(DenseSettings dense, GatherSettings gather) {
        rules = new RulesSnapshot(dense, gather);
    }

    RulesSnapshot rules() {
        return rules;
    }

    /** Called once per entity spawn event on the main thread. */
    void onEntitySpawn(Entity entity) {
        if (entity == null) {
            return;
        }
        World world = entity.getWorld();
        Location location = entity.getLocation();
        if (world == null || location == null || location.getWorld() == null) {
            return;
        }
        List<RuleRun> runs = activeRuns(rules, world, location);
        if (runs.isEmpty()) {
            return;
        }

        ChunkKey chunkKey = new ChunkKey(world.getUID(), location.getBlockX() >> 4,
                location.getBlockZ() >> 4);
        if (!pendingChunks.add(chunkKey)) {
            return;
        }

        boolean scheduled = false;
        try {
            if (!countNearby(world, location, maximumScope(runs), runs) || !finishCounts(runs)) {
                return;
            }
            Location capturedLocation = location.clone();
            scheduler.runTaskLater(plugin, () -> process(capturedLocation, chunkKey), 1L);
            scheduled = true;
        } finally {
            if (!scheduled) {
                pendingChunks.remove(chunkKey);
            }
        }
    }

    private void process(Location location, ChunkKey chunkKey) {
        pendingChunks.remove(chunkKey);
        World world = location.getWorld();
        List<RuleRun> runs = activeRuns(rules, world, location);
        if (runs.isEmpty()) {
            return;
        }

        NearbySnapshot nearby = collectNearby(world, location, maximumScope(runs), runs);
        if (nearby == null || !finishCounts(runs)) {
            return;
        }

        selectCandidates(nearby, runs);
        removeCandidates(world, location, runs);
    }

    private static List<RuleRun> activeRuns(RulesSnapshot snapshot, World world, Location location) {
        List<RuleRun> runs = new ArrayList<>(2);
        addRunIfAllowed(runs, snapshot.dense(), world, location);
        addRunIfAllowed(runs, snapshot.gather(), world, location);
        return runs;
    }

    private static void addRunIfAllowed(
            List<RuleRun> runs, DensityRules rule, World world, Location location) {
        if (rule.enabled() && rule.worldAllowed(world)) {
            runs.add(new RuleRun(rule, location));
        }
    }

    private static double maximumScope(List<RuleRun> runs) {
        double maximum = 0.0D;
        for (RuleRun run : runs) {
            maximum = Math.max(maximum, run.rule().scope());
        }
        return maximum;
    }

    private static boolean countNearby(World world, Location location, double scope, List<RuleRun> runs) {
        try {
            Collection<Entity> nearby = world.getNearbyEntities(location, scope, scope, scope);
            for (Entity entity : nearby) {
                BoundingBox bounds = entityBounds(entity);
                for (RuleRun run : runs) {
                    if (run.contains(bounds)) {
                        run.incrementCount();
                    }
                }
            }
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static NearbySnapshot collectNearby(
            World world, Location location, double scope, List<RuleRun> runs) {
        try {
            Collection<Entity> nearby = world.getNearbyEntities(location, scope, scope, scope);
            List<EntitySample> samples = new ArrayList<>(nearby.size());
            for (Entity entity : nearby) {
                BoundingBox bounds = entityBounds(entity);
                boolean inConfiguredScope = false;
                for (RuleRun run : runs) {
                    if (run.contains(bounds)) {
                        inConfiguredScope = true;
                        run.incrementCount();
                        if (entity instanceof Player player) {
                            String name = player.getName();
                            if (name != null && !name.isBlank()) {
                                run.players().add(name);
                            }
                        }
                    }
                }
                if (inConfiguredScope) {
                    samples.add(new EntitySample(entity, bounds));
                }
            }
            return new NearbySnapshot(samples);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static BoundingBox entityBounds(Entity entity) {
        try {
            BoundingBox bounds = entity.getBoundingBox();
            if (bounds != null) {
                return bounds;
            }
            Location location = entity.getLocation();
            if (location == null) {
                return null;
            }
            double x = location.getX();
            double y = location.getY();
            double z = location.getZ();
            return new BoundingBox(x, y, z, x, y, z);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static boolean finishCounts(List<RuleRun> runs) {
        boolean overThreshold = false;
        for (RuleRun run : runs) {
            if (run.count() > run.rule().amount()) {
                run.markOverThreshold();
                overThreshold = true;
            }
        }
        return overThreshold;
    }

    private static void selectCandidates(NearbySnapshot nearby, List<RuleRun> runs) {
        Map<Entity, Boolean> safeToRemove = new IdentityHashMap<>();
        for (EntitySample sample : nearby.samples()) {
            Entity entity = sample.entity();
            for (RuleRun run : runs) {
                if (!run.overThreshold() || !run.hasRemovalCapacity() || !run.contains(sample.bounds())) {
                    continue;
                }
                if (entity instanceof Player) {
                    continue;
                }
                try {
                    if (!run.rule().canClear(entity)) {
                        continue;
                    }
                } catch (RuntimeException ignored) {
                    continue;
                }
                Boolean safe = safeToRemove.get(entity);
                if (safe == null) {
                    safe = isSafeToRemove(entity);
                    safeToRemove.put(entity, safe);
                }
                if (safe && !EntityProtection.isProtected(entity, run.rule().protectArmorStands())) {
                    run.candidates().add(entity);
                }
            }
        }
    }

    private static boolean isSafeToRemove(Entity entity) {
        try {
            return entity.isValid() && !PassengerSafety.hasPlayerInVehicleTree(entity);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private void removeCandidates(World world, Location location, List<RuleRun> runs) {
        Set<Entity> removedEntities = Collections.newSetFromMap(new IdentityHashMap<>());
        for (RuleRun run : runs) {
            for (Entity entity : run.candidates()) {
                if (!removedEntities.add(entity)) {
                    continue;
                }
                try {
                    if (entity.isValid()) {
                        entity.remove();
                        run.incrementRemoved();
                    }
                } catch (RuntimeException ignored) {
                    // A custom entity can disappear between selection and removal.
                }
            }
            broadcast(world, location, run);
        }
    }

    private void broadcast(World world, Location location, RuleRun run) {
        if (run.removed() == 0 || run.rule().remind() <= 0) {
            return;
        }
        String message = run.rule().renderMessage(world, location, run.players(), run.removed());
        if (message.isBlank()) {
            return;
        }
        for (int i = 0; i < run.rule().remind(); i++) {
            server.broadcastMessage(message);
        }
    }

    record RulesSnapshot(DenseSettings dense, GatherSettings gather) {
    }

    private record NearbySnapshot(List<EntitySample> samples) {
    }

    private record EntitySample(Entity entity, BoundingBox bounds) {
    }

    private record ChunkKey(UUID worldId, int x, int z) {
    }

    private static final class RuleRun {
        private final DensityRules rule;
        private final BoundingBox scopeBounds;
        private final List<Entity> candidates = new ArrayList<>();
        private final Set<String> players = new LinkedHashSet<>();
        private int count;
        private int removed;
        private long maximumRemovals;
        private boolean overThreshold;

        private RuleRun(DensityRules rule, Location location) {
            this.rule = rule;
            double scope = rule.scope();
            scopeBounds = new BoundingBox(location.getX() - scope, location.getY() - scope,
                    location.getZ() - scope, location.getX() + scope,
                    location.getY() + scope, location.getZ() + scope);
        }

        private boolean contains(BoundingBox bounds) {
            return bounds != null && bounds.overlaps(scopeBounds);
        }

        private DensityRules rule() {
            return rule;
        }

        private List<Entity> candidates() {
            return candidates;
        }

        private Set<String> players() {
            return players;
        }

        private int count() {
            return count;
        }

        private void incrementCount() {
            count++;
        }

        private boolean overThreshold() {
            return overThreshold;
        }

        private void markOverThreshold() {
            overThreshold = true;
            maximumRemovals = (long) count - rule.amount() + EXTRA_CLEAR_SLACK;
        }

        private boolean hasRemovalCapacity() {
            return candidates.size() < maximumRemovals;
        }

        private int removed() {
            return removed;
        }

        private void incrementRemoved() {
            removed++;
        }
    }
}
