package com.deathswap.config;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/**
 * 强类型的配置读取器。
 *
 * <p>所有数值都会做下限保护，避免服主填 0 或负数导致计时器死循环。</p>
 */
public final class PluginConfig {

    private final DeathSwapPlugin plugin;

    private boolean autoStartEnabled;
    private int minPlayers;
    private int fastStartPlayers;
    private int waitingSeconds;
    private int countdownSeconds;
    private int cooldownSeconds;
    private int swapIntervalSeconds;
    private boolean swapIntervalRandom;
    private int swapIntervalMinSeconds;
    private int swapIntervalMaxSeconds;
    private boolean swapIntervalDecayEnabled;
    private int swapIntervalDecayStepSeconds;
    private int swapIntervalFloorSeconds;
    private int swapWarningSeconds;
    private int swapProtectionSeconds;
    private int pvpGraceSeconds;
    private int spreadMinRadius;
    private int spreadMaxRadius;
    private boolean fixWeather;
    private boolean musicEnabled;
    private double musicVolume;
    private int musicLeadSeconds;
    private int broadcastEachSecondBelow;
    private boolean scoreboardEnabled;
    private int scoreboardMaxPlayers;
    private boolean titleAnimationEnabled;
    private int titleAnimationIntervalTicks;
    private List<String> titleAnimationFrames;
    private List<String> scoreboardLines;
    private String serverDomain;
    private int waitingBorderSize;
    private int gameBorderMinSize;
    private int gameBorderMaxSize;
    private boolean blockBreakProtected;
    private boolean pvpProtected;
    private int fireworkCount;
    private boolean restartEnabled;
    private int restartCountdownSeconds;
    private String restartCommand;
    private boolean bungeeEnabled;
    private String bungeeStatusChannel;
    private String bungeeProxyChannel;
    private String bungeeReplyServer;
    private boolean spectatorItems;
    private int teleporterSlot;
    private String teleporterName;
    private List<String> teleporterLore;
    private int lobbySlot;
    private String lobbyMaterial;
    private String lobbyName;
    private List<String> lobbyLore;
    private String lobbyServer;
    private String lobbyCommand;
    private boolean debug;

    /** 这些列表在 YML 缺失时作为默认值，保证删掉配置文件也保持当前表现 */
    private static final List<String> DEFAULT_TITLE_FRAMES = List.of(
            "&e&l死亡互换",
            "&6&l死亡互换",
            "&e&l死&6&l亡互换",
            "&6&l死&e&l亡互换",
            "&e&l死亡&6&l互换",
            "&6&l死亡&e&l互换",
            "&e&l死亡互&6&l换",
            "&6&l死亡互&e&l换");

    private static final List<String> DEFAULT_SCOREBOARD_LINES = List.of(
            "&8&m----------------------",
            "&7{date}",
            "",
            "&f在线玩家： &a{players}&7/&a{max}",
            "&f存活玩家： &e{alive}",
            "&f地图： &a{world}",
            "",
            "&f交换次数： &e{swap_count}",
            "{pvp_grace}",
            "{status}",
            "",
            "&8&m----------------------",
            "&e {domain}");

    private static final List<String> DEFAULT_TELEPORTER_LORE = List.of(
            "&7右键打开存活玩家列表",
            "&7选择一名玩家传送观战");

    private static final List<String> DEFAULT_LOBBY_LORE = List.of(
            "&7右键返回上一级服务器");

    public PluginConfig(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        FileConfiguration config = plugin.getConfig();

        this.autoStartEnabled = config.getBoolean("auto-start.enabled", true);
        this.minPlayers = Math.max(2, config.getInt("auto-start.min-players", 3));
        this.fastStartPlayers = Math.max(this.minPlayers,
                config.getInt("auto-start.fast-start-players", 5));
        this.waitingSeconds = Math.max(0, config.getInt("auto-start.waiting-seconds", 90));
        this.countdownSeconds = Math.max(0, config.getInt("auto-start.countdown-seconds", 15));
        this.cooldownSeconds = Math.max(0, config.getInt("auto-start.cooldown-seconds", 60));
        this.swapIntervalSeconds = Math.max(10, config.getInt("game.swap-interval-seconds", 300));
        this.swapIntervalRandom = config.getBoolean("game.swap-interval-random", false);
        this.swapIntervalMinSeconds = Math.max(10, config.getInt("game.swap-interval-min-seconds", 240));
        this.swapIntervalMaxSeconds = Math.max(this.swapIntervalMinSeconds,
                config.getInt("game.swap-interval-max-seconds", 300));
        this.swapIntervalDecayEnabled = config.getBoolean("game.interval-decay.enabled", true);
        this.swapIntervalDecayStepSeconds = Math.max(0,
                config.getInt("game.interval-decay.step-seconds", 15));
        this.swapIntervalFloorSeconds = Math.max(10,
                config.getInt("game.interval-decay.min-seconds", 60));
        this.swapWarningSeconds = Math.max(0, config.getInt("game.swap-warning-seconds", 5));
        this.swapProtectionSeconds = Math.max(0, config.getInt("game.swap-protection-seconds", 0));
        this.pvpGraceSeconds = Math.max(0, config.getInt("game.pvp-grace-seconds", 90));
        this.spreadMinRadius = Math.max(10, config.getInt("game.spread.min-radius", 300));
        this.spreadMaxRadius = Math.max(this.spreadMinRadius,
                config.getInt("game.spread.max-radius", 1200));
        this.fixWeather = config.getBoolean("game.fix-weather", true);
        this.musicEnabled = config.getBoolean("music.enabled", true);
        this.musicVolume = Math.max(0.0, Math.min(1.0, config.getDouble("music.volume", 1.0)));
        this.musicLeadSeconds = Math.max(1, config.getInt("music.lead-seconds", 6));
        this.broadcastEachSecondBelow = Math.max(0, config.getInt("game.broadcast-each-second-below", 5));
        this.scoreboardEnabled = config.getBoolean("scoreboard.enabled", true);
        this.scoreboardMaxPlayers = Math.max(1, config.getInt("scoreboard.max-players", 15));
        this.titleAnimationEnabled = config.getBoolean("scoreboard.title-animation.enabled", true);
        this.titleAnimationIntervalTicks = Math.max(1,
                config.getInt("scoreboard.title-animation.interval-ticks", 4));
        List<String> frames = config.getStringList("scoreboard.title-animation.frames");
        this.titleAnimationFrames = frames.isEmpty() ? DEFAULT_TITLE_FRAMES : List.copyOf(frames);
        List<String> lines = config.getStringList("scoreboard.lines");
        this.scoreboardLines = lines.isEmpty() ? DEFAULT_SCOREBOARD_LINES : List.copyOf(lines);
        String domain = config.getString("scoreboard.server-domain", "mc.minecraft.net");
        this.serverDomain = (domain == null || domain.isBlank()) ? "mc.minecraft.net" : domain.trim();
        this.waitingBorderSize = Math.max(1, config.getInt("border.waiting-size", 10));
        this.gameBorderMinSize = Math.max(1, config.getInt("border.game-min-size", 3000));
        this.gameBorderMaxSize = Math.max(this.gameBorderMinSize,
                config.getInt("border.game-max-size", 5000));
        this.blockBreakProtected = config.getBoolean("protection.block-break-before-start", true);
        this.pvpProtected = config.getBoolean("protection.pvp-before-start", true);
        this.fireworkCount = Math.max(0, config.getInt("celebration.fireworks", 5));
        this.restartEnabled = config.getBoolean("restart.enabled", true);
        this.restartCountdownSeconds = Math.max(0, config.getInt("restart.countdown-seconds", 15));
        this.restartCommand = config.getString("restart.command", "");
        this.bungeeEnabled = config.getBoolean("bungee.enabled", true);
        this.bungeeStatusChannel = config.getString("bungee.status-channel", "deathswap:status");
        this.bungeeProxyChannel = config.getString("bungee.proxy-channel", "BungeeCord");
        this.bungeeReplyServer = config.getString("bungee.reply-server", "");
        this.spectatorItems = config.getBoolean("spectator.items", true);
        this.teleporterSlot = config.getInt("spectator.teleporter.slot", 1);
        this.teleporterName = config.getString("spectator.teleporter.name", "&b传送指南针");
        this.teleporterLore = defaultIfEmpty(
                config.getStringList("spectator.teleporter.lore"), DEFAULT_TELEPORTER_LORE);
        this.lobbySlot = config.getInt("spectator.lobby.slot", 9);
        this.lobbyMaterial = config.getString("spectator.lobby.material", "PAPER");
        this.lobbyName = config.getString("spectator.lobby.name", "&e返回大厅");
        this.lobbyLore = defaultIfEmpty(
                config.getStringList("spectator.lobby.lore"), DEFAULT_LOBBY_LORE);
        this.lobbyServer = config.getString("spectator.lobby.server", "");
        this.lobbyCommand = config.getString("spectator.lobby.command", "");
        this.debug = config.getBoolean("general.debug", false);

        if (config.getInt("auto-start.min-players", 3) < 2) {
            plugin.getLogger().warning("auto-start.min-players 不能小于 2，已按 2 处理。");
        }
        if (config.getInt("game.swap-interval-seconds", 300) < 10) {
            plugin.getLogger().warning("game.swap-interval-seconds 不能小于 10，已按 10 处理。");
        }
    }

    private static List<String> defaultIfEmpty(List<String> value, List<String> fallback) {
        return value == null || value.isEmpty() ? fallback : List.copyOf(value);
    }

    public boolean isAutoStartEnabled() {
        return autoStartEnabled;
    }

    public int getMinPlayers() {
        return minPlayers;
    }

    public int getFastStartPlayers() {
        return fastStartPlayers;
    }

    public int getWaitingSeconds() {
        return waitingSeconds;
    }

    public int getWaitingBorderSize() {
        return waitingBorderSize;
    }

    public int getGameBorderMinSize() {
        return gameBorderMinSize;
    }

    public int getGameBorderMaxSize() {
        return gameBorderMaxSize;
    }

    public int getCountdownSeconds() {
        return countdownSeconds;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    public int getSwapIntervalSeconds() {
        return swapIntervalSeconds;
    }

    public boolean isSwapIntervalRandom() {
        return swapIntervalRandom;
    }

    public int getSwapIntervalMinSeconds() {
        return swapIntervalMinSeconds;
    }

    public int getSwapIntervalMaxSeconds() {
        return swapIntervalMaxSeconds;
    }

    public boolean isSwapIntervalDecayEnabled() {
        return swapIntervalDecayEnabled;
    }

    public int getSwapIntervalDecayStepSeconds() {
        return swapIntervalDecayStepSeconds;
    }

    public int getSwapIntervalFloorSeconds() {
        return swapIntervalFloorSeconds;
    }

    public int getSwapWarningSeconds() {
        return swapWarningSeconds;
    }

    public int getSwapProtectionSeconds() {
        return swapProtectionSeconds;
    }

    public int getPvpGraceSeconds() {
        return pvpGraceSeconds;
    }

    public int getSpreadMinRadius() {
        return spreadMinRadius;
    }

    public int getSpreadMaxRadius() {
        return spreadMaxRadius;
    }

    public boolean isFixWeather() {
        return fixWeather;
    }

    public boolean isMusicEnabled() {
        return musicEnabled;
    }

    public double getMusicVolume() {
        return musicVolume;
    }

    public int getMusicLeadSeconds() {
        return musicLeadSeconds;
    }

    public int getBroadcastEachSecondBelow() {
        return broadcastEachSecondBelow;
    }

    public boolean isScoreboardEnabled() {
        return scoreboardEnabled;
    }

    public int getScoreboardMaxPlayers() {
        return scoreboardMaxPlayers;
    }

    public boolean isTitleAnimationEnabled() {
        return titleAnimationEnabled;
    }

    public int getTitleAnimationIntervalTicks() {
        return titleAnimationIntervalTicks;
    }

    public List<String> getTitleAnimationFrames() {
        return titleAnimationFrames;
    }

    /**
     * 自定义计分板模板；为空时使用内置固定布局。
     */
    public List<String> getScoreboardLines() {
        return scoreboardLines;
    }

    /**
     * 计分板上显示的服务器域名，未配置时默认 mc.minecraft.net。
     */
    public String getServerDomain() {
        return serverDomain;
    }

    public boolean isBlockBreakProtected() {
        return blockBreakProtected;
    }

    public boolean isPvpProtected() {
        return pvpProtected;
    }

    public int getFireworkCount() {
        return fireworkCount;
    }

    public boolean isRestartEnabled() {
        return restartEnabled;
    }

    public int getRestartCountdownSeconds() {
        return restartCountdownSeconds;
    }

    public String getRestartCommand() {
        return restartCommand;
    }

    public boolean isBungeeEnabled() {
        return bungeeEnabled;
    }

    public String getBungeeStatusChannel() {
        return bungeeStatusChannel;
    }

    public String getBungeeProxyChannel() {
        return bungeeProxyChannel;
    }

    public String getBungeeReplyServer() {
        return bungeeReplyServer;
    }

    public boolean isSpectatorItems() {
        return spectatorItems;
    }

    public int getTeleporterSlot() {
        return teleporterSlot;
    }

    public String getTeleporterName() {
        return teleporterName;
    }

    public List<String> getTeleporterLore() {
        return teleporterLore;
    }

    public int getLobbySlot() {
        return lobbySlot;
    }

    public String getLobbyMaterial() {
        return lobbyMaterial;
    }

    public String getLobbyName() {
        return lobbyName;
    }

    public List<String> getLobbyLore() {
        return lobbyLore;
    }

    public String getLobbyServer() {
        return lobbyServer;
    }

    public String getLobbyCommand() {
        return lobbyCommand;
    }

    public boolean isDebug() {
        return debug;
    }
}
