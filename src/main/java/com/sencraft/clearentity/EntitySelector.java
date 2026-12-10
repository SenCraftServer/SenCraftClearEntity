package com.sencraft.clearentity;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;

final class EntitySelector {
    private EntitySelector() {
    }

    static String keyOf(Entity entity) {
        EntityType type = entity.getType();
        if (type == null) {
            return "";
        }
        var key = type.getKeyOrNull();
        return key == null ? "" : key.toString();
    }

    static Set<String> compile(List<String> selectors) {
        return selectors.stream().map(EntitySelector::normalize).collect(Collectors.toUnmodifiableSet());
    }

    static String normalize(String selector) {
        return selector.trim().toLowerCase(Locale.ROOT);
    }

    static boolean matches(Set<String> selectors, Entity entity, String entityKey) {
        return !(entity instanceof Player) && (selectors.contains(entityKey)
                || (entity instanceof Animals && selectors.contains("animals"))
                || (entity instanceof Monster && selectors.contains("monster"))
                || (entity instanceof Projectile && selectors.contains("projectile")));
    }
}
