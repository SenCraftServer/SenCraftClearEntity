package com.sencraft.clearentity;

import java.util.Set;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Tameable;

/** Immutable settings snapshot for one scheduled cleanup. */
final class CleanupPolicy {
    private final Set<String> clearSelectors;
    private final Set<String> noCleanNamedSelectors;
    private final Set<String> mustCleanNamedSelectors;
    private final Set<String> limitSelectors;
    private final boolean cleanNamedEntities;
    private final boolean protectTamedAnimals;
    private final boolean limitAllEntities;
    private final int entityThreshold;

    private CleanupPolicy(FileConfiguration config) {
        clearSelectors = EntitySelector.compile(config.getStringList("ClearEntityList"));
        noCleanNamedSelectors = EntitySelector.compile(config.getStringList("NoCleanNamedEntities"));
        mustCleanNamedSelectors = EntitySelector.compile(config.getStringList("MustCleanNamedEntities"));
        limitSelectors = EntitySelector.compile(config.getStringList("LimitEntities"));
        cleanNamedEntities = config.getBoolean("CleanNamedEntities", true);
        protectTamedAnimals = config.getBoolean("ProtectTamedAnimals", true);
        limitAllEntities = config.getBoolean("LimitAllEntities", false);
        entityThreshold = Math.max(0, config.getInt("TotalEntityAmountThreshold", 1200));
    }

    static CleanupPolicy from(FileConfiguration config) {
        return new CleanupPolicy(config);
    }

    boolean requiresEntityCount() {
        return limitAllEntities || !limitSelectors.isEmpty();
    }

    boolean hasTargets() {
        return !clearSelectors.isEmpty() || (!cleanNamedEntities && !mustCleanNamedSelectors.isEmpty());
    }

    boolean allTargetsBelowThreshold(long totalEntities) {
        return limitAllEntities && totalEntities <= entityThreshold;
    }

    boolean shouldClear(Entity entity, long totalEntities) {
        if (protectTamedAnimals && entity instanceof Tameable tameable && tameable.isTamed()) {
            return false;
        }

        String key = EntitySelector.keyOf(entity);
        if (key.isEmpty()) {
            return false;
        }
        if (cleanNamedEntities) {
            if (!EntitySelector.matches(clearSelectors, entity, key)) {
                return false;
            }
            if (entity.getCustomName() != null
                    && EntitySelector.matches(noCleanNamedSelectors, entity, key)) {
                return false;
            }
        } else if (entity.getCustomName() != null) {
            if (!EntitySelector.matches(mustCleanNamedSelectors, entity, key)) {
                return false;
            }
        } else if (!EntitySelector.matches(clearSelectors, entity, key)) {
            return false;
        }

        if (limitAllEntities) {
            return totalEntities > entityThreshold;
        }
        return !EntitySelector.matches(limitSelectors, entity, key) || totalEntities > entityThreshold;
    }
}
