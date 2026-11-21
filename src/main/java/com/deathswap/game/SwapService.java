package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.config.PluginConfig;
import com.deathswap.game.GameSession;
import com.deathswap.util.Messages;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 交换循环：建造期计时 → 警告 → 洗牌交换 → 短暂保护。
 */
public final class SwapService {

    private final DeathSwapPlugin plugin;

    private BukkitTask task;
    private int remaining;
    private int swapCount;
    private boolean warning;
    private long protectionUntil;

    public SwapService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        this.swapCount = 0;
        this.remaining = pickInterval();
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        this.remaining = 0;
        this.swapCount = 0;
        this.warning = false;
        this.protectionUntil = 0;
    }

    /**
     * 本局已经完成的交换次数。
     */
    public int getSwapCount() {
        return swapCount;
    }

    public int getRemaining() {
        return Math.max(0, remaining);
    }

    /**
     * GM 测试：减少距离下次交换的秒数。
     *
     * @return 减少后的剩余秒数；交换循环未运行返回 -1
     */
    public int shortenRemaining(int seconds) {
        if (task == null) {
            return -1;
        }
        this.remaining = Math.max(1, remaining - Math.max(0, seconds));
        return this.remaining;
    }

    public boolean isWarning() {
        return warning;
    }

    public boolean isProtected(UUID uuid) {
        return System.currentTimeMillis() < protectionUntil;
    }

    public void protect(int seconds) {
        if (seconds <= 0) {
            return;
        }
        this.protectionUntil = System.currentTimeMillis() + seconds * 1000L;
    }

    private int pickInterval() {
        PluginConfig config = plugin.getPluginConfig();
        int base;
        if (config.isSwapIntervalRandom()) {
            int min = config.getSwapIntervalMinSeconds();
            int max = config.getSwapIntervalMaxSeconds();
            base = min + ThreadLocalRandom.current().nextInt(max - min + 1);
        } else {
            base = config.getSwapIntervalSeconds();
        }

        // 交换次数越多，间隔一点点收紧
        if (!config.isSwapIntervalDecayEnabled()) {
            return Math.max(10, base);
        }
        base -= swapCount * config.getSwapIntervalDecayStepSeconds();
        return Math.max(Math.max(10, config.getSwapIntervalFloorSeconds()), base);
    }

    /**
     * GM 测试：立即执行一次交换。
     */
    public boolean forceSwap() {
        if (plugin.getGameManager().getState() != GameState.RUNNING) {
            return false;
        }
        executeSwap();
        return true;
    }

    private void tick() {
        if (plugin.getGameManager().getState() != GameState.RUNNING) {
            stop();
            return;
        }
        if (remaining <= 0) {
            return;
        }

        remaining--;
        int warnSeconds = plugin.getPluginConfig().getSwapWarningSeconds();
        if (!warning && warnSeconds > 0 && remaining <= warnSeconds) {
            warning = true;
            plugin.getMessages().broadcast("game.swap-warning", Map.of());
            playSound("entity.experience_orb.pickup");
        }

        // 交换前最后几秒播放音乐（原速），最后一个音符正好落在交换瞬间
        int musicStart = Math.max(plugin.getPluginConfig().getMusicLeadSeconds(),
                plugin.getMusicService().getStartSeconds());
        if (remaining == musicStart) {
            plugin.getMusicService().playAll();
        }

        if (warning && remaining > 0) {
            String text = plugin.getMessages().get("game.swap-actionbar",
                    Map.of("seconds", String.valueOf(remaining)));
            for (Player player : Bukkit.getOnlinePlayers()) {
                actionBar(player, text);
            }
            playSound("entity.note.pling");
        }

        if (remaining <= 0) {
            executeSwap();
        }
    }

    private void executeSwap() {
        warning = false;
        GameSession session = plugin.getGameManager().getSession();
        if (session != null) {
            List<Player> alive = new ArrayList<>();
            for (UUID uuid : session.getParticipants()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()
                        && !plugin.getGameManager().isSpectator(uuid)) {
                    alive.add(player);
                }
            }

            if (alive.size() >= 2) {
                Map<UUID, Location> spots = new LinkedHashMap<>();
                for (Player player : alive) {
                    spots.put(player.getUniqueId(), player.getLocation().clone());
                }

                // 均匀随机的错位排列：洗牌后如果还有人被分回自己的位置就重洗，
                // 直到没有任何人留在原地。3 人时是两种随机循环之一，4 人以上还会出现两两互换。
                List<Player> players = new ArrayList<>(alive);
                Collections.shuffle(players);

                List<Location> destinations = new ArrayList<>(players.size());
                for (Player player : players) {
                    destinations.add(spots.get(player.getUniqueId()));
                }

                int attempts = 0;
                while (hasSelfAssignment(players, destinations, spots) && attempts < 200) {
                    Collections.shuffle(destinations);
                    attempts++;
                }
                if (hasSelfAssignment(players, destinations, spots)) {
                    // 极端情况下兜底：环形移动一位，保证没人留在原地
                    Collections.rotate(destinations, 1);
                }

                // 先加载所有目的地区块，再统一传送，避免链式传送与掉入未加载区块
                for (Location location : destinations) {
                    location.getWorld().getChunkAt(location.getBlockX() >> 4,
                            location.getBlockZ() >> 4);
                }

                for (int index = 0; index < players.size(); index++) {
                    Player player = players.get(index);
                    player.teleport(destinations.get(index));
                    player.setFallDistance(0.0F);
                }

                plugin.getMessages().broadcast("game.swapped", Map.of());
                playSound("entity.enderman.teleport");
                protect(plugin.getPluginConfig().getSwapProtectionSeconds());
                swapCount++;
            }
        }

        remaining = pickInterval();
    }

    /**
     * 是否有人被分配回了自己的原位置。
     */
    private boolean hasSelfAssignment(List<Player> players, List<Location> destinations,
                                      Map<UUID, Location> spots) {
        for (int index = 0; index < players.size(); index++) {
            Location own = spots.get(players.get(index).getUniqueId());
            if (destinations.get(index) == own) {
                return true;
            }
        }
        return false;
    }

    private void actionBar(Player player, String text) {
        try {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(text));
        } catch (Throwable ignored) {
            // 某些服务端版本可能移除了旧的动作栏接口，忽略即可（计分板仍会显示倒计时）
        }
    }

    private void playSound(String sound) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                player.playSound(player.getLocation(), sound, 1.0F, 1.0F);
            } catch (Throwable ignored) {
                // 声音名称不存在时忽略
            }
        }
    }
}
