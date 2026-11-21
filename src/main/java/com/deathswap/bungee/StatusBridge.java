package com.deathswap.bungee;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.game.GameManager;
import com.deathswap.game.GameState;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 给 BungeeCord 端（大厅 CD 菜单）预留的状态查询接口。
 *
 * <p>协议：大厅/Bungee 插件向本服发送插件消息（通道见 config 的 {@code bungee.channel}），
 * 内容为 {@code STATUS} 或 {@code QUERY}（空内容也接受）。本插件回复一行文本：</p>
 *
 * <pre>state=RUNNING;online=3;max=15;participants=3;countdown=0</pre>
 *
 * <p>回复方式：</p>
 * <ul>
 *   <li>配置了 {@code bungee.reply-server}：通过 BungeeCord 的 Forward 通道转发回指定子服；</li>
 *   <li>未配置：原路返回给发起查询的连接（由 Bungee 端插件转发给前端）。</li>
 * </ul>
 */
public final class StatusBridge implements PluginMessageListener {

    private final DeathSwapPlugin plugin;

    private String channel;
    private String proxyChannel;

    public StatusBridge(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        unload();
        if (!plugin.getPluginConfig().isBungeeEnabled()) {
            return;
        }

        this.channel = plugin.getPluginConfig().getBungeeStatusChannel();
        this.proxyChannel = plugin.getPluginConfig().getBungeeProxyChannel();

        Bukkit.getMessenger().registerIncomingPluginChannel(plugin, channel, this);
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, channel);
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, proxyChannel);
    }

    public void unload() {
        if (channel == null) {
            return;
        }
        Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, channel, this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, channel);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, proxyChannel);
        this.channel = null;
        this.proxyChannel = null;
    }

    @Override
    public void onPluginMessageReceived(String incomingChannel, Player player, byte[] message) {
        if (channel == null || !channel.equals(incomingChannel)) {
            return;
        }

        String request = new String(message, StandardCharsets.UTF_8).trim().toUpperCase(Locale.ROOT);
        if (!request.isEmpty() && !request.equals("STATUS") && !request.equals("QUERY")) {
            return;
        }

        byte[] reply = buildStatusLine().getBytes(StandardCharsets.UTF_8);
        String replyServer = plugin.getPluginConfig().getBungeeReplyServer();
        if (replyServer != null && !replyServer.isBlank()) {
            sendForward(player, replyServer, reply);
        } else {
            player.sendPluginMessage(plugin, channel, reply);
        }
    }

    /**
     * 组装状态字符串，方便后续扩展字段。
     */
    public String buildStatusLine() {
        GameManager game = plugin.getGameManager();
        int online = Bukkit.getOnlinePlayers().size();
        int max = plugin.getPluginConfig().getScoreboardMaxPlayers();
        int participants = game.getSession() == null ? 0 : game.getSession().getParticipantCount();
        int countdown = game.getState() == GameState.COUNTDOWN ? game.getCountdownLeft() : 0;

        return "state=" + game.getState().name()
                + ";online=" + online
                + ";max=" + max
                + ";participants=" + participants
                + ";countdown=" + countdown;
    }

    private void sendForward(Player via, String target, byte[] payload) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream data = new DataOutputStream(buffer);
            data.writeUTF("Forward");
            data.writeUTF(target);
            data.writeUTF(channel);
            data.writeShort(payload.length);
            data.write(payload);
            data.flush();
            via.sendPluginMessage(plugin, proxyChannel, buffer.toByteArray());
        } catch (IOException exception) {
            plugin.getLogger().warning("发送 BungeeCord 状态回复失败: " + exception.getMessage());
        }
    }
}
