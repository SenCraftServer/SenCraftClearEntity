package com.sencraft.clearentity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Immutable settings snapshot for non-mob density cleanup. */
final class DenseSettings implements DensityRules {
    private final boolean enabled;
    private final double scope;
    private final int amount;
    private final int remind;
    private final boolean whitelistWorlds;
    private final Set<String> worlds;
    private final Set<String> protectedTypes;
    private final List<String> protectedVagueTypes;
    private final Set<String> protectedNames;
    private final List<String> protectedVagueNames;
    private final Set<String> protectedLore;
    private final List<String> protectedVagueLore;
    private final Set<DenseEntityType> cleaners;
    private final String prefix;
    private final Map<String, String> aliases;
    private final String message;
    private final boolean protectArmorStands;

    private DenseSettings(boolean enabled, double scope, int amount, int remind,
                          boolean whitelistWorlds, Set<String> worlds, Set<String> protectedTypes,
                          List<String> protectedVagueTypes, Set<String> protectedNames,
                          List<String> protectedVagueNames, Set<String> protectedLore,
                          List<String> protectedVagueLore, Set<DenseEntityType> cleaners, String prefix,
                          Map<String, String> aliases, String message, boolean protectArmorStands) {
        this.enabled = enabled;
        this.scope = scope;
        this.amount = amount;
        this.remind = remind;
        this.whitelistWorlds = whitelistWorlds;
        this.worlds = worlds;
        this.protectedTypes = protectedTypes;
        this.protectedVagueTypes = protectedVagueTypes;
        this.protectedNames = protectedNames;
        this.protectedVagueNames = protectedVagueNames;
        this.protectedLore = protectedLore;
        this.protectedVagueLore = protectedVagueLore;
        this.cleaners = cleaners;
        this.prefix = prefix;
        this.aliases = aliases;
        this.message = message;
        this.protectArmorStands = protectArmorStands;
    }

    /** An inert snapshot used until the first configuration is applied. */
    static DenseSettings disabled() {
        return from(new YamlConfiguration());
    }

    static DenseSettings from(FileConfiguration config) {
        boolean enabled = config.getBoolean("Dense.enable", false);
        double scope = Math.max(0.0D, config.getDouble("Dense.scope", 8.0D));
        int amount = Math.max(1, config.getInt("Dense.amount", 200));
        int remind = Math.max(0, config.getInt("Dense.remind", 0));
        boolean whitelistWorlds = config.getBoolean("Dense.check", false);
        Set<String> worlds = Collections.unmodifiableSet(
                new LinkedHashSet<>(config.getStringList("Dense.world")));

        Set<String> protectedTypes = upperCaseSet(config.getStringList("Dense.type"));
        List<String> protectedVagueTypes = upperCaseList(config.getStringList("Dense.vaguetype"));
        Set<String> protectedNames = colorizedSet(config.getStringList("Dense.name"));
        List<String> protectedVagueNames = colorizedList(config.getStringList("Dense.vaguename"));
        Set<String> protectedLore = colorizedSet(config.getStringList("Dense.lore"));
        List<String> protectedVagueLore = colorizedList(config.getStringList("Dense.vaguelore"));

        Set<DenseEntityType> cleaners = EnumSet.noneOf(DenseEntityType.class);
        var itemSection = config.getConfigurationSection("Dense.item");
        if (itemSection != null) {
            for (DenseEntityType type : DenseEntityType.values()) {
                if (itemSection.getBoolean(type.configKey(), false)) {
                    cleaners.add(type);
                }
            }
        }

        return new DenseSettings(enabled, scope, amount, remind, whitelistWorlds, worlds,
                protectedTypes, protectedVagueTypes, protectedNames, protectedVagueNames,
                protectedLore, protectedVagueLore, cleaners,
                config.getString("Prefix", ""), readAliases(config),
                config.getString("Dense.message", ""),
                config.getBoolean("ProtectArmorStands", true));
    }

    static Map<String, String> readAliases(FileConfiguration config) {
        Map<String, String> aliases = new LinkedHashMap<>();
        var section = config.getConfigurationSection("WorldAlias");
        if (section != null) {
            for (String worldName : section.getKeys(false)) {
                String alias = section.getString(worldName);
                if (alias != null && !alias.isBlank()) {
                    aliases.put(worldName, alias);
                }
            }
        }
        return Collections.unmodifiableMap(aliases);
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
     * Whether the entity matches the enabled category and item exclusion rules.
     */
    public boolean canClear(Entity entity) {
        if (entity instanceof Player) {
            return false;
        }
        for (DenseEntityType type : cleaners) {
            if (!type.matches(entity)) {
                continue;
            }
            if (type == DenseEntityType.ITEM) {
                return !isProtectedItem((Item) entity);
            }
            return true;
        }
        return false;
    }

    private boolean isProtectedItem(Item item) {
        boolean checksMaterial = !protectedTypes.isEmpty() || !protectedVagueTypes.isEmpty();
        boolean checksMetadata = !protectedNames.isEmpty() || !protectedVagueNames.isEmpty()
                || !protectedLore.isEmpty() || !protectedVagueLore.isEmpty();
        if (!checksMaterial && !checksMetadata) {
            return false;
        }

        try {
            ItemStack itemStack = item.getItemStack();
            if (itemStack == null) {
                return true;
            }

            Material material = itemStack.getType();
            if (material == null) {
                return true;
            }
            if (checksMaterial) {
                String materialName = material.name();
                if (protectedTypes.contains(materialName)) {
                    return true;
                }
                for (String vague : protectedVagueTypes) {
                    if (materialName.contains(vague)) {
                        return true;
                    }
                }
            }

            if (!checksMetadata || material == Material.AIR || !itemStack.hasItemMeta()) {
                return false;
            }
            ItemMeta metadata = itemStack.getItemMeta();
            if (metadata == null) {
                return false;
            }

            if ((!protectedNames.isEmpty() || !protectedVagueNames.isEmpty()) && metadata.hasDisplayName()) {
                String name = metadata.getDisplayName();
                if (name != null && (protectedNames.contains(name)
                        || containsText(protectedVagueNames, name))) {
                    return true;
                }
            }
            if ((!protectedLore.isEmpty() || !protectedVagueLore.isEmpty()) && metadata.hasLore()) {
                List<String> lore = metadata.getLore();
                if (lore != null) {
                    for (String line : lore) {
                        if (line != null && (protectedLore.contains(line)
                                || containsText(protectedVagueLore, line))) {
                            return true;
                        }
                    }
                }
            }
            return false;
        } catch (RuntimeException ignored) {
            // When the item data cannot be read, protect it instead of deleting it.
            return true;
        }
    }

    private static boolean containsText(List<String> values, String text) {
        for (String value : values) {
            if (text.contains(value)) {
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
                + ", categories=" + cleaners;
    }
}
