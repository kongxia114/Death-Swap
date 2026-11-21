package com.deathswap.listener;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.game.GameManager;
import com.deathswap.game.GameState;
import com.deathswap.util.Titles;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 对局规则监听：死亡淘汰、观察者模式、开局前保护方块。
 */
public final class GameplayListener implements Listener {

    /** 同一个人连续挖方块时，提示消息的最小间隔 */
    private static final long MESSAGE_COOLDOWN_MS = 2000L;

    private final DeathSwapPlugin plugin;
    private final Map<UUID, Long> lastProtectMessage = new HashMap<>();
    private final Map<UUID, Long> lastPvpMessage = new HashMap<>();

    public GameplayListener(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 死亡：本局参与者被淘汰，自动复活并切成观察者。
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        GameManager game = plugin.getGameManager();

        if (!game.handleDeath(player)) {
            return;
        }

        // 死亡瞬间不能直接改模式：等两 tick 让它先完成死亡/复活流程
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (player.isDead()) {
                player.spigot().respawn();
            }
            // 如果这一死直接把对局打完了，就不再切成观察者
            if (game.getState() == GameState.RUNNING) {
                game.enterSpectator(player);
                plugin.getMessages().send(player, "game.eliminated");
                Titles.send(plugin, player, "titles.eliminated", java.util.Map.of());
            }
        }, 2L);
    }

    /**
     * 兜底：任何情况下观战者复活后都保持观察者模式。
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (plugin.getGameManager().isSpectator(event.getPlayer().getUniqueId())) {
            plugin.getSpectatorService().enter(event.getPlayer());
        }
    }

    /**
     * 开局前（空闲 / 倒计时阶段）禁止破坏方块。
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!plugin.getPluginConfig().isBlockBreakProtected()) {
            return;
        }
        if (plugin.getGameManager().getState() == GameState.RUNNING) {
            return;
        }

        event.setCancelled(true);

        long now = System.currentTimeMillis();
        UUID uuid = event.getPlayer().getUniqueId();
        Long last = lastProtectMessage.get(uuid);
        if (last == null || now - last >= MESSAGE_COOLDOWN_MS) {
            lastProtectMessage.put(uuid, now);
            plugin.getMessages().send(event.getPlayer(), "game.protect-break");
        }
    }

    /**
     * 交换后的短暂保护：自己不受伤，也不能打人。
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProtectedDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player victim
                && plugin.getSwapService().isProtected(victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProtectedAttack(EntityDamageByEntityEvent event) {
        Player attacker = resolveAttacker(event.getDamager());
        if (attacker != null && plugin.getSwapService().isProtected(attacker.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /**
     * 开局前禁止 PvP：近战与玩家射出的投掷物都拦截。
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPvpDamage(EntityDamageByEntityEvent event) {
        if (!plugin.getPluginConfig().isPvpProtected()) {
            return;
        }
        GameManager game = plugin.getGameManager();
        boolean running = game.getState() == GameState.RUNNING;
        boolean grace = game.isPvpGraceActive();
        if (running && !grace) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        Player attacker = resolveAttacker(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }

        event.setCancelled(true);

        long now = System.currentTimeMillis();
        UUID uuid = attacker.getUniqueId();
        Long last = lastPvpMessage.get(uuid);
        if (last == null || now - last >= MESSAGE_COOLDOWN_MS) {
            lastPvpMessage.put(uuid, now);
            plugin.getMessages().send(attacker,
                    running ? "game.protect-pvp-grace" : "game.protect-pvp");
        }
    }

    /**
     * 把「玩家本人」或「玩家射出的投掷物」统一解析成攻击者。
     */
    private Player resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }
}
