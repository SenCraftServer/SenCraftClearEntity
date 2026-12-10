package com.sencraft.clearentity;

import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Protection checks shared by scheduled and density cleanup. */
final class EntityProtection {
    /** Metadata key identifying a Citizens NPC. */
    private static final String CITIZENS_NPC_METADATA = "NPC";

    private EntityProtection() {
    }

    static boolean isProtected(Entity entity, boolean protectArmorStands) {
        if (entity instanceof Player) {
            return true;
        }
        if (protectArmorStands && entity instanceof ArmorStand) {
            return true;
        }
        return isCitizensNpc(entity);
    }

    private static boolean isCitizensNpc(Entity entity) {
        try {
            return entity.hasMetadata(CITIZENS_NPC_METADATA);
        } catch (RuntimeException ignored) {
            return true;
        }
    }
}
