package com.deathswap.util;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

/**
 * 屏幕中央标题（开始 / 胜利 / 淘汰），配置在 config.yml 的 titles 段。
 *
 * <p>{@code title} 既可以写单个字符串，也可以写成帧列表做动画；
 * 帧列表会按 {@code interval-ticks}（兼容 {@code interval}）逐帧发送。</p>
 */
public final class Titles {

    private Titles() {
    }

    /** YML 缺失时的默认开局帧（与 config.yml 当前值一致） */
    private static final List<String> DEFAULT_START_FRAMES = List.of(
            "&c&l游        戏        开        始",
            "&c&l游       戏       开       始",
            "&c&l游      戏      开      始",
            "&c&l游     戏     开     始",
            "&c&l游    戏    开    始",
            "&c&l游   戏   开   始",
            "&c&l游  戏  开  始",
            "&c&l游 戏 开 始",
            "&c&l游戏开始");

    private static int defaultFadeIn(String path) {
        return "titles.eliminated".equals(path) ? 5 : 10;
    }

    private static int defaultStay(String path) {
        return switch (path) {
            case "titles.start" -> 60;
            case "titles.victory" -> 70;
            default -> 50;
        };
    }

    private static int defaultFadeOut(String path) {
        return "titles.victory".equals(path) ? 20 : 10;
    }

    private static String defaultTitle(String path) {
        return switch (path) {
            case "titles.victory" -> "&6&l胜利";
            case "titles.eliminated" -> "&c&l你被淘汰了";
            default -> "";
        };
    }

    private static String defaultSubtitle(String path) {
        return switch (path) {
            case "titles.start" -> "&f游戏开始，收集资源并布置陷阱！";
            case "titles.victory" -> "&e{player} &f获得了本局胜利！";
            case "titles.eliminated" -> "&7已进入观战模式";
            default -> "";
        };
    }

    public static void send(DeathSwapPlugin plugin, Player player, String path,
                            Map<String, String> placeholders) {
        FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean(path + ".enabled", true)) {
            return;
        }

        String subtitle = Text.color(Text.placeholders(
                config.getString(path + ".subtitle", defaultSubtitle(path)), placeholders));
        int fadeIn = Math.max(0, config.getInt(path + ".fade-in", defaultFadeIn(path)));
        int stay = Math.max(1, config.getInt(path + ".stay", defaultStay(path)));
        int fadeOut = Math.max(0, config.getInt(path + ".fade-out", defaultFadeOut(path)));

        List<String> frames = config.getStringList(path + ".title");
        if (frames.isEmpty() && "titles.start".equals(path)) {
            frames = DEFAULT_START_FRAMES;
        }
        if (!frames.isEmpty()) {
            playFrames(plugin, player, config, path, frames, subtitle, placeholders,
                    fadeIn, stay, fadeOut);
            return;
        }

        String title = Text.color(Text.placeholders(
                config.getString(path + ".title", defaultTitle(path)), placeholders));
        player.sendTitle(title, subtitle, fadeIn, stay, fadeOut);
    }

    /**
     * 逐帧播放标题；最后一帧使用配置的 fade-in / stay / fade-out 停留。
     */
    private static void playFrames(DeathSwapPlugin plugin, Player player,
                                   FileConfiguration config, String path,
                                   List<String> frames, String subtitle,
                                   Map<String, String> placeholders,
                                   int fadeIn, int stay, int fadeOut) {
        int interval = Math.max(1, config.getInt(path + ".interval-ticks",
                config.getInt(path + ".interval", 4)));
        int last = frames.size() - 1;

        for (int index = 0; index <= last; index++) {
            final int frameIndex = index;
            long delay = (long) index * interval;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                String frame = Text.color(Text.placeholders(
                        frames.get(frameIndex), placeholders));
                if (frameIndex == last) {
                    player.sendTitle(frame, subtitle, fadeIn, stay, fadeOut);
                } else {
                    // 中间帧多停留一会儿，和下一帧重叠，避免客户端出现「闪一下」的空档
                    player.sendTitle(frame, subtitle, 0, interval + 20, 0);
                }
            }, delay);
        }
    }
}
