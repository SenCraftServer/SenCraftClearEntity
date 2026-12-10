package com.sencraft.clearentity;

import java.util.Collection;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;

/** Settings shared by the two density cleanup rule sets. */
interface DensityRules {
    boolean enabled();

    double scope();

    int amount();

    int remind();

    boolean protectArmorStands();

    boolean worldAllowed(World world);

    boolean canClear(Entity entity);

    String renderMessage(World world, Location location, Collection<String> players, int removed);

    String describe();
}
