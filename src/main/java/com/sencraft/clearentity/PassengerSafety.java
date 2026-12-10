package com.sencraft.clearentity;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

final class PassengerSafety {
    private PassengerSafety() {
    }

    static boolean hasPlayerInVehicleTree(Entity entity) {
        if (entity instanceof Player) {
            return true;
        }
        try {
            List<Entity> passengers = entity.getPassengers();
            Entity vehicle = entity.getVehicle();
            if (vehicle == null && (passengers == null || passengers.isEmpty())) {
                return false;
            }
            Set<Entity> visitedVehicles = Collections.newSetFromMap(new IdentityHashMap<>());
            Entity root = entity;
            while (visitedVehicles.add(root)) {
                Entity parent = root.getVehicle();
                if (parent == null || visitedVehicles.contains(parent)) {
                    break;
                }
                root = parent;
            }

            Set<Entity> visitedPassengers = Collections.newSetFromMap(new IdentityHashMap<>());
            ArrayDeque<Entity> pending = new ArrayDeque<>();
            pending.add(root);
            while (!pending.isEmpty()) {
                Entity current = pending.removeFirst();
                if (!visitedPassengers.add(current)) {
                    continue;
                }
                if (current instanceof Player) {
                    return true;
                }
                List<Entity> currentPassengers = current.getPassengers();
                if (currentPassengers != null) {
                    pending.addAll(currentPassengers);
                }
            }
            return false;
        } catch (RuntimeException ignored) {
            return true;
        }
    }
}
