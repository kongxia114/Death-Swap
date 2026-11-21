package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.config.PluginConfig;
import com.deathswap.util.Messages;
import com.deathswap.util.Text;
import com.deathswap.util.Titles;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 游戏流程总控：空闲 → 倒计时 → 进行中 → 结束。
 *
 * <p>所有 Bukkit 调度都在主线程执行，不涉及异步，避免跨线程操作实体。</p>
 */
public final class GameManager {

    private final DeathSwapPlugin plugin;

    private GameState state = GameState.IDLE;
    private GameSession session;

    private BukkitTask countdownTask;
    private BukkitTask tickTask;
    private BukkitTask waitingTask;
    private BukkitTask pvpTask;

    private int countdownLeft;
    private int waitingLeft;
    private long pvpGraceUntil;
    private boolean autoCountdown;
    private boolean shuttingDown;

    /** 本局中已死亡、正在观战的玩家；一局结束后统一恢复 */
    private final Set<UUID> spectators = new HashSet<>();

    public GameManager(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public GameState getState() {
        return state;
    }

    public boolean isIdle() {
        return state == GameState.IDLE;
    }

    public GameSession getSession() {
        return session;
    }

    public int getCountdownLeft() {
        return countdownLeft;
    }

    public boolean isAutoCountdown() {
        return autoCountdown;
    }

    /**
     * 进入「等待玩家」阶段（默认 90 秒）。
     *
     * <p>等待期间在线人数达到 fast-start-players 会立刻转到 15 秒倒计时；
     * 等待时间耗尽则无论是否满 5 人都进入倒计时。</p>
     */
    public boolean beginWaiting(boolean automatic, CommandSender notifier) {
        if (state != GameState.IDLE) {
            return false;
        }
        if (plugin.getRestartService().isScheduled()) {
            if (notifier != null) {
                plugin.getMessages().send(notifier, "game.restarting");
            }
            return false;
        }

        PluginConfig config = plugin.getPluginConfig();
        int online = Bukkit.getOnlinePlayers().size();
        if (online < config.getMinPlayers()) {
            if (notifier != null) {
                plugin.getMessages().send(notifier, "game.not-enough-players", Map.of(
                        "min", String.valueOf(config.getMinPlayers()),
                        "online", String.valueOf(online)));
            }
            return false;
        }

        this.state = GameState.WAITING;
        this.waitingLeft = config.getWaitingSeconds();

        if (waitingLeft <= 0) {
            beginCountdown(automatic, notifier);
            return true;
        }

        this.waitingTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::tickWaiting, 20L, 20L);
        return true;
    }

    private void tickWaiting() {
        if (state != GameState.WAITING) {
            cancelWaitingTask();
            return;
        }

        PluginConfig config = plugin.getPluginConfig();
        int online = Bukkit.getOnlinePlayers().size();
        if (online < config.getMinPlayers()) {
            cancelWaiting(true);
            return;
        }
        if (online >= config.getFastStartPlayers()) {
            beginCountdown(true, null);
            return;
        }

        waitingLeft--;
        if (waitingLeft <= 0) {
            beginCountdown(true, null);
        }
        // 等待期不在聊天栏刷屏，剩余时间由计分板显示
    }

    /**
     * 等待期取消（人数掉到下限以下）。
     */
    public void cancelWaiting(boolean announce) {
        if (state != GameState.WAITING) {
            return;
        }
        cancelWaitingTask();
        this.state = GameState.IDLE;
        this.waitingLeft = 0;
        if (announce) {
            plugin.getMessages().broadcast("game.waiting-cancelled", Collections.emptyMap());
        }
    }

    public int getWaitingLeft() {
        return waitingLeft;
    }

    /**
     * 进入开局倒计时。
     *
     * @param automatic 是否由「在线人数达标」自动触发
     * @param notifier  手动触发时的指令发送者，自动触发传 null
     * @return 是否成功进入倒计时
     */
    public boolean beginCountdown(boolean automatic, CommandSender notifier) {
        if (state != GameState.IDLE && state != GameState.WAITING) {
            return false;
        }
        if (plugin.getRestartService().isScheduled()) {
            if (notifier != null) {
                plugin.getMessages().send(notifier, "game.restarting");
            }
            return false;
        }

        cancelWaitingTask();
        this.waitingLeft = 0;

        PluginConfig config = plugin.getPluginConfig();
        int online = Bukkit.getOnlinePlayers().size();
        if (online < config.getMinPlayers()) {
            if (notifier != null) {
                plugin.getMessages().send(notifier, "game.not-enough-players", Map.of(
                        "min", String.valueOf(config.getMinPlayers()),
                        "online", String.valueOf(online)));
            }
            return false;
        }

        this.state = GameState.COUNTDOWN;
        this.autoCountdown = automatic;
        this.countdownLeft = config.getCountdownSeconds();

        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("players", String.valueOf(online));
        placeholders.put("seconds", String.valueOf(countdownLeft));
        plugin.getMessages().broadcast(
                automatic ? "game.countdown-start-auto" : "game.countdown-start-manual", placeholders);

        if (countdownLeft <= 0) {
            startGame();
            return true;
        }

        this.countdownTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::tickCountdown, 20L, 20L);
        return true;
    }

    private void tickCountdown() {
        if (state != GameState.COUNTDOWN) {
            cancelCountdownTask();
            return;
        }

        PluginConfig config = plugin.getPluginConfig();
        int online = Bukkit.getOnlinePlayers().size();
        if (online < config.getMinPlayers()) {
            cancelCountdown(true);
            return;
        }

        countdownLeft--;

        if (countdownLeft <= 0) {
            startGame();
            return;
        }

        int everySecondBelow = config.getBroadcastEachSecondBelow();
        boolean announceThisSecond = countdownLeft <= everySecondBelow || countdownLeft % 10 == 0;
        if (announceThisSecond) {
            plugin.getMessages().broadcast("game.countdown-tick",
                    Map.of("seconds", String.valueOf(countdownLeft)));
        }
    }

    /**
     * 倒计时取消，回到空闲状态。
     *
     * @param announce 是否向全服播报取消原因
     */
    public void cancelCountdown(boolean announce) {
        if (state != GameState.COUNTDOWN) {
            return;
        }
        cancelCountdownTask();
        plugin.getMusicService().stopAll();
        this.state = GameState.IDLE;
        this.autoCountdown = false;
        this.countdownLeft = 0;
        if (announce) {
            plugin.getMessages().broadcast("game.countdown-cancelled", Collections.emptyMap());
        }
    }

    /**
     * 倒计时结束，收集所有在线玩家正式开局。
     */
    private void startGame() {
        cancelCountdownTask();
        plugin.getMusicService().stopAll();
        this.countdownLeft = 0;
        this.autoCountdown = false;

        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        int min = plugin.getPluginConfig().getMinPlayers();
        if (online.size() < min) {
            this.state = GameState.IDLE;
            plugin.getMessages().broadcast("game.not-enough-players", Map.of(
                    "min", String.valueOf(min),
                    "online", String.valueOf(online.size())));
            return;
        }

        this.session = new GameSession(plugin, online);
        this.state = GameState.RUNNING;
        int borderSize = plugin.getBorderService().applyGameBorder();

        // 开局分散：随机远距离传送并清空状态
        plugin.getSpreadService().spread(online, borderSize);

        plugin.getMessages().broadcast("game.started",
                Map.of("players", String.valueOf(session.getParticipantCount())));

        // 开局标题延后一点再播：避免传送瞬间的客户端状态把标题动画顶掉
        int startTitleDelay = Math.max(0,
                plugin.getConfig().getInt("titles.start.delay-ticks", 10));
        if (startTitleDelay <= 0) {
            for (Player player : online) {
                Titles.send(plugin, player, "titles.start", Map.of());
            }
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player player : online) {
                    if (player.isOnline()) {
                        Titles.send(plugin, player, "titles.start", Map.of());
                    }
                }
            }, startTitleDelay);
        }

        // 开始交换循环，并给开局落地一点保护
        plugin.getSwapService().start();
        plugin.getSwapService().protect(plugin.getPluginConfig().getSwapProtectionSeconds());
        startPvpGrace();

        this.tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickGame, 20L, 20L);

        if (plugin.getPluginConfig().isDebug()) {
            plugin.getLogger().info("游戏开始，参与者 " + session.getParticipantCount() + " 人。");
        }
    }

    /**
     * 开局准备期：这段时间内禁止玩家之间 PvP，时间到自动开启并广播。
     */
    private void startPvpGrace() {
        cancelPvpTask();
        int seconds = plugin.getPluginConfig().getPvpGraceSeconds();
        this.pvpGraceUntil = seconds <= 0 ? 0L : System.currentTimeMillis() + seconds * 1000L;
        if (seconds > 0) {
            this.pvpTask = Bukkit.getScheduler().runTaskLater(plugin,
                    () -> plugin.getMessages().broadcast("game.pvp-enabled", Collections.emptyMap()),
                    seconds * 20L);
        }
    }

    public boolean isPvpGraceActive() {
        return System.currentTimeMillis() < pvpGraceUntil;
    }

    public int getPvpGraceSecondsLeft() {
        long remaining = (pvpGraceUntil - System.currentTimeMillis()) / 1000L;
        return (int) Math.max(0, remaining);
    }

    /**
     * GM 测试：立即结束开局准备期。
     */
    public void endPvpGraceNow() {
        cancelPvpTask();
        this.pvpGraceUntil = 0L;
        plugin.getMessages().broadcast("game.pvp-enabled", Collections.emptyMap());
    }

    /**
     * GM 测试：减少等待期 / 倒计时剩余时间。
     *
     * @return 减少后的剩余秒数；当前不在等待或倒计时阶段返回 -1
     */
    public int shortenPhase(int seconds) {
        if (seconds <= 0) {
            return -1;
        }
        if (state == GameState.WAITING) {
            waitingLeft = Math.max(0, waitingLeft - seconds);
            if (waitingLeft <= 0) {
                beginCountdown(true, null);
            }
            return waitingLeft;
        }
        if (state == GameState.COUNTDOWN) {
            countdownLeft = Math.max(0, countdownLeft - seconds);
            if (countdownLeft <= 0) {
                startGame();
            }
            return countdownLeft;
        }
        return -1;
    }

    /**
     * GM 测试：直接淘汰指定参与者（不经过死亡界面）。
     */
    public boolean eliminateForTest(Player player) {
        if (state != GameState.RUNNING || session == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (!session.isParticipant(uuid)) {
            return false;
        }

        session.remove(uuid);
        session.recordElimination(player);
        plugin.getMessages().broadcast("game.player-dead", Map.of(
                "player", player.getName(),
                "remaining", String.valueOf(session.getParticipantCount())));

        enterSpectator(player);
        plugin.getMessages().send(player, "game.eliminated");
        Titles.send(plugin, player, "titles.eliminated", Collections.emptyMap());

        if (session.getParticipantCount() < 2) {
            endGame("game.ended-too-few", Collections.emptyMap());
        }
        return true;
    }

    /**
     * GM 测试：让观战者复活并重新加入对局。
     */
    public boolean reviveForTest(Player player) {
        if (state != GameState.RUNNING || session == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (!spectators.contains(uuid)) {
            return false;
        }

        spectators.remove(uuid);
        plugin.getSpectatorService().exit(player);
        session.addParticipant(player);

        int border = Bukkit.getWorlds().isEmpty()
                ? plugin.getPluginConfig().getGameBorderMaxSize()
                : (int) Bukkit.getWorlds().get(0).getWorldBorder().getSize();
        plugin.getSpreadService().spread(java.util.List.of(player), border);

        plugin.getMessages().broadcast("game.revived",
                Map.of("player", player.getName()));
        return true;
    }

    private void tickGame() {
        if (state != GameState.RUNNING || session == null) {
            cancelTickTask();
            return;
        }

        session.tick();

        if (session.getParticipantCount() < 2) {
            endGame("game.ended-too-few", Collections.emptyMap());
        }
    }

    /**
     * 玩家退出：同步清理参与者并判断是否还能继续。
     */
    public void handleQuit(Player player) {
        if (spectators.contains(player.getUniqueId())) {
            plugin.getSpectatorService().quit(player);
        }
        this.spectators.remove(player.getUniqueId());

        if (state == GameState.WAITING) {
            if (Bukkit.getOnlinePlayers().size() < plugin.getPluginConfig().getMinPlayers()) {
                cancelWaiting(true);
            }
            return;
        }

        if (state == GameState.COUNTDOWN) {
            // PlayerQuitEvent 触发时该玩家已不在在线列表中，直接取当前在线数即可
            if (Bukkit.getOnlinePlayers().size() < plugin.getPluginConfig().getMinPlayers()) {
                cancelCountdown(true);
            }
            return;
        }

        if (state != GameState.RUNNING || session == null) {
            return;
        }

        UUID uuid = player.getUniqueId();
        if (!session.isParticipant(uuid)) {
            return;
        }

        session.remove(uuid);
        session.recordElimination(player);
        plugin.getMessages().broadcast("game.player-left", Map.of(
                "player", player.getName(),
                "remaining", String.valueOf(session.getParticipantCount())));

        if (session.getParticipantCount() < 2) {
            endGame("game.ended-too-few", Collections.emptyMap());
        }
    }

    /**
     * 玩家死亡：本局参与者死亡即淘汰，移出参与者列表。
     *
     * @return 是否真的被淘汰（只有进行中的参与者才处理）
     */
    public boolean handleDeath(Player player) {
        if (state != GameState.RUNNING || session == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (!session.isParticipant(uuid)) {
            return false;
        }

        Player killer = player.getKiller();
        if (killer != null && !killer.getUniqueId().equals(uuid)
                && session.isParticipant(killer.getUniqueId())) {
            session.addKill(killer);
        }

        session.remove(uuid);
        session.recordElimination(player);
        plugin.getMessages().broadcast("game.player-dead", Map.of(
                "player", player.getName(),
                "remaining", String.valueOf(session.getParticipantCount())));

        if (session.getParticipantCount() < 2) {
            endGame("game.ended-too-few", Collections.emptyMap());
        }
        return true;
    }

    /**
     * 游戏进行中才加入的玩家（或重连的观战者）直接进入观察者，避免干扰对局。
     */
    public void handleJoin(Player player) {
        if (state != GameState.RUNNING || session == null) {
            return;
        }
        if (session.isParticipant(player.getUniqueId())) {
            return;
        }
        enterSpectator(player);
        plugin.getMessages().send(player, "game.spectator-join");
    }

    /**
     * 把玩家切成观察者并记录，一局结束时统一恢复。
     */
    public void enterSpectator(Player player) {
        this.spectators.add(player.getUniqueId());
        plugin.getSpectatorService().enter(player);
    }

    public boolean isSpectator(UUID uuid) {
        return spectators.contains(uuid);
    }

    /**
     * 当前所有观战者（用于对他们隐藏实体）。
     */
    public Set<UUID> getSpectators() {
        return Collections.unmodifiableSet(spectators);
    }

    /**
     * 该玩家是否仍是本局参与者（存活）。
     */
    public boolean isParticipant(UUID uuid) {
        return session != null && session.isParticipant(uuid);
    }

    /**
     * 一局结束/插件卸载时，把观战者恢复成生存模式。
     * 不传送：对局结束后玩家保持原位，等重置地图后再统一恢复。
     */
    private void restoreSpectators() {
        if (spectators.isEmpty()) {
            return;
        }
        for (UUID uuid : new ArrayList<>(spectators)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            plugin.getSpectatorService().exit(player);
        }
        spectators.clear();
    }

    /**
     * 管理员 /ds stop。
     *
     * @return 是否有正在进行的游戏被结束
     */
    public boolean stopByAdmin(String adminName) {
        if (state == GameState.IDLE) {
            return false;
        }
        endGame("game.stopped", Map.of("player", adminName), false);
        return true;
    }

    /**
     * 结束当前一局，回到空闲状态并交由自动开局模块做冷却。
     *
     * @param natural true = 正常结束（会放烟花、进入重启倒计时）
     */
    public void endGame(String messageKey, Map<String, String> placeholders) {
        endGame(messageKey, placeholders, true);
    }

    public void endGame(String messageKey, Map<String, String> placeholders, boolean natural) {
        if (state == GameState.IDLE) {
            return;
        }

        GameSession ending = this.session;

        cancelCountdownTask();
        cancelTickTask();
        cancelPvpTask();
        plugin.getSwapService().stop();
        plugin.getMusicService().stopAll();
        this.pvpGraceUntil = 0L;

        this.session = null;
        this.state = GameState.IDLE;
        this.autoCountdown = false;

        plugin.getMessages().broadcast(messageKey, placeholders);

        restoreSpectators();

        if (ending != null) {
            broadcastRanking(ending);
            broadcastOverstats(ending);
            List<UUID> ranking = ending.getRanking();
            if (!ranking.isEmpty()) {
                Map<String, String> winner = Map.of(
                        "player", ending.getName(ranking.get(0)));
                for (Player player : Bukkit.getOnlinePlayers()) {
                    Titles.send(plugin, player, "titles.victory", winner);
                }
            }
            if (natural) {
                celebrate(ending);
                plugin.getRestartService().schedule();
            }
        }

        if (!shuttingDown) {
            plugin.getAutoStartManager().onGameEnded();
        }
    }

    /**
     * 按「存活到最后 = 第一名」广播排名。
     */
    private void broadcastRanking(GameSession ending) {
        List<UUID> ranking = ending.getRanking();
        if (ranking.isEmpty()) {
            return;
        }

        Messages messages = plugin.getMessages();
        Bukkit.broadcastMessage(messages.get("ranking.header"));
        Bukkit.broadcastMessage(messages.get("ranking.separator"));

        // 只公布前三名
        int shown = Math.min(3, ranking.size());
        for (int index = 0; index < shown; index++) {
            int place = index + 1;
            String key;
            if (place == 1) {
                key = "ranking.first";
            } else if (place == 2) {
                key = "ranking.second";
            } else {
                key = "ranking.third";
            }

            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("rank", String.valueOf(place));
            placeholders.put("player", ending.getName(ranking.get(index)));
            Bukkit.broadcastMessage(messages.get(key, placeholders));
        }

        Bukkit.broadcastMessage(messages.get("ranking.separator"));
    }

    /**
     * 结算统计信息块（移植自 BedwarsScoreBoardAddon 的 overstats 思路）。
     */
    private void broadcastOverstats(GameSession ending) {
        org.bukkit.configuration.file.FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean("overstats.enabled", true)) {
            return;
        }
        List<String> lines = config.getStringList("overstats.message");
        if (lines.isEmpty()) {
            lines = List.of(
                    "&8&m━━━━━━━━━━━━━━━━━━━━━━━━",
                    "",
                    "        &e&l死亡互换",
                    "",
                    "        &f胜者： &6{winner}",
                    "        &f存活： &e{players}",
                    "",
                    "&8&m━━━━━━━━━━━━━━━━━━━━━━━━");
        }
        if (lines.isEmpty()) {
            return;
        }

        List<UUID> ranking = ending.getRanking();
        String winner = ranking.isEmpty() ? "-" : ending.getName(ranking.get(0));
        List<String> aliveNames = new ArrayList<>();
        for (UUID uuid : ending.getParticipants()) {
            aliveNames.add(ending.getName(uuid));
        }
        String survivors = aliveNames.isEmpty() ? winner : String.join("、", aliveNames);

        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("winner", winner);
        placeholders.put("players", survivors);
        placeholders.put("winner_players", survivors);
        placeholders.put("date", new java.text.SimpleDateFormat("MM/dd/yy")
                .format(new java.util.Date()));

        String[] places = {"first", "second", "third"};
        List<Map.Entry<UUID, Integer>> top = ending.getTopKillers(3);
        for (int index = 0; index < places.length; index++) {
            String killer = "-";
            String kills = "0";
            if (index < top.size()) {
                killer = ending.getName(top.get(index).getKey());
                kills = String.valueOf(top.get(index).getValue());
            }
            placeholders.put(places[index] + "_killer", killer);
            placeholders.put(places[index] + "_kills", kills);
        }

        for (String line : lines) {
            if (line == null || line.isEmpty()) {
                Bukkit.broadcastMessage("");
                continue;
            }
            Bukkit.broadcastMessage(Text.color(Text.placeholders(line, placeholders)));
        }
    }

    /**
     * 唯一胜者出现时在附近放烟花。
     */
    private void celebrate(GameSession ending) {
        if (ending.getParticipantCount() != 1) {
            return;
        }
        List<UUID> ranking = ending.getRanking();
        if (ranking.isEmpty()) {
            return;
        }
        Player winner = Bukkit.getPlayer(ranking.get(0));
        if (winner != null && winner.isOnline()) {
            plugin.getCelebration().play(winner);
        }
    }

    /**
     * 插件卸载时静默停止，不广播、不触发冷却。
     */
    public void shutdown() {
        this.shuttingDown = true;
        cancelCountdownTask();
        cancelWaitingTask();
        cancelTickTask();
        cancelPvpTask();
        plugin.getSwapService().stop();
        plugin.getMusicService().stopAll();
        this.pvpGraceUntil = 0L;
        this.session = null;
        this.state = GameState.IDLE;
        this.autoCountdown = false;
        this.countdownLeft = 0;
        restoreSpectators();
    }

    private void cancelCountdownTask() {
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
    }

    private void cancelWaitingTask() {
        if (waitingTask != null) {
            waitingTask.cancel();
            waitingTask = null;
        }
    }

    private void cancelPvpTask() {
        if (pvpTask != null) {
            pvpTask.cancel();
            pvpTask = null;
        }
    }

    private void cancelTickTask() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }
}
