package com.deathswap.hook;

import com.deathswap.DeathSwapPlugin;
import me.neznamy.tab.api.TabPlayer;
import me.neznamy.tab.api.integration.VanishIntegration;

/**
 * TAB 插件兼容：把观战者标记为「已消失」，让 TAB 在其它玩家的 TAB 列表里隐藏他们。
 * 只影响 TAB 列表，不影响世界内实体可见性（观战者仍然能正常观看存活玩家）。
 */
public final class TabVanishHook extends VanishIntegration {

    private static TabVanishHook instance;

    private final DeathSwapPlugin plugin;

    private TabVanishHook(DeathSwapPlugin plugin) {
        super("DeathSwap");
        this.plugin = plugin;
    }

    public static TabVanishHook register(DeathSwapPlugin plugin) {
        if (instance != null) {
            return instance;
        }
        instance = new TabVanishHook(plugin);
        VanishIntegration.registerHandler(instance);
        return instance;
    }

    public static void unregisterHook() {
        if (instance != null) {
            VanishIntegration.unregisterHandler(instance);
            instance = null;
        }
    }

    @Override
    public boolean canSee(TabPlayer viewer, TabPlayer target) {
        if (viewer == null || target == null) {
            return true;
        }
        // 观战者自己仍然能看到自己
        if (viewer.getUniqueId().equals(target.getUniqueId())) {
            return true;
        }
        // 存活玩家看不到观战者
        return !plugin.getGameManager().isSpectator(target.getUniqueId());
    }

    @Override
    public boolean isVanished(TabPlayer player) {
        return player != null && plugin.getGameManager().isSpectator(player.getUniqueId());
    }
}
