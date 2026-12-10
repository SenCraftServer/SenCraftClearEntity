package com.sencraft.clearentity;

import java.io.IOException;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/** Loads, merges and validates operator configuration before it becomes active. */
final class PluginConfigurationValidator {
    private static final int MAX_INTERVAL_SECONDS = Integer.MAX_VALUE / 20;
    private static final Pattern NAMESPACED_KEY = Pattern.compile("[a-z0-9._-]+:[a-z0-9/._-]+");
    private static final Pattern TYPE_KEY = Pattern.compile("[A-Za-z0-9._:-]+");
    private static final int MAX_CONFIG_CHARS = 256 * 1024;
    private static final int MAX_PROMPT_COUNT = 64;
    private static final int MAX_LIST_ENTRIES = 1024;
    private static final int MAX_TEXT_LENGTH = 256;
    private PluginConfigurationValidator() {
    }

    static FileConfiguration load(Reader defaults, Reader configured)
            throws IOException, InvalidConfigurationException {
        // Parse the operator file first so its errors take precedence over default-file errors.
        Map<String, Object> configuredValues = readMap(configured);
        Map<String, Object> defaultValues = readMap(defaults);
        Map<String, Object> merged = new LinkedHashMap<>(defaultValues);
        for (Map.Entry<String, Object> entry : configuredValues.entrySet()) {
            String key = entry.getKey();
            if (!defaultValues.containsKey(key)) {
                throw invalid(key, "未知配置项");
            }
            if (entry.getValue() == null) {
                throw invalid(key, "不能为 null");
            }
            merged.put(key, mergeValues(defaultValues.get(key), entry.getValue(), key));
        }

        YamlConfiguration result = new YamlConfiguration();
        copySection(result, merged);
        validate(result);
        return result;
    }

    private static Map<String, Object> readMap(Reader reader) throws IOException, InvalidConfigurationException {
        if (reader == null) {
            throw new IOException("未找到 config.yml");
        }
        StringBuilder contents = new StringBuilder();
        char[] buffer = new char[4096];
        int length;
        while ((length = reader.read(buffer)) != -1) {
            if (contents.length() + length > MAX_CONFIG_CHARS) {
                throw new IOException("config.yml 超出大小限制（256 Ki 字符）");
            }
            contents.append(buffer, 0, length);
        }
        if (!contents.isEmpty() && contents.charAt(0) == '\uFEFF') {
            contents.deleteCharAt(0);
        }
        LoaderOptions options = new LoaderOptions();
        options.setCodePointLimit(MAX_CONFIG_CHARS);
        options.setNestingDepthLimit(16);
        options.setMaxAliasesForCollections(0);
        options.setAllowDuplicateKeys(false);
        Object document;
        try {
            // This file only needs scalar values, lists and nested mappings; no Bukkit object
            // deserialization is performed.
            document = new Yaml(new SafeConstructor(options)).load(contents.toString());
        } catch (YAMLException exception) {
            throw new InvalidConfigurationException("YAML 格式无效（不支持重复键、对象标签或集合别名）", exception);
        }
        if (!(document instanceof Map<?, ?> entries)) {
            throw new InvalidConfigurationException("config.yml 必须包含键值映射");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : entries.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new InvalidConfigurationException("config.yml 配置项名称必须是字符串");
            }
            result.put(key, entry.getValue());
        }
        return result;
    }

    private static Object mergeValues(Object defaultValue, Object configuredValue, String path) {
        if (!(configuredValue instanceof Map<?, ?> configuredMap)
                || !(defaultValue instanceof Map<?, ?> defaultMap)) {
            return configuredValue;
        }
        Map<Object, Object> merged = new LinkedHashMap<>(defaultMap);
        for (Map.Entry<?, ?> entry : configuredMap.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw invalid(path, "配置项名称必须是字符串");
            }
            Object value = entry.getValue();
            if (value == null) {
                throw invalid(path + "." + key, "不能为 null");
            }
            if (!path.equals("WorldAlias") && !defaultMap.containsKey(key)) {
                throw invalid(path + "." + key, "未知配置项");
            }
            Object mergedValue = path.equals("WorldAlias")
                    ? value : mergeValues(defaultMap.get(key), value, path + "." + key);
            merged.put(key, mergedValue);
        }
        return merged;
    }

    private static void copySection(ConfigurationSection section, Map<?, ?> values) {
        for (Map.Entry<?, ?> entry : values.entrySet()) {
            String key = (String) entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                copySection(section.createSection(key), nested);
            } else if (value != null) {
                section.set(key, value);
            }
        }
    }

    static void validate(FileConfiguration config) {
        requireBoolean(config, "ScheduledCleanupEnabled");
        requireInteger(config, "ClearEntitySecondTime", 1, MAX_INTERVAL_SECONDS);
        requireBoolean(config, "Broadcast");
        requireBoolean(config, "CleanNamedEntities");
        requireBoolean(config, "LimitAllEntities");
        requireBoolean(config, "ProtectTamedAnimals");
        requireBoolean(config, "ProtectArmorStands");
        requireString(config, "Prefix");
        requireString(config, "BroadcastPrompt");
        requireString(config, "BroadcastClearEntityMessage");
        requireInteger(config, "TotalEntityAmountThreshold", 0, Integer.MAX_VALUE);

        requireSelectorList(config, "ClearEntityList");
        requireSelectorList(config, "LimitEntities");
        requireSelectorList(config, "NoCleanNamedEntities");
        requireSelectorList(config, "MustCleanNamedEntities");
        requireItemKeyList(config, "IgnoreCleanDropItems");
        validatePromptTimes(config);
        validateWorldAlias(config);
        validateDense(config);
        validateGather(config);
    }

    private static void validateDense(FileConfiguration config) {
        requireSection(config, "Dense");
        requireBoolean(config, "Dense.enable");
        requireBoolean(config, "Dense.check");
        requireNumber(config, "Dense.scope", 0.01D, 1024.0D);
        requireInteger(config, "Dense.amount", 1, Integer.MAX_VALUE);
        requireInteger(config, "Dense.remind", 0, 1000);
        requireWorldNameList(config, "Dense.world");
        requireTypeList(config, "Dense.type");
        requireTypeList(config, "Dense.vaguetype");
        requireTextList(config, "Dense.name");
        requireTextList(config, "Dense.vaguename");
        requireTextList(config, "Dense.lore");
        requireTextList(config, "Dense.vaguelore");
        requireString(config, "Dense.message");
        requireSection(config, "Dense.item");
        for (DenseEntityType type : DenseEntityType.values()) {
            requireBoolean(config, "Dense.item." + type.configKey());
        }
    }

    private static void validateGather(FileConfiguration config) {
        requireSection(config, "Gather");
        requireBoolean(config, "Gather.enable");
        requireBoolean(config, "Gather.check");
        requireBoolean(config, "Gather.tameable");
        requireNumber(config, "Gather.scope", 0.01D, 1024.0D);
        requireInteger(config, "Gather.amount", 1, Integer.MAX_VALUE);
        requireInteger(config, "Gather.remind", 0, 1000);
        requireWorldNameList(config, "Gather.world");
        requireSection(config, "Gather.name");
        requireBoolean(config, "Gather.name.enable");
        requireTextList(config, "Gather.name.name");
        requireTextList(config, "Gather.name.vaguename");
        requireTypeList(config, "Gather.entity");
        requireTypeList(config, "Gather.vagueentity");
        requireTypeList(config, "Gather.type");
        requireTypeList(config, "Gather.vaguetype");
        requireString(config, "Gather.message");
        requireSection(config, "Gather.mobs");
        for (GatherEntityCategory category : GatherEntityCategory.values()) {
            requireBoolean(config, "Gather.mobs." + category.configKey());
        }
    }

    private static void validateWorldAlias(FileConfiguration config) {
        if (!(config.get("WorldAlias") instanceof ConfigurationSection section)) {
            throw invalid("WorldAlias", "必须是键值映射");
        }
        for (String worldName : section.getKeys(false)) {
            Object value = section.get(worldName);
            if (!(value instanceof String text) || text.isBlank()) {
                throw invalid("WorldAlias." + worldName, "必须是非空字符串");
            }
            if (text.length() > MAX_TEXT_LENGTH) {
                throw invalid("WorldAlias." + worldName, "长度不能超过 " + MAX_TEXT_LENGTH);
            }
        }
    }

    private static void requireInteger(FileConfiguration config, String path, int minimum, int maximum) {
        if (!(config.get(path) instanceof Integer value)) {
            throw invalid(path, "必须是整数");
        }
        if (value < minimum || value > maximum) {
            throw invalid(path, "必须介于 " + minimum + " 和 " + maximum + " 之间");
        }
    }

    private static void requireNumber(FileConfiguration config, String path, double minimum, double maximum) {
        if (!(config.get(path) instanceof Number number)) {
            throw invalid(path, "必须是数字");
        }
        double value = number.doubleValue();
        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            throw invalid(path, "必须介于 " + minimum + " 和 " + maximum + " 之间");
        }
    }

    private static void requireBoolean(FileConfiguration config, String path) {
        if (!(config.get(path) instanceof Boolean)) {
            throw invalid(path, "必须是 true 或 false");
        }
    }

    private static void requireString(FileConfiguration config, String path) {
        if (!(config.get(path) instanceof String)) {
            throw invalid(path, "必须是字符串");
        }
    }

    private static void requireSection(FileConfiguration config, String path) {
        if (!(config.get(path) instanceof ConfigurationSection)) {
            throw invalid(path, "必须是键值映射");
        }
    }

    private static void requireSelectorList(FileConfiguration config, String path) {
        Object raw = config.get(path);
        if (!(raw instanceof List<?> values)) {
            throw invalid(path, "必须是列表");
        }
        requireListSize(path, values);
        for (Object value : values) {
            if (!(value instanceof String text)) {
                throw invalid(path, "列表中的每一项都必须是字符串");
            }
            String normalized = text.trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty()) {
                throw invalid(path, "列表中不能包含空项");
            }
            if (normalized.length() > MAX_TEXT_LENGTH) {
                throw invalid(path, "条目长度不能超过 " + MAX_TEXT_LENGTH);
            }
            boolean validCategory = switch (normalized) {
                case "animals", "monster", "projectile" -> true;
                default -> false;
            };
            if (!validCategory && !NAMESPACED_KEY.matcher(normalized).matches()) {
                throw invalid(path, "无效条目 '" + text + "'；示例：animals 或 minecraft:item");
            }
        }
    }

    private static void requireItemKeyList(FileConfiguration config, String path) {
        Object raw = config.get(path);
        if (!(raw instanceof List<?> values)) {
            throw invalid(path, "必须是列表");
        }
        requireListSize(path, values);
        for (Object value : values) {
            if (!(value instanceof String text)) {
                throw invalid(path, "列表中的每一项都必须是字符串");
            }
            String normalized = text.trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty()) {
                throw invalid(path, "列表中不能包含空项");
            }
            if (!NAMESPACED_KEY.matcher(normalized).matches()) {
                throw invalid(path, "无效条目 '" + text + "'；示例：minecraft:diamond");
            }
        }
    }

    private static void requireTypeList(FileConfiguration config, String path) {
        Object raw = config.get(path);
        if (!(raw instanceof List<?> values)) {
            throw invalid(path, "必须是列表");
        }
        requireListSize(path, values);
        for (Object value : values) {
            if (!(value instanceof String text)) {
                throw invalid(path, "列表中的每一项都必须是字符串");
            }
            String normalized = text.trim();
            if (normalized.isEmpty()) {
                throw invalid(path, "列表中不能包含空项");
            }
            if (!TYPE_KEY.matcher(normalized).matches()) {
                throw invalid(path, "无效条目 '" + text + "'；示例：DIAMOND_SWORD 或 VEX");
            }
        }
    }

    private static void requireTextList(FileConfiguration config, String path) {
        Object raw = config.get(path);
        if (!(raw instanceof List<?> values)) {
            throw invalid(path, "必须是列表");
        }
        requireListSize(path, values);
        for (Object value : values) {
            if (!(value instanceof String text)) {
                throw invalid(path, "列表中的每一项都必须是字符串");
            }
            if (text.trim().isEmpty()) {
                throw invalid(path, "列表中不能包含空项");
            }
            if (text.length() > MAX_TEXT_LENGTH) {
                throw invalid(path, "条目长度不能超过 " + MAX_TEXT_LENGTH);
            }
        }
    }

    private static void requireWorldNameList(FileConfiguration config, String path) {
        requireTextList(config, path);
    }

    private static void requireListSize(String path, List<?> values) {
        if (values.size() > MAX_LIST_ENTRIES) {
            throw invalid(path, "最多可配置 " + MAX_LIST_ENTRIES + " 项");
        }
    }

    private static void validatePromptTimes(FileConfiguration config) {
        Object raw = config.get("BroadcastPromptSecondTime");
        if (!(raw instanceof List<?> values)) {
            throw invalid("BroadcastPromptSecondTime", "必须是整数列表");
        }

        if (values.size() > MAX_PROMPT_COUNT) {
            throw invalid("BroadcastPromptSecondTime", "最多可配置 " + MAX_PROMPT_COUNT + " 项");
        }
        for (Object value : values) {
            if (!(value instanceof Integer seconds) || seconds < 0) {
                throw invalid("BroadcastPromptSecondTime", "列表中的每一项都必须是非负整数秒数");
            }
        }
    }

    private static IllegalArgumentException invalid(String path, String message) {
        return new IllegalArgumentException(path + "：" + message);
    }
}
