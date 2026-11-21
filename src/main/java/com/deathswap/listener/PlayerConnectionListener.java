package com.deathswap.listener;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * 玩家进出监听：驱动「在线人数 → 自动开局」的评估。
 */
public final class PlayerConnectionListener implements Listener {

    private final DeathSwapPlugin plugin;

    public PlayerConnectionListener(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.getScoreboardService().handleJoin(event.getPlayer());
        // 延迟一 tick，确保 Bukkit.getOnlinePlayers() 已经包含刚加入的玩家
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            plugin.getGameManager().handleJoin(event.getPlayer());
            plugin.getSpectatorService().hideAllSpectatorsFrom(event.getPlayer());
            plugin.getAutoStartManager().evaluate();
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getScoreboardService().handleQuit(event.getPlayer());
        plugin.getGameManager().handleQuit(event.getPlayer());
        plugin.getAutoStartManager().evaluate();
    }
}
