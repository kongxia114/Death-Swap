package com.deathswap.command;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.config.PluginConfig;
import com.deathswap.game.GameManager;
import com.deathswap.game.GameSession;
import com.deathswap.game.GameState;
import com.deathswap.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * /deathswap（别名 /ds）指令。
 */
public final class DeathSwapCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB_COMMANDS =
            List.of("start", "stop", "status", "reload", "test", "help");

    private static final List<String> TEST_SUB_COMMANDS =
            List.of("swap", "swapcd", "eliminate", "revive", "grace", "wait", "title", "help");

    private static final String PERMISSION_ADMIN = "deathswap.admin";
    private static final String PERMISSION_USE = "deathswap.use";

    private final DeathSwapPlugin plugin;
    private final GameManager game;

    public DeathSwapCommand(DeathSwapPlugin plugin, GameManager game) {
        this.plugin = plugin;
        this.game = game;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> handleStart(sender);
            case "stop" -> handleStop(sender);
            case "status" -> handleStatus(sender);
            case "reload" -> handleReload(sender);
            case "test" -> handleTest(sender, args);
            case "help" -> sendHelp(sender);
            default -> plugin.getMessages().send(sender, "general.unknown-subcommand");
        }
        return true;
    }

    private void handleStart(CommandSender sender) {
        if (!hasPermission(sender, PERMISSION_ADMIN)) {
            return;
        }
        if (game.getState() == GameState.RUNNING) {
            plugin.getMessages().send(sender, "game.already-running");
            return;
        }
        if (game.getState() == GameState.COUNTDOWN) {
            plugin.getMessages().send(sender, "game.already-counting");
            return;
        }
        game.beginCountdown(false, sender);
    }

    private void handleStop(CommandSender sender) {
        if (!hasPermission(sender, PERMISSION_ADMIN)) {
            return;
        }
        if (!game.stopByAdmin(sender.getName())) {
            plugin.getMessages().send(sender, "game.not-running");
        }
    }

    private void handleStatus(CommandSender sender) {
        if (!hasPermission(sender, PERMISSION_USE)) {
            return;
        }

        Messages messages = plugin.getMessages();
        PluginConfig config = plugin.getPluginConfig();

        sender.sendMessage(messages.get("status.header"));
        sender.sendMessage(messages.get("status.state",
                Map.of("state", game.getState().getDisplayName())));
        sender.sendMessage(messages.get("status.online", Map.of(
                "online", String.valueOf(Bukkit.getOnlinePlayers().size()),
                "min", String.valueOf(config.getMinPlayers()))));

        if (game.getState() == GameState.COUNTDOWN) {
            sender.sendMessage(messages.get("status.countdown",
                    Map.of("seconds", String.valueOf(game.getCountdownLeft()))));
        }

        if (game.getState() == GameState.WAITING) {
            sender.sendMessage(messages.get("status.waiting",
                    Map.of("seconds", String.valueOf(game.getWaitingLeft()))));
        }

        GameSession session = game.getSession();
        if (game.getState() == GameState.RUNNING && session != null) {
            sender.sendMessage(messages.get("status.participants",
                    Map.of("players", describeParticipants(session))));
            sender.sendMessage(messages.get("status.interval", Map.of(
                    "seconds", String.valueOf(config.getSwapIntervalSeconds()))));
        }

        sender.sendMessage(messages.get("status.auto-start", Map.of(
                "value", messages.get(config.isAutoStartEnabled()
                        ? "status.enabled" : "status.disabled"))));
    }

    private void handleReload(CommandSender sender) {
        if (!hasPermission(sender, PERMISSION_ADMIN)) {
            return;
        }
        plugin.reloadPlugin();
        plugin.getMessages().send(sender, "general.reloaded");
        plugin.getLogger().info("配置由 " + sender.getName() + " 重载。");
    }

    private void handleTest(CommandSender sender, String[] args) {
        if (!hasPermission(sender, PERMISSION_ADMIN)) {
            return;
        }
        Messages messages = plugin.getMessages();
        if (args.length < 2) {
            sendTestHelp(sender);
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "swap" -> {
                if (plugin.getSwapService().forceSwap()) {
                    messages.send(sender, "test.swapped");
                } else {
                    messages.send(sender, "test.not-running");
                }
            }
            case "eliminate" -> {
                if (args.length < 3) {
                    messages.send(sender, "test.usage-eliminate");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null || !game.isParticipant(target.getUniqueId())) {
                    messages.send(sender, "test.player-not-found");
                    return;
                }
                if (game.eliminateForTest(target)) {
                    messages.send(sender, "test.eliminated",
                            Map.of("player", target.getName()));
                } else {
                    messages.send(sender, "test.not-running");
                }
            }
            case "revive" -> {
                if (args.length < 3) {
                    messages.send(sender, "test.usage-revive");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null
                        || !game.getSpectators().contains(target.getUniqueId())) {
                    messages.send(sender, "test.cannot-revive");
                    return;
                }
                if (game.reviveForTest(target)) {
                    messages.send(sender, "test.revived",
                            Map.of("player", target.getName()));
                } else {
                    messages.send(sender, "test.not-running");
                }
            }
            case "grace" -> {
                if (game.getState() != GameState.RUNNING) {
                    messages.send(sender, "test.not-running");
                    return;
                }
                game.endPvpGraceNow();
                messages.send(sender, "test.grace-ended");
            }
            case "wait" -> {
                if (args.length < 3) {
                    messages.send(sender, "test.usage-wait");
                    return;
                }
                int seconds;
                try {
                    seconds = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    messages.send(sender, "test.usage-wait");
                    return;
                }
                int left = game.shortenPhase(seconds);
                if (left < 0) {
                    messages.send(sender, "test.not-running");
                } else {
                    messages.send(sender, "test.wait-shortened", Map.of(
                            "seconds", String.valueOf(seconds),
                            "left", String.valueOf(left)));
                }
            }
            case "swapcd" -> {
                if (args.length < 3) {
                    messages.send(sender, "test.usage-swapcd");
                    return;
                }
                int seconds;
                try {
                    seconds = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    messages.send(sender, "test.usage-swapcd");
                    return;
                }
                int left = plugin.getSwapService().shortenRemaining(seconds);
                if (left < 0) {
                    messages.send(sender, "test.not-running");
                } else {
                    messages.send(sender, "test.swapcd-shortened", Map.of(
                            "seconds", String.valueOf(seconds),
                            "left", String.valueOf(left)));
                }
            }
            case "title" -> {
                if (args.length < 3 || !List.of("start", "victory", "eliminated")
                        .contains(args[2].toLowerCase(Locale.ROOT))) {
                    messages.send(sender, "test.usage-title");
                    return;
                }
                String key = args[2].toLowerCase(Locale.ROOT);
                Map<String, String> placeholders = Map.of("player", sender.getName());
                if (sender instanceof Player player) {
                    com.deathswap.util.Titles.send(plugin, player, "titles." + key,
                            placeholders);
                } else {
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        com.deathswap.util.Titles.send(plugin, online, "titles." + key,
                                placeholders);
                    }
                }
                messages.send(sender, "test.title-sent", Map.of("type", key));
            }
            case "help" -> sendTestHelp(sender);
            default -> messages.send(sender, "general.unknown-subcommand");
        }
    }

    private void sendTestHelp(CommandSender sender) {
        Messages messages = plugin.getMessages();
        sender.sendMessage(messages.get("command.test.header"));
        sender.sendMessage(messages.get("command.test.swap"));
        sender.sendMessage(messages.get("command.test.eliminate"));
        sender.sendMessage(messages.get("command.test.revive"));
        sender.sendMessage(messages.get("command.test.grace"));
        sender.sendMessage(messages.get("command.test.wait"));
        sender.sendMessage(messages.get("command.test.swapcd"));
        sender.sendMessage(messages.get("command.test.title"));
        sender.sendMessage(messages.get("command.test.help"));
    }

    private void sendHelp(CommandSender sender) {
        Messages messages = plugin.getMessages();
        sender.sendMessage(messages.get("command.help.header"));
        sender.sendMessage(messages.get("command.help.usage"));
        if (sender.hasPermission(PERMISSION_ADMIN)) {
            sender.sendMessage(messages.get("command.help.start"));
            sender.sendMessage(messages.get("command.help.stop"));
            sender.sendMessage(messages.get("command.help.reload"));
            sender.sendMessage(messages.get("command.help.test"));
        }
        if (sender.hasPermission(PERMISSION_USE)) {
            sender.sendMessage(messages.get("command.help.status"));
            sender.sendMessage(messages.get("command.help.help"));
        }
    }

    /**
     * 把参与者 UUID 列表翻译成玩家名，离线玩家回退为短 UUID。
     */
    private String describeParticipants(GameSession session) {
        List<String> names = new ArrayList<>();
        for (UUID uuid : session.getParticipants()) {
            Player player = Bukkit.getPlayer(uuid);
            names.add(player != null ? player.getName() : uuid.toString().substring(0, 8));
        }
        return names.isEmpty() ? "-" : String.join("、", names);
    }

    private boolean hasPermission(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        plugin.getMessages().send(sender, "general.no-permission");
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            List<String> result = new ArrayList<>();
            for (String sub : SUB_COMMANDS) {
                if (!sub.startsWith(input)) {
                    continue;
                }
                if (isAdminSubCommand(sub) && !sender.hasPermission(PERMISSION_ADMIN)) {
                    continue;
                }
                if (!isAdminSubCommand(sub) && !sender.hasPermission(PERMISSION_USE)) {
                    continue;
                }
                result.add(sub);
            }
            return result;
        }

        if (!args[0].equalsIgnoreCase("test") || !sender.hasPermission(PERMISSION_ADMIN)) {
            return Collections.emptyList();
        }
        if (args.length == 2) {
            return filterByPrefix(TEST_SUB_COMMANDS, args[1]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("eliminate")) {
            // 只补全还活着的参与者，不再列出已淘汰的观战者
            return namesOf(game.getSession() == null
                    ? Collections.emptySet()
                    : game.getSession().getParticipants(), args[2]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("title")) {
            return filterByPrefix(List.of("start", "victory", "eliminated"), args[2]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("revive")) {
            return namesOf(game.getSpectators(), args[2]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("swapcd")) {
            return filterByPrefix(List.of("30", "60", "120", "300"), args[2]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("wait")) {
            return filterByPrefix(List.of("15", "30", "60", "90"), args[2]);
        }
        return Collections.emptyList();
    }

    private List<String> filterByPrefix(List<String> values, String input) {
        String prefix = input.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                result.add(value);
            }
        }
        return result;
    }

    private List<String> namesOf(Collection<UUID> ids, String input) {
        String prefix = input.toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>();
        for (UUID uuid : ids) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                names.add(player.getName());
            }
        }
        return names;
    }

    private boolean isAdminSubCommand(String sub) {
        return sub.equals("start") || sub.equals("stop") || sub.equals("reload")
                || sub.equals("test");
    }
}
