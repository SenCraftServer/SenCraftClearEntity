package com.sencraft.clearentity;

import org.bukkit.entity.Ambient;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Flying;
import org.bukkit.entity.Golem;
import org.bukkit.entity.Monster;
import org.bukkit.entity.NPC;
import org.bukkit.entity.Slime;
import org.bukkit.entity.WaterMob;

/** Creature categories available to density cleanup. */
enum GatherEntityCategory {
    WATERMOB("watermob") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof WaterMob;
        }
    },
    MONSTER("monster") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Monster;
        }
    },
    ANIMALS("animals") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Animals;
        }
    },
    NPC("npc") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof NPC;
        }
    },
    FLYING("flying") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Flying;
        }
    },
    GOLEM("golem") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Golem;
        }
    },
    SLIME("slime") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Slime;
        }
    },
    AMBIENT("ambient") {
        @Override
        boolean matches(Entity entity) {
            return entity instanceof Ambient;
        }
    };

    private final String configKey;

    GatherEntityCategory(String configKey) {
        this.configKey = configKey;
    }

    String configKey() {
        return configKey;
    }

    abstract boolean matches(Entity entity);
}
