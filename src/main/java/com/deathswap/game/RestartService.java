package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;

/**
 * 对局结束后的重启倒计时。
 *
 * <p>默认直接关闭服务器，由面板 / 启动脚本负责重新拉起（顺带重置地图）；
 * 也可以在 config.yml 里配置一条控制台指令（例如 Spigot 的 {@code restart}），
 * 由服务端自己的 restart-script 完成重启。</p>
 */
public final class RestartService {

    private final DeathSwapPlugin plugin;

    private BukkitTask task;
    private int secondsLeft;
    private boolean scheduled;

    public RestartService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isScheduled() {
        return scheduled;
    }

    /**
     * 重启倒计时剩余秒数，未在倒计时返回 0（给占位符/接口用）。
     */
    public int getSecondsLeft() {
        return scheduled ? Math.max(0, secondsLeft) : 0;
    }

    /**
     * 开始重启倒计时；重复调用会重置计时。
     */
    public void schedule() {
        if (!plugin.getPluginConfig().isRestartEnabled()) {
            return;
        }
        cancel();

        int seconds = Math.max(0, plugin.getPluginConfig().getRestartCountdownSeconds());
        if (seconds == 0) {
            restartNow();
            return;
        }

        this.scheduled = true;
        this.secondsLeft = seconds;
        broadcastCountdown();

        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        secondsLeft--;
        if (secondsLeft <= 0) {
            restartNow();
            return;
        }
        if (secondsLeft <= 5 || secondsLeft % 5 == 0) {
            broadcastCountdown();
        }
    }

    private void broadcastCountdown() {
        // 这一行是「[服务器] ...」格式，刻意不加插件前缀
        Bukkit.broadcastMessage(plugin.getMessages().get("restart.message",
                Map.of("seconds", String.valueOf(secondsLeft))));
    }

    private void restartNow() {
        cancelTask();

        String command = plugin.getPluginConfig().getRestartCommand();
        plugin.getLogger().info("对局结束，准备重启服务器…");

        if (command != null && !command.isBlank()) {
            plugin.getLogger().info("执行重启指令: " + command);
            this.scheduled = false;
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                return;
            }
            plugin.getLogger().warning("重启指令 '" + command + "' 执行失败，改为直接关闭服务器。");
        }

        this.scheduled = false;
        Bukkit.shutdown();
    }

    public void shutdown() {
        cancel();
    }

    public void cancel() {
        cancelTask();
        this.scheduled = false;
        this.secondsLeft = 0;
    }

    private void cancelTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
