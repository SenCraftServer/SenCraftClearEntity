package com.sencraft.clearentity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Runs scheduled entity cleanup and manages its repeating announcement tasks. */
final class EntityCleanupService {
    private static final long TICKS_PER_SECOND = 20L;

    private final Plugin plugin;
    private final Server server;
    private final Supplier<FileConfiguration> configuration;
    private final List<BukkitTask> promptTasks = new ArrayList<>();
    private BukkitTask cleanupTask;

    EntityCleanupService(Plugin plugin, Supplier<FileConfiguration> configuration) {
        this.plugin = plugin;
        this.server = plugin.getServer();
        this.configuration = configuration;
    }

    void start() {
        stop();
        FileConfiguration config = configuration.get();
        if (!config.getBoolean("ScheduledCleanupEnabled", true)) {
            return;
        }
        long intervalSeconds = config.getInt("ClearEntitySecondTime");
        long intervalTicks = intervalSeconds * TICKS_PER_SECOND;

        cleanupTask = server.getScheduler().runTaskTimer(plugin, this::runScheduledCleanup,
                intervalTicks, intervalTicks);
        schedulePrompts(config, intervalSeconds, intervalTicks);
    }

    void stop() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
        promptTasks.forEach(BukkitTask::cancel);
        promptTasks.clear();
    }

    long clearEntities() {
        FileConfiguration config = configuration.get();
        CleanupPolicy policy = CleanupPolicy.from(config);
        if (!policy.hasTargets()) {
            return 0;
        }

        Set<String> ignoredItems = ItemDropExclusions.compile(config.getStringList("IgnoreCleanDropItems"));
        boolean protectArmorStands = config.getBoolean("ProtectArmorStands", true);
        List<World> worlds = server.getWorlds();
        long removed = 0;
        if (policy.requiresEntityCount()) {
            // Build the size and the removal candidates from the same snapshots.
            List<List<Entity>> snapshots = new ArrayList<>(worlds.size());
            long totalEntities = 0;
            for (World world : worlds) {
                List<Entity> entities = List.copyOf(world.getEntities());
                snapshots.add(entities);
                totalEntities += entities.size();
            }
            if (policy.allTargetsBelowThreshold(totalEntities)) {
                return 0;
            }
            for (List<Entity> entities : snapshots) {
                removed += removeEligible(entities, policy, totalEntities, ignoredItems, protectArmorStands);
            }
        } else {
            for (World world : worlds) {
                removed += removeEligible(List.copyOf(world.getEntities()), policy, 0, ignoredItems,
                        protectArmorStands);
            }
        }
        return removed;
    }

    private int removeEligible(List<Entity> entities, CleanupPolicy policy, long totalEntities,
                               Set<String> ignoredItems, boolean protectArmorStands) {
        int removed = 0;
        for (Entity entity : entities) {
            try {
                if (!entity.isValid() || entity instanceof Player
                        || !policy.shouldClear(entity, totalEntities)) {
                    continue;
                }
                if (EntityProtection.isProtected(entity, protectArmorStands)
                        || isProtectedDrop(entity, ignoredItems)
                        || PassengerSafety.hasPlayerInVehicleTree(entity)) {
                    continue;
                }
                entity.remove();
                removed++;
            } catch (RuntimeException ignored) {
                // Continue the pass if a custom entity disappears or fails during cleanup.
            }
        }
        return removed;
    }

    private void runScheduledCleanup() {
        long removed = clearEntities();
        FileConfiguration config = configuration.get();
        if (config.getBoolean("Broadcast", true)) {
            String message = config.getString("BroadcastClearEntityMessage", "");
            if (!message.isBlank()) {
                server.broadcastMessage(MessageFormatter.renderTemplate(message,
                        config.getString("Prefix", ""),
                        Map.of("entityAmount", Long.toString(removed))));
            }
        }
    }

    private void schedulePrompts(FileConfiguration config, long intervalSeconds, long intervalTicks) {
        String message = config.getString("BroadcastPrompt", "");
        if (!config.getBoolean("Broadcast", true) || message.isBlank()) {
            return;
        }

        config.getIntegerList("BroadcastPromptSecondTime").stream()
                .filter(offset -> offset < intervalSeconds)
                .distinct()
                .sorted()
                .forEach(offset -> {
                    long delayTicks = offset * TICKS_PER_SECOND;
                    String prompt = MessageFormatter.renderTemplate(message,
                            config.getString("Prefix", ""), Map.of(
                                    "remainingSecondTime", Long.toString(intervalSeconds - offset)));
                    BukkitTask task = server.getScheduler().runTaskTimer(plugin,
                            () -> server.broadcastMessage(prompt), delayTicks, intervalTicks);
                    promptTasks.add(task);
                });
    }

    private boolean isProtectedDrop(Entity entity, Set<String> ignoredItems) {
        if (!(entity instanceof Item item)) {
            return false;
        }

        if (ignoredItems.isEmpty()) {
            return false;
        }
        var material = item.getItemStack().getType();
        NamespacedKey key = material.getKeyOrNull();
        return key == null || ignoredItems.contains(key.toString());
    }
}
