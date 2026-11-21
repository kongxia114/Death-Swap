package com.deathswap.hook;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.game.GameState;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.Locale;

/**
 * PlaceholderAPI 变量：菜单/计分板配置里可以直接写 %deathswap_xxx%。
 *
 * <p>没有安装 PlaceholderAPI 时这个类不会被实例化，插件照常运行。</p>
 */
public final class PlaceholderHook extends PlaceholderExpansion {

    private final DeathSwapPlugin plugin;

    public PlaceholderHook(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "deathswap";
    }

    @Override
    public String getAuthor() {
        return "DeathSwap";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        GameState state = plugin.getGameManager().getState();

        switch (params.toLowerCase(Locale.ROOT)) {
            case "state":
                return state.getDisplayName();
            case "state_id":
                return state.name();
            case "online":
            case "players":
            case "player_count":
                return String.valueOf(Bukkit.getOnlinePlayers().size());
            case "max":
            case "max_players":
                return String.valueOf(plugin.getPluginConfig().getScoreboardMaxPlayers());
            case "participants":
            case "players_in_game":
                return String.valueOf(plugin.getGameManager().getSession() == null
                        ? 0 : plugin.getGameManager().getSession().getParticipantCount());
            case "countdown":
                return String.valueOf(state == GameState.COUNTDOWN
                        ? plugin.getGameManager().getCountdownLeft() : 0);
            case "running":
                return state == GameState.RUNNING ? "true" : "false";
            case "restart":
            case "restart_countdown":
                return String.valueOf(plugin.getRestartService().getSecondsLeft());
            case "next_start":
                return String.valueOf(plugin.getAutoStartManager().getSecondsUntilNextAutoStart());
            default:
                return null;
        }
    }
}
