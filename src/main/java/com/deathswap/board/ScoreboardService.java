package com.deathswap.board;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.config.PluginConfig;
import com.deathswap.game.GameManager;
import com.deathswap.game.GameState;
import com.deathswap.game.SwapService;
import com.deathswap.util.Messages;
import com.deathswap.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 侧边栏计分板 + 观战队伍。
 *
 * <p>固定结构（从上到下）：</p>
 *
 * <pre>
 * 死亡互换                    ← 标题（Objective 显示名）
 * -------------               ← 分隔符
 * （空行）
 * 玩家： 3/15
 * （空行）
 * 即将在 15 秒后开始 / 等待中...
 * （空行）
 * -------------               ← 分隔符
 *  mc.minecraft.net           ← 最后一行：服务器域名（config.yml 可配）
 * </pre>
 *
 * <p>所有玩家共用同一块计分板：一是侧边栏内容本来就相同，二是观战者必须通过
 * 队伍（Team）的 {@code COLLISION_RULE = NEVER} 才能关闭玩家之间的碰撞——这个规则
 * 是随计分板同步给客户端的，{@code setCollidable(false)} 对玩家并不生效。</p>
 */
public final class ScoreboardService {

    private static final String OBJECTIVE_NAME = "deathswap";
    private static final String SPECTATOR_TEAM_NAME = "deathswap_spectator";

    /** 空行用不同的颜色代码占位：显示为空，但条目不能重复 */
    private static final String BLANK_ONE = "§0";
    private static final String BLANK_TWO = "§1";
    private static final String BLANK_THREE = "§2";

    private final DeathSwapPlugin plugin;

    private Scoreboard scoreboard;
    private Objective objective;
    private Team spectatorTeam;
    private List<String> lines = List.of();

    private BukkitTask refreshTask;
    private BukkitTask titleTask;
    private int titleIndex;

    public ScoreboardService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        createBoard();
        startTitleAnimation();
        refreshAll();
        // 先立即刷一次，再每秒刷新
        this.refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, 20L);
    }

    /**
     * 标题帧动画：按 config.yml 里的 frames 轮播。
     */
    private void startTitleAnimation() {
        PluginConfig config = plugin.getPluginConfig();
        if (objective == null || !config.isTitleAnimationEnabled()) {
            return;
        }
        List<String> frames = config.getTitleAnimationFrames();
        if (frames.isEmpty()) {
            return;
        }
        this.titleIndex = 0;
        objective.setDisplayName(Text.color(frames.get(0)));
        long interval = config.getTitleAnimationIntervalTicks();
        this.titleTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (objective == null || frames.isEmpty()) {
                return;
            }
            titleIndex = (titleIndex + 1) % frames.size();
            String frame = frames.get(titleIndex);
            objective.setDisplayName(Text.color(frame));
            if (plugin.getPluginConfig().isDebug()) {
                plugin.getLogger().info("计分板标题动画帧: " + frame);
            }
        }, interval, interval);
    }

    private void createBoard() {
        if (Bukkit.getScoreboardManager() == null) {
            return;
        }
        this.scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();

        this.spectatorTeam = scoreboard.registerNewTeam(SPECTATOR_TEAM_NAME);
        this.spectatorTeam.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        this.spectatorTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        this.spectatorTeam.setCanSeeFriendlyInvisibles(false);

        if (plugin.getPluginConfig().isScoreboardEnabled()) {
            this.objective = scoreboard.registerNewObjective(
                    OBJECTIVE_NAME, "dummy", plugin.getMessages().get("scoreboard.title"));
            this.objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        }
    }

    public void stop() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        if (titleTask != null) {
            titleTask.cancel();
            titleTask = null;
        }
        if (scoreboard != null && Bukkit.getScoreboardManager() != null) {
            Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getScoreboard() == scoreboard) {
                    player.setScoreboard(main);
                }
            }
        }
        this.scoreboard = null;
        this.objective = null;
        this.spectatorTeam = null;
        this.lines = List.of();
    }

    /**
     * /ds reload 后重建计分板，让标题、分隔符、格式的改动立即生效。
     */
    public void reload() {
        stop();
        start();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.getGameManager().isSpectator(player.getUniqueId())) {
                markSpectator(player);
            }
        }
    }

    /**
     * 把观战者放进「无碰撞」队伍，所有客户端都会同步到这条规则。
     */
    public void markSpectator(Player player) {
        if (spectatorTeam == null) {
            return;
        }
        if (!spectatorTeam.hasEntry(player.getName())) {
            spectatorTeam.addEntry(player.getName());
        }
    }

    public void unmarkSpectator(Player player) {
        if (spectatorTeam == null) {
            return;
        }
        spectatorTeam.removeEntry(player.getName());
    }

    public void handleJoin(Player player) {
        // 延迟一 tick，等玩家完全进入服务器
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                refreshAll();
            }
        });
    }

    public void handleQuit(Player player) {
        unmarkSpectator(player);
    }

    public void refreshAll() {
        if (scoreboard == null) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getScoreboard() != scoreboard) {
                player.setScoreboard(scoreboard);
            }
        }
        if (objective != null) {
            updateLines(buildLines());
        }
    }

    /**
     * 组装计分板每一行的文本。
     *
     * <p>条目本身就是要显示的文字，所以「分隔符」「空行」这类重复内容
     * 需要加不可见的颜色代码做区分，否则会被计分板合并成同一行。</p>
     */
    private List<String> buildLines() {
        Messages messages = plugin.getMessages();
        PluginConfig config = plugin.getPluginConfig();

        int online = Bukkit.getOnlinePlayers().size();
        List<String> template = config.getScoreboardLines();
        if (!template.isEmpty()) {
            return buildTemplateLines(template, online);
        }

        String separator = messages.get("scoreboard.separator");

        List<String> lines = new ArrayList<>(8);
        lines.add(separator);
        lines.add(BLANK_ONE);
        lines.add(messages.get("scoreboard.player", Map.of(
                "current", String.valueOf(online),
                "max", String.valueOf(config.getScoreboardMaxPlayers()))));
        lines.add(messages.get("scoreboard.alive", Map.of(
                "alive", String.valueOf(
                        plugin.getGameManager().getSession() == null
                                ? 0 : plugin.getGameManager().getSession().getParticipantCount()))));
        lines.add(BLANK_TWO);
        lines.add(messages.get("scoreboard.swap-count", Map.of(
                "count", String.valueOf(plugin.getSwapService().getSwapCount()))));
        String grace = graceLine();
        if (!grace.isEmpty()) {
            lines.add(grace);
        }
        lines.add(statusLine(online));
        lines.add(BLANK_THREE);
        lines.add(separator + "§r");
        // 最后一行：服务器域名（黄色、带一个前导空格，居中观感）
        lines.add(messages.get("scoreboard.server", Map.of(
                "domain", config.getServerDomain())));
        return lines;
    }

    /**
     * 模板模式：按 config.yml 的 scoreboard.lines 逐行渲染，支持变量。
     */
    private List<String> buildTemplateLines(List<String> template, int online) {
        PluginConfig config = plugin.getPluginConfig();
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("date", new SimpleDateFormat("MM/dd/yy").format(new Date()));
        placeholders.put("players", String.valueOf(online));
        placeholders.put("max", String.valueOf(config.getScoreboardMaxPlayers()));
        GameManager game = plugin.getGameManager();
        placeholders.put("alive", String.valueOf(
                game.getState() == GameState.RUNNING && game.getSession() != null
                        ? game.getSession().getParticipantCount() : 0));
        placeholders.put("swap_count", String.valueOf(plugin.getSwapService().getSwapCount()));
        placeholders.put("status", statusLine(online));
        placeholders.put("pvp_grace", graceLine());
        placeholders.put("domain", config.getServerDomain());
        placeholders.put("mode", "死亡互换");
        placeholders.put("world", Bukkit.getWorlds().isEmpty()
                ? "-" : Bukkit.getWorlds().get(0).getName());
        placeholders.put("version", plugin.getDescription().getVersion());

        List<String> result = new ArrayList<>(template.size());
        int blankIndex = 0;
        for (String raw : template) {
            String line = raw == null ? "" : raw;
            if (line.trim().isEmpty()) {
                result.add(blankEntry(blankIndex++, result));
                continue;
            }
            String unique = Text.color(Text.placeholders(line, placeholders));
            if (unique.isEmpty()) {
                // 变量渲染为空（例如不在准备期时的 {pvp_grace}）就整行跳过
                continue;
            }
            while (result.contains(unique)) {
                unique += "§r";
            }
            result.add(unique);
        }
        return result;
    }

    /**
     * 空行用不可见颜色代码占位，且保证不重复。
     */
    private String blankEntry(int index, List<String> existing) {
        String entry = "§" + Integer.toHexString(index % 16);
        while (existing.contains(entry)) {
            entry += "§r";
        }
        return entry;
    }

    private void updateLines(List<String> newLines) {        if (newLines.equals(lines)) {
            return;
        }
        for (String old : lines) {
            if (!newLines.contains(old)) {
                scoreboard.resetScores(old);
            }
        }
        int score = newLines.size();
        for (String entry : newLines) {
            Score line = objective.getScore(entry);
            line.setScore(score--);
        }
        this.lines = new ArrayList<>(newLines);
    }

    /**
     * 开局 PVP 保护倒计时行；不在保护期时返回空串（模板里整行跳过）。
     */
    private String graceLine() {
        GameManager game = plugin.getGameManager();
        if (game.getState() != GameState.RUNNING || !game.isPvpGraceActive()) {
            return "";
        }
        return plugin.getMessages().get("scoreboard.pvp-grace",
                Map.of("seconds", String.valueOf(game.getPvpGraceSecondsLeft())));
    }

    /**
     * 状态行：进行中的交换倒计时 / 等待中 / 开局倒计时。
     */
    private String statusLine(int online) {
        Messages messages = plugin.getMessages();
        GameManager game = plugin.getGameManager();
        GameState state = game.getState();

        if (state == GameState.RUNNING) {
            SwapService swap = plugin.getSwapService();
            Map<String, String> placeholders = Map.of("seconds", String.valueOf(swap.getRemaining()));
            return messages.get(swap.isWarning()
                    ? "scoreboard.swap-warning" : "scoreboard.swap-timer", placeholders);
        }
        if (state == GameState.WAITING) {
            return messages.get("scoreboard.waiting-timer",
                    Map.of("seconds", String.valueOf(game.getWaitingLeft())));
        }
        if (state == GameState.COUNTDOWN) {
            return starting(game.getCountdownLeft());
        }

        int min = plugin.getPluginConfig().getMinPlayers();
        if (online >= min) {
            long cooldown = plugin.getAutoStartManager().getSecondsUntilNextAutoStart();
            if (cooldown > 0) {
                return starting(cooldown);
            }
        }
        return messages.get("scoreboard.waiting");
    }

    private String starting(long seconds) {
        return plugin.getMessages().get("scoreboard.starting",
                Map.of("seconds", String.valueOf(seconds)));
    }
}
