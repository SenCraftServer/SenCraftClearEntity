package com.sencraft.clearentity;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Location;
import org.bukkit.World;

/** Formats cleanup announcements and location values. */
final class MessageFormatter {
    private static final Pattern PLACEHOLDER = Pattern.compile("<([a-z]+)>|\\{([A-Za-z]+)}");

    private MessageFormatter() {
    }

    /** Translates ampersand color codes to Minecraft section-sign codes. */
    static String colorize(String text) {
        return text == null ? "" : text.replace('&', '\u00a7');
    }

    static String location(Location location) {
        return location.getBlockX() + " " + location.getBlockY() + " " + location.getBlockZ();
    }

    static String worldAlias(World world, Map<String, String> aliases) {
        String alias = aliases.get(world.getName());
        return alias == null || alias.isBlank() ? world.getName() : colorize(alias);
    }

    static String render(String template, String prefix, World world, Map<String, String> aliases,
                         Location location, Collection<String> playerNames, int removed) {
        if (template == null || template.isBlank()) {
            return "";
        }
        Map<String, String> values = new HashMap<>();
        values.put("n", Integer.toString(removed));
        values.put("world", world == null ? "" : world.getName());
        values.put("name", world == null ? "" : worldAlias(world, aliases));
        values.put("xyz", location == null ? "" : location(location));
        values.put("players", playerNames == null ? "" : String.join(",", playerNames));
        return renderTemplate(template, prefix, values);
    }

    static String renderTemplate(String template, String prefix, Map<String, String> values) {
        if (template == null || template.isBlank()) {
            return "";
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder rendered = new StringBuilder(template.length());
        while (matcher.find()) {
            String key = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            String value = key.equals("prefix") ? prefix : values.get(key);
            matcher.appendReplacement(rendered,
                    Matcher.quoteReplacement(value == null ? matcher.group() : value));
        }
        matcher.appendTail(rendered);
        return colorize(rendered.toString());
    }
}
