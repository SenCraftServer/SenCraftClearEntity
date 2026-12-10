package com.sencraft.clearentity;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Plugin entry point for scheduled cleanup, density cleanup, and the {@code /sce} command. */
public final class SenCraftClearEntityPlugin extends JavaPlugin
        implements CommandExecutor, TabCompleter, Listener {
    private EntityCleanupService cleanupService;
    private DensityCleanupService densityCleanupService;
    private FileConfiguration activeConfiguration;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!reloadPluginConfiguration()) {
            getLogger().severe("配置无效，插件已停用；修复 config.yml 后再启动。");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        cleanupService = new EntityCleanupService(this, () -> activeConfiguration);
        densityCleanupService = new DensityCleanupService(this);
        applyRuntimeConfiguration();
        getServer().getPluginManager().registerEvents(this, this);

        var command = getCommand("sce");
        if (command == null) {
            throw new IllegalStateException("The 'sce' command is missing from plugin.yml");
        }
        command.setExecutor(this);
        command.setTabCompleter(this);

        getLogger().info("SenCraftClearEntity 已启用，清理功能按配置运行");
    }

    @Override
    public void onDisable() {
        if (cleanupService != null) {
            cleanupService.stop();
        }
        getLogger().info("SenCraftClearEntity 已停用");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        densityCleanupService.onEntitySpawn(event.getEntity());
    }

    /** Loads and validates a candidate before replacing the active configuration. */
    boolean reloadPluginConfiguration() {
        File source = new File(getDataFolder(), "config.yml");
        FileConfiguration candidate;
        try (Reader defaults = getTextResource("config.yml");
                Reader configured = Files.newBufferedReader(source.toPath(), StandardCharsets.UTF_8)) {
            candidate = PluginConfigurationValidator.load(defaults, configured);
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException exception) {
            getLogger().severe("无法加载 config.yml；保留现有配置。原因：" + exception.getMessage());
            return false;
        }
        activeConfiguration = candidate;
        return true;
    }

    private void applyRuntimeConfiguration() {
        cleanupService.start();
        densityCleanupService.updateRules(
                DenseSettings.from(activeConfiguration), GatherSettings.from(activeConfiguration));
        logActiveConfiguration();
    }

    private void logActiveConfiguration() {
        getLogger().info("定时清理: enabled=" + activeConfiguration.getBoolean("ScheduledCleanupEnabled")
                + ", 间隔 " + activeConfiguration.getInt("ClearEntitySecondTime")
                + " 秒, 目标选择器 " + activeConfiguration.getStringList("ClearEntityList").size()
                + " 个, 广播=" + activeConfiguration.getBoolean("Broadcast"));
        getLogger().info("过密清理(非生物): " + densityCleanupService.rules().dense().describe());
        getLogger().info("过密清理(生物): " + densityCleanupService.rules().gather().describe());
        getLogger().info("实体保护: ProtectTamedAnimals="
                + activeConfiguration.getBoolean("ProtectTamedAnimals")
                + ", ProtectArmorStands=" + activeConfiguration.getBoolean("ProtectArmorStands"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "entity" -> {
                if (checkPermission(sender, "sce.entity")) {
                    sendEntityCounts(sender);
                }
            }
            case "clear" -> {
                if (checkPermission(sender, "sce.clear")) {
                    long removed = cleanupService.clearEntities();
                    sendMessage(sender, "&a本次清理了 &d" + removed + " &a个实体。");
                }
            }
            case "reload" -> {
                if (checkPermission(sender, "sce.reload")) {
                    if (reloadPluginConfiguration()) {
                        applyRuntimeConfiguration();
                        sendMessage(sender, "&aSenCraftClearEntity 配置已重载。");
                    } else {
                        sendMessage(sender, "&c配置无效，未应用更改；原配置仍在生效。");
                    }
                }
            }
            default -> sendMessage(sender, "&c未知子命令。使用 /sce 查看帮助。");
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }

        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> candidates = new ArrayList<>();
        for (String subcommand : List.of("entity", "clear", "reload")) {
            if (subcommand.startsWith(prefix) && sender.hasPermission("sce." + subcommand)) {
                candidates.add(subcommand);
            }
        }
        return candidates;
    }

    private boolean checkPermission(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        sendMessage(sender, "&c你没有权限执行此命令。");
        return false;
    }

    private void sendHelp(CommandSender sender) {
        if (!checkPermission(sender, "sce.help")) {
            return;
        }
        sendMessage(sender, "&e=== SenCraftClearEntity 帮助 ===");
        if (sender.hasPermission("sce.entity")) {
            sendMessage(sender, "&b/sce entity &a查看实体数量");
        }
        if (sender.hasPermission("sce.clear")) {
            sendMessage(sender, "&b/sce clear &a立即执行一次实体清理");
        }
        if (sender.hasPermission("sce.reload")) {
            sendMessage(sender, "&b/sce reload &a重载配置并重启定时任务");
        }
        sendMessage(sender, "&7过密自动清理由实体生成事件触发，无需命令。");
    }

    private void sendMessage(CommandSender sender, String message) {
        sender.sendMessage(MessageFormatter.renderTemplate(message,
                activeConfiguration.getString("Prefix", ""), Map.of()));
    }

    private void sendEntityCounts(CommandSender sender) {
        Map<String, Long> counts = new HashMap<>();
        long total = 0;

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                String key = EntitySelector.keyOf(entity);
                counts.merge(key.isEmpty() ? "unknown" : key, 1L, Long::sum);
                total++;
            }
        }

        sendMessage(sender, "&a当前实体总数：&e" + total);
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> sendMessage(sender,
                        "&7" + entry.getKey() + "&8: &e" + entry.getValue()));
    }
}
