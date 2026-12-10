package com.sencraft.clearentity;

import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.ShulkerBullet;
import org.bukkit.entity.Snowball;

/** Entity categories available to density cleanup. */
enum DenseEntityType {
    ITEM("item") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Item;
        }
    },
    FRAME("frame") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof ItemFrame;
        }
    },
    BOAT("boat") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Boat boat && boat.getPassengers().isEmpty();
        }
    },
    EXP("exp") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof ExperienceOrb;
        }
    },
    FALLING_BLOCK("fallingblock") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof FallingBlock;
        }
    },
    PAINTING("painting") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Painting;
        }
    },
    MINECART("minecart") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Minecart;
        }
    },
    ARROW("arrow") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Arrow;
        }
    },
    SNOWBALL("snowball") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Snowball;
        }
    },
    FIREBALL("fireball") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Fireball;
        }
    },
    SHULKER_BULLET("shulkerbullet") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof ShulkerBullet;
        }
    };

    private final String configKey;

    DenseEntityType(String configKey) {
        this.configKey = configKey;
    }

    String configKey() {
        return configKey;
    }

    abstract boolean matches(Entity entity);
}
