package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 自动开局：在线人数达到配置要求时自动开始一局。
 *
 * <p>当前需求：3 人进入 90 秒等待期，满 5 人立刻进入 15 秒倒计时；
 * 等待期结束或倒计时结束都会开局，人数掉到下限以下会自动取消。</p>
 */
public final class AutoStartManager {

    private final DeathSwapPlugin plugin;
    private final GameManager game;

    /** 上一局结束后的自动开局冷却截止时间（毫秒时间戳） */
    private long nextAutoStartAt;

    /** 冷却结束后用于重新评估人数的延迟任务 */
    private BukkitTask recheckTask;

    public AutoStartManager(DeathSwapPlugin plugin, GameManager game) {
        this.plugin = plugin;
        this.game = game;
    }

    /**
     * 重新评估是否满足自动开局条件，可安全地重复调用。
     */
    public void evaluate() {
        PluginConfig config = plugin.getPluginConfig();
        if (!config.isAutoStartEnabled()) {
            return;
        }
        if (plugin.getRestartService().isScheduled()) {
            return;
        }

        int online = Bukkit.getOnlinePlayers().size();

        // 等待期人数涨到 fast-start，立刻转到 15 秒倒计时
        if (game.getState() == GameState.WAITING) {
            if (online >= config.getFastStartPlayers()) {
                game.beginCountdown(true, null);
            }
            return;
        }

        if (!game.isIdle()) {
            return;
        }
        if (System.currentTimeMillis() < nextAutoStartAt) {
            return;
        }
        if (online < config.getMinPlayers()) {
            return;
        }

        boolean started = online >= config.getFastStartPlayers()
                ? game.beginCountdown(true, null)
                : game.beginWaiting(true, null);
        if (started && config.isDebug()) {
            plugin.getLogger().info("在线人数 " + online + " 人，已自动进入"
                    + (online >= config.getFastStartPlayers() ? "开局倒计时。" : "等待阶段。"));
        }
    }

    /**
     * 一局结束后调用：开始冷却，并在冷却结束时自动重新评估。
     */
    public void onGameEnded() {
        if (plugin.getRestartService().isScheduled()) {
            // 服务器马上要重启了，不必再安排下一局冷却
            return;
        }
        long cooldown = plugin.getPluginConfig().getCooldownSeconds();
        this.nextAutoStartAt = System.currentTimeMillis() + cooldown * 1000L;

        cancelRecheckTask();

        if (cooldown <= 0) {
            evaluate();
            return;
        }

        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("seconds", String.valueOf(cooldown));
        plugin.getMessages().broadcast("game.cooldown", placeholders);

        this.recheckTask = Bukkit.getScheduler().runTaskLater(
                plugin, this::evaluate, cooldown * 20L);
    }

    /**
     * 距离下一局可自动开局还剩多少秒，0 表示无冷却。
     */
    public long getSecondsUntilNextAutoStart() {
        long remaining = (nextAutoStartAt - System.currentTimeMillis()) / 1000L;
        return Math.max(0, remaining);
    }

    public void shutdown() {
        cancelRecheckTask();
        this.nextAutoStartAt = 0;
    }

    private void cancelRecheckTask() {
        if (recheckTask != null) {
            recheckTask.cancel();
            recheckTask = null;
        }
    }
}
