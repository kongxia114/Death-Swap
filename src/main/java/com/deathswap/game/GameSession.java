package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 一局游戏的运行时数据。
 *
 * <p>当前版本只负责参与者管理、计时与轮次推进；
 * 真正的「位置互换 / 淘汰判定」等玩法逻辑留到后续版本，
 * 扩展点见 {@link #onSwapDue()}。</p>
 */
public final class GameSession {

    private final DeathSwapPlugin plugin;

    /** 有序保存参与者，保证播报名单顺序稳定 */
    private final Set<UUID> participants = new LinkedHashSet<>();

    /** 参与者名字缓存，离线后排名仍能显示 */
    private final Map<UUID, String> names = new LinkedHashMap<>();

    /** 淘汰顺序：先死的在前，用于倒序生成排名 */
    private final List<UUID> eliminated = new ArrayList<>();

    /** 击杀数统计（仅统计参与者之间的击杀） */
    private final Map<UUID, Integer> kills = new LinkedHashMap<>();

    private final long startedAt;
    private long nextSwapAt;
    private int round;

    public GameSession(DeathSwapPlugin plugin, Collection<? extends Player> players) {
        this.plugin = plugin;
        this.startedAt = System.currentTimeMillis();
        for (Player player : players) {
            this.participants.add(player.getUniqueId());
            this.names.put(player.getUniqueId(), player.getName());
        }
        this.nextSwapAt = this.startedAt + plugin.getPluginConfig().getSwapIntervalSeconds() * 1000L;
    }

    public Set<UUID> getParticipants() {
        return Collections.unmodifiableSet(participants);
    }

    public int getParticipantCount() {
        return participants.size();
    }

    public boolean isParticipant(UUID uuid) {
        return participants.contains(uuid);
    }

    public boolean remove(UUID uuid) {
        return participants.remove(uuid);
    }

    /**
     * 复活/重新加入对局（GM 测试用）。
     */
    public void addParticipant(Player player) {
        UUID uuid = player.getUniqueId();
        names.put(uuid, player.getName());
        eliminated.remove(uuid);
        participants.add(uuid);
    }

    /**
     * 记录一次淘汰（死亡或中途退出），按发生顺序追加。
     */
    public void recordElimination(Player player) {
        UUID uuid = player.getUniqueId();
        names.putIfAbsent(uuid, player.getName());
        if (!eliminated.contains(uuid)) {
            eliminated.add(uuid);
        }
    }

    /**
     * 生成最终排名：还在场上的（通常是最后存活的胜者）排最前，
     * 其余按淘汰顺序倒序排列。
     */
    public List<UUID> getRanking() {
        List<UUID> ranking = new ArrayList<>(participants);
        for (int i = eliminated.size() - 1; i >= 0; i--) {
            ranking.add(eliminated.get(i));
        }
        return ranking;
    }

    public String getName(UUID uuid) {
        String name = names.get(uuid);
        return name != null ? name : uuid.toString().substring(0, 8);
    }

    public void addKill(Player killer) {
        UUID uuid = killer.getUniqueId();
        names.putIfAbsent(uuid, killer.getName());
        kills.merge(uuid, 1, Integer::sum);
    }

    public int getKills(UUID uuid) {
        return kills.getOrDefault(uuid, 0);
    }

    /**
     * 击杀榜：按击杀数从高到低，最多 limit 个，只包含有击杀的玩家。
     */
    public List<Map.Entry<UUID, Integer>> getTopKillers(int limit) {
        List<Map.Entry<UUID, Integer>> entries = new ArrayList<>(kills.entrySet());
        entries.sort((left, right) -> Integer.compare(right.getValue(), left.getValue()));
        return new ArrayList<>(entries.subList(0, Math.min(limit, entries.size())));
    }

    public int getRound() {
        return round;
    }

    public long getElapsedSeconds() {
        return (System.currentTimeMillis() - startedAt) / 1000L;
    }

    public long getSecondsUntilSwap() {
        long remaining = (nextSwapAt - System.currentTimeMillis()) / 1000L;
        return Math.max(0, remaining);
    }

    /**
     * 每游戏刻（当前为每秒一次）调用，负责推进轮次。
     */
    public void tick() {
        long now = System.currentTimeMillis();
        if (now < nextSwapAt) {
            return;
        }
        // 用 while 防止服务器卡顿导致漏掉多个轮次；间隔有 10 秒下限，不会死循环
        while (now >= nextSwapAt) {
            round++;
            nextSwapAt += plugin.getPluginConfig().getSwapIntervalSeconds() * 1000L;
            onSwapDue();
        }
    }

    /**
     * 一轮「互换」到点时触发。
     *
     * <p>TODO 玩法扩展点：在这里实现玩家位置的随机交换、
     * 交换前的安全落点检测、交换提示音/粒子效果等。
     * 目前仅记录日志，保证框架可以正常跑通。</p>
     */
    private void onSwapDue() {
        if (plugin.getPluginConfig().isDebug()) {
            plugin.getLogger().info("[调试] 第 " + round + " 轮互换到点，参与者 "
                    + participants.size() + " 人（玩法逻辑待接入）。");
        }
    }
}
