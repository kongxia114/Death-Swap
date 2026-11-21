package com.deathswap;

import com.deathswap.board.ScoreboardService;
import com.deathswap.bungee.StatusBridge;
import com.deathswap.command.DeathSwapCommand;
import com.deathswap.config.PluginConfig;
import com.deathswap.game.AutoStartManager;
import com.deathswap.game.Celebration;
import com.deathswap.game.GameManager;
import com.deathswap.game.RestartService;
import com.deathswap.game.SpreadService;
import com.deathswap.game.SwapService;
import com.deathswap.hook.PlaceholderHook;
import com.deathswap.listener.GameplayListener;
import com.deathswap.listener.PlayerConnectionListener;
import com.deathswap.music.MusicService;
import com.deathswap.spectator.SpectatorService;
import com.deathswap.world.BorderService;
import com.deathswap.world.StartupWorldReset;
import com.deathswap.util.Messages;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/**
 * 死亡互换主类。
 *
 * <p>只依赖 Bukkit 公共 API（org.bukkit.*），因此同一份 jar
 * 同时兼容 Spigot 与 Paper 1.20.x ~ 1.21.x。</p>
 */
public final class DeathSwapPlugin extends JavaPlugin {

    private PluginConfig pluginConfig;
    private Messages messages;
    private GameManager gameManager;
    private AutoStartManager autoStartManager;
    private ScoreboardService scoreboardService;
    private Celebration celebration;
    private RestartService restartService;
    private StatusBridge statusBridge;
    private PlaceholderHook placeholderHook;
    private SpectatorService spectatorService;
    private BorderService borderService;
    private SpreadService spreadService;
    private SwapService swapService;
    private MusicService musicService;
    private Object tabHook;

    @Override
    public void onLoad() {
        // onLoad 早于世界加载，在这里删世界才能真正换图（不依赖 Maven / 启动脚本）
        saveDefaultConfig();
        this.musicService = new MusicService(this);

        File container = getServer().getWorldContainer();
        File root = container != null ? container : new File(".");
        java.nio.file.Path rootPath = root.getAbsoluteFile().toPath();

        if (getConfig().getBoolean("world.reset-on-start", true)) {
            try {
                StartupWorldReset.apply(rootPath, getLogger());
            } catch (RuntimeException exception) {
                getLogger().warning("启动前重置世界失败: " + exception.getMessage());
            }
            if (getConfig().getBoolean("world.force-empty-seed", true)) {
                try {
                    StartupWorldReset.emptySeed(rootPath, getLogger());
                } catch (RuntimeException exception) {
                    getLogger().warning("强制清空种子失败: " + exception.getMessage());
                }
            }
        }

    }

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.messages = new Messages(this);
        this.messages.load();

        this.pluginConfig = new PluginConfig(this);
        this.pluginConfig.load();

        this.gameManager = new GameManager(this);
        this.autoStartManager = new AutoStartManager(this, gameManager);
        this.celebration = new Celebration(this);
        this.restartService = new RestartService(this);
        this.spectatorService = new SpectatorService(this);
        this.borderService = new BorderService(this);
        this.borderService.applyWaitingBorder();
        this.spreadService = new SpreadService(this);
        this.swapService = new SwapService(this);
        this.scoreboardService = new ScoreboardService(this);
        this.scoreboardService.start();
        this.statusBridge = new StatusBridge(this);
        this.statusBridge.load();

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            this.placeholderHook = new PlaceholderHook(this);
            if (this.placeholderHook.register()) {
                getLogger().info("已注册 PlaceholderAPI 变量（%deathswap_state%、%deathswap_online% 等）。");
            }
        }

        hookTab();

        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(new GameplayListener(this), this);
        getServer().getPluginManager().registerEvents(spectatorService, this);

        DeathSwapCommand command = new DeathSwapCommand(this, gameManager);
        for (String name : new String[]{"deathswap", "ds"}) {
            PluginCommand pluginCommand = getCommand(name);
            if (pluginCommand == null) {
                getLogger().severe("plugin.yml 中缺少 " + name + " 指令定义！");
                continue;
            }
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }

        // 兼容 /reload 或插件后加载的情况：启用时先评估一次在线人数
        autoStartManager.evaluate();

        getLogger().info("DeathSwap 已启用（Paper/Spigot 通用），在线满 "
                + pluginConfig.getMinPlayers() + " 人将自动开局。");
        if (!getServer().getWorlds().isEmpty()) {
            getLogger().info("当前主世界种子: " + getServer().getWorlds().get(0).getSeed());
        }
    }

    /**
     * TAB 插件兼容：通过 VanishIntegration 让观战者从 TAB 列表隐藏。
     * 用反射加载，没装 TAB 时不会触发类加载错误。
     */
    private void hookTab() {
        if (!getConfig().getBoolean("tab.vanish-hook", true)) {
            return;
        }
        if (!getServer().getPluginManager().isPluginEnabled("TAB")) {
            return;
        }
        try {
            Class<?> hook = Class.forName("com.deathswap.hook.TabVanishHook");
            this.tabHook = hook.getMethod("register", DeathSwapPlugin.class).invoke(null, this);
            getLogger().info("已注册 TAB 兼容钩子（观战者将从 TAB 列表隐藏）。");
        } catch (Throwable throwable) {
            getLogger().warning("TAB 兼容钩子加载失败: " + throwable);
        }
    }

    private void unhookTab() {
        if (tabHook == null) {
            return;
        }
        try {
            tabHook.getClass().getMethod("unregisterHook").invoke(null);
        } catch (Throwable ignored) {
            // TAB 可能已先卸载，忽略
        }
        tabHook = null;
    }

    @Override
    public void onDisable() {
        unhookTab();
        if (musicService != null) {
            musicService.stopAll();
        }
        if (statusBridge != null) {
            statusBridge.unload();
        }
        if (restartService != null) {
            restartService.shutdown();
        }
        if (scoreboardService != null) {
            scoreboardService.stop();
        }
        if (autoStartManager != null) {
            autoStartManager.shutdown();
        }
        if (gameManager != null) {
            gameManager.shutdown();
        }
        getLogger().info("DeathSwap 已卸载。");
    }

    /**
     * /ds reload：重读 config.yml 与 messages.yml。
     */
    public void reloadPlugin() {
        reloadConfig();
        pluginConfig.load();
        messages.load();
        scoreboardService.reload();
        statusBridge.load();
        if (gameManager.isIdle()) {
            borderService.applyWaitingBorder();
        }
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public Messages getMessages() {
        return messages;
    }

    public GameManager getGameManager() {
        return gameManager;
    }

    public AutoStartManager getAutoStartManager() {
        return autoStartManager;
    }

    public ScoreboardService getScoreboardService() {
        return scoreboardService;
    }

    public Celebration getCelebration() {
        return celebration;
    }

    public RestartService getRestartService() {
        return restartService;
    }

    public StatusBridge getStatusBridge() {
        return statusBridge;
    }

    public SpectatorService getSpectatorService() {
        return spectatorService;
    }

    public BorderService getBorderService() {
        return borderService;
    }

    public SpreadService getSpreadService() {
        return spreadService;
    }

    public SwapService getSwapService() {
        return swapService;
    }

    public MusicService getMusicService() {
        return musicService;
    }
}
