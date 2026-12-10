package com.sencraft.clearentity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;

/** Immutable settings snapshot for creature density cleanup. */
final class GatherSettings implements DensityRules {
    private final boolean enabled;
    private final double scope;
    private final int amount;
    private final int remind;
    private final boolean whitelistWorlds;
    private final Set<String> worlds;
    private final boolean cleanTamed;
    private final boolean nameCheckEnabled;
    private final Set<String> protectedNames;
    private final List<String> protectedVagueNames;
    private final Set<String> mustClearTypes;
    private final List<String> mustClearVagueTypes;
    private final Set<String> neverClearTypes;
    private final List<String> neverClearVagueTypes;
    private final Set<GatherEntityCategory> cleaners;
    private final String prefix;
    private final Map<String, String> aliases;
    private final String message;
    private final boolean protectArmorStands;

    private GatherSettings(boolean enabled, double scope, int amount, int remind,
                           boolean whitelistWorlds, Set<String> worlds, boolean cleanTamed,
                           boolean nameCheckEnabled, Set<String> protectedNames,
                           List<String> protectedVagueNames, Set<String> mustClearTypes,
                           List<String> mustClearVagueTypes, Set<String> neverClearTypes,
                           List<String> neverClearVagueTypes, Set<GatherEntityCategory> cleaners,
                           String prefix, Map<String, String> aliases, String message,
                           boolean protectArmorStands) {
        this.enabled = enabled;
        this.scope = scope;
        this.amount = amount;
        this.remind = remind;
        this.whitelistWorlds = whitelistWorlds;
        this.worlds = worlds;
        this.cleanTamed = cleanTamed;
        this.nameCheckEnabled = nameCheckEnabled;
        this.protectedNames = protectedNames;
        this.protectedVagueNames = protectedVagueNames;
        this.mustClearTypes = mustClearTypes;
        this.mustClearVagueTypes = mustClearVagueTypes;
        this.neverClearTypes = neverClearTypes;
        this.neverClearVagueTypes = neverClearVagueTypes;
        this.cleaners = cleaners;
        this.prefix = prefix;
        this.aliases = aliases;
        this.message = message;
        this.protectArmorStands = protectArmorStands;
    }

    /** An inert snapshot used until the first configuration is applied. */
    static GatherSettings disabled() {
        return from(new YamlConfiguration());
    }

    static GatherSettings from(FileConfiguration config) {
        boolean enabled = config.getBoolean("Gather.enable", false);
        double scope = Math.max(0.0D, config.getDouble("Gather.scope", 6.0D));
        int amount = Math.max(1, config.getInt("Gather.amount", 128));
        int remind = Math.max(0, config.getInt("Gather.remind", 0));
        boolean whitelistWorlds = config.getBoolean("Gather.check", false);
        Set<String> worlds = Collections.unmodifiableSet(
                new LinkedHashSet<>(config.getStringList("Gather.world")));
        boolean cleanTamed = config.getBoolean("Gather.tameable", false);
        boolean nameCheckEnabled = config.getBoolean("Gather.name.enable", false);
        Set<String> protectedNames = colorizedSet(config.getStringList("Gather.name.name"));
        List<String> protectedVagueNames = colorizedList(config.getStringList("Gather.name.vaguename"));
        Set<String> mustClearTypes = upperCaseSet(config.getStringList("Gather.entity"));
        List<String> mustClearVagueTypes = upperCaseList(config.getStringList("Gather.vagueentity"));
        Set<String> neverClearTypes = upperCaseSet(config.getStringList("Gather.type"));
        List<String> neverClearVagueTypes = upperCaseList(config.getStringList("Gather.vaguetype"));

        Set<GatherEntityCategory> cleaners = EnumSet.noneOf(GatherEntityCategory.class);
        var mobSection = config.getConfigurationSection("Gather.mobs");
        if (mobSection != null) {
            for (GatherEntityCategory category : GatherEntityCategory.values()) {
                if (mobSection.getBoolean(category.configKey(), false)) {
                    cleaners.add(category);
                }
            }
        }

        return new GatherSettings(enabled, scope, amount, remind, whitelistWorlds, worlds,
                cleanTamed, nameCheckEnabled, protectedNames, protectedVagueNames, mustClearTypes,
                mustClearVagueTypes, neverClearTypes, neverClearVagueTypes, cleaners,
                config.getString("Prefix", ""), DenseSettings.readAliases(config),
                config.getString("Gather.message", ""),
                config.getBoolean("ProtectArmorStands", true));
    }

    private static Set<String> upperCaseSet(List<String> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(upperCaseList(values)));
    }

    private static Set<String> colorizedSet(List<String> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(colorizedList(values)));
    }

    private static List<String> upperCaseList(List<String> values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String normalized = value.trim().toUpperCase(Locale.ROOT);
            if (!normalized.isEmpty()) {
                result.add(normalized);
            }
        }
        return Collections.unmodifiableList(result);
    }

    private static List<String> colorizedList(List<String> values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String normalized = MessageFormatter.colorize(value.trim());
            if (!normalized.isEmpty()) {
                result.add(normalized);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public boolean enabled() {
        return enabled;
    }

    public double scope() {
        return scope;
    }

    public int amount() {
        return amount;
    }

    public int remind() {
        return remind;
    }

    public boolean protectArmorStands() {
        return protectArmorStands;
    }

    public boolean worldAllowed(World world) {
        if (world == null) {
            return false;
        }
        boolean listed = worlds.contains(world.getName());
        return whitelistWorlds == listed;
    }

    /**
     * Whether the entity matches the configured creature cleanup rules.
     */
    public boolean canClear(Entity entity) {
        if (entity instanceof Player) {
            return false;
        }
        EntityType entityType = entity.getType();
        if (entityType == null) {
            return false;
        }
        String typeName = entityType.name();
        boolean mustClear = mustClearTypes.contains(typeName) || containsType(mustClearVagueTypes, typeName);
        if (!mustClear && (neverClearTypes.contains(typeName)
                || containsType(neverClearVagueTypes, typeName))) {
            return false;
        }
        if (!mustClear) {
            boolean categoryMatches = false;
            for (GatherEntityCategory category : cleaners) {
                if (category.matches(entity)) {
                    categoryMatches = true;
                    break;
                }
            }
            if (!categoryMatches) {
                return false;
            }
        }
        if (!cleanTamed && entity instanceof Tameable tameable && tameable.isTamed()) {
            return false;
        }

        String customName = entity.getCustomName();
        if (customName != null) {
            if (!nameCheckEnabled || protectedNames.contains(customName)) {
                return false;
            }
            for (String vague : protectedVagueNames) {
                if (customName.contains(vague)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean containsType(List<String> values, String typeName) {
        for (String value : values) {
            if (typeName.contains(value)) {
                return true;
            }
        }
        return false;
    }

    public String renderMessage(World world, Location location, Collection<String> players, int removed) {
        return MessageFormatter.render(message, prefix, world, aliases, location, players, removed);
    }

    /** Human readable one-line summary used in the startup log. */
    public String describe() {
        return "enabled=" + enabled + ", scope=" + scope + ", amount=" + amount
                + ", remind=" + remind + ", worldMode=" + (whitelistWorlds ? "whitelist" : "blacklist")
                + ", worlds=" + worlds + ", tameable=" + cleanTamed + ", categories=" + cleaners;
    }
}
