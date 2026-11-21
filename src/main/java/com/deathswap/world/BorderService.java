package com.deathswap.world;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldBorder;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 世界边界控制。
 *
 * <p>等待期间把边界收在出生点附近（默认 10×10），开局后随机放大到
 * 3000~5000 格，让「死亡互换」有足够的地图空间。</p>
 */
public final class BorderService {

    private final DeathSwapPlugin plugin;

    public BorderService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 等待/空闲阶段的边界。
     */
    public void applyWaitingBorder() {
        apply(plugin.getPluginConfig().getWaitingBorderSize());
    }

    /**
     * 开局时随机一个边界大小并应用，返回本次大小。
     */
    public int applyGameBorder() {
        int min = plugin.getPluginConfig().getGameBorderMinSize();
        int max = plugin.getPluginConfig().getGameBorderMaxSize();
        if (max < min) {
            max = min;
        }
        int size = min + ThreadLocalRandom.current().nextInt(max - min + 1);
        apply(size);
        plugin.getLogger().info("本局世界边界: " + size + " x " + size);
        return size;
    }

    private void apply(double size) {
        if (Bukkit.getWorlds().isEmpty()) {
            return;
        }
        for (World world : Bukkit.getWorlds()) {
            WorldBorder border = world.getWorldBorder();
            border.setCenter(world.getSpawnLocation());
            border.setSize(size);
        }
    }
}
