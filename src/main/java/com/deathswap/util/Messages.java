package com.deathswap.util;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * 消息管理：从 messages.yml 读取文本并统一加前缀。
 *
 * <p>每次重载都会重新读取磁盘上的文件，方便服主热改文案。</p>
 */
public final class Messages {

    private final DeathSwapPlugin plugin;
    private YamlConfiguration config;
    /** 内置默认文案：服主还没加的新节点从这里兜底，升级后不会出现缺消息 */
    private YamlConfiguration defaults;
    private String prefix = "";

    public Messages(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 读取 messages.yml，文件不存在时释放内置默认文件。
     */
    public void load() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
        this.defaults = loadDefaults();
        this.prefix = Text.color(getString("prefix", ""));
    }

    private YamlConfiguration loadDefaults() {
        InputStream stream = plugin.getResource("messages.yml");
        if (stream == null) {
            return new YamlConfiguration();
        }
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException exception) {
            plugin.getLogger().warning("读取内置 messages.yml 失败: " + exception.getMessage());
            return new YamlConfiguration();
        }
    }

    private String getString(String key, String fallback) {
        String value = config.getString(key);
        if (value == null && defaults != null) {
            value = defaults.getString(key);
        }
        return value == null ? fallback : value;
    }

    public String prefix() {
        return prefix;
    }

    /**
     * 读取并着色一条消息，缺失时返回醒目的占位提示。
     */
    public String get(String key) {
        return get(key, Collections.emptyMap());
    }

    public String get(String key, Map<String, String> placeholders) {
        String raw = getString(key, null);
        if (raw == null) {
            return Text.color("&c[DeathSwap] 缺少消息节点: " + key);
        }
        return Text.color(Text.placeholders(raw, placeholders));
    }

    /**
     * 给单个发送者发送带前缀的消息。
     */
    public void send(CommandSender sender, String key) {
        send(sender, key, Collections.emptyMap());
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        String message = get(key, placeholders);
        if (message.isEmpty()) {
            return;
        }
        sender.sendMessage(withPrefix(message));
    }

    /**
     * 全服播报带前缀的消息。
     */
    public void broadcast(String key, Map<String, String> placeholders) {
        String message = get(key, placeholders);
        if (message.isEmpty()) {
            return;
        }
        Bukkit.broadcastMessage(withPrefix(message));
    }

    private String withPrefix(String message) {
        return prefix.isEmpty() ? message : prefix + " " + message;
    }
}
