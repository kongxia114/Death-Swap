package com.deathswap.util;

import org.bukkit.ChatColor;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文本工具：颜色代码转换与占位符替换。
 *
 * <p>只使用 Bukkit 的 {@link ChatColor}，不依赖 Adventure，
 * 因此同一份代码在 Spigot 与 Paper 上都能正常显示颜色。</p>
 */
public final class Text {

    /** 十六进制颜色：&#RRGGBB */
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9A-Fa-f]{6})");

    /** 占位符：{key} */
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-zA-Z0-9_]+)}");

    private Text() {
    }

    /**
     * 把 & 颜色代码、&#RRGGBB 十六进制颜色转换为 Minecraft 的颜色字符。
     */
    public static String color(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return ChatColor.translateAlternateColorCodes('&', translateHex(text));
    }

    /**
     * 把 &#RRGGBB 转换为 §x§R§R§G§G§B§B（1.16+ 原版格式）。
     */
    private static String translateHex(String text) {
        Matcher matcher = HEX_PATTERN.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuilder builder = new StringBuilder();
        do {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(builder, Matcher.quoteReplacement(replacement.toString()));
        } while (matcher.find());
        matcher.appendTail(builder);
        return builder.toString();
    }

    /**
     * 替换 {key} 形式的占位符，未提供的占位符保持原样。
     */
    public static String placeholders(String text, Map<String, String> placeholders) {
        if (text == null || text.isEmpty() || placeholders == null || placeholders.isEmpty()) {
            return text == null ? "" : text;
        }
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(text);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = placeholders.get(key);
            if (value == null) {
                matcher.appendReplacement(builder, Matcher.quoteReplacement(matcher.group()));
            } else {
                matcher.appendReplacement(builder, Matcher.quoteReplacement(value));
            }
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    /**
     * 把秒数格式化为「1分30秒」或「45秒」。
     */
    public static String duration(long seconds) {
        if (seconds <= 0) {
            return "0秒";
        }
        long minutes = seconds / 60;
        long rest = seconds % 60;
        if (minutes <= 0) {
            return rest + "秒";
        }
        if (rest == 0) {
            return minutes + "分";
        }
        return minutes + "分" + rest + "秒";
    }
}
