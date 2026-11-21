package com.deathswap.spectator;

import com.deathswap.DeathSwapPlugin;
import com.deathswap.config.PluginConfig;
import com.deathswap.game.GameManager;
import com.deathswap.game.GameSession;
import com.deathswap.util.Messages;
import com.deathswap.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hypixel 风格的观战模式。
 *
 * <p>原版 {@link GameMode#SPECTATOR} 无法使用物品，所以这里用
 * 「冒险模式 + 飞行 + 隐身 + 无敌 + 无碰撞」模拟观战：</p>
 *
 * <ul>
 *   <li>第一格：传送指南针，右键打开存活玩家菜单，点击玩家传送观战</li>
 *   <li>第九格：返回大厅（Paper），可用 BungeeCord 子服名或控制台指令配置</li>
 * </ul>
 */
public final class SpectatorService implements Listener {

    private static final String BUNGEE_CHANNEL = "BungeeCord";

    private final DeathSwapPlugin plugin;
    private final NamespacedKey teleporterKey;
    private final NamespacedKey lobbyKey;

    public SpectatorService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
        this.teleporterKey = new NamespacedKey(plugin, "spectator_teleporter");
        this.lobbyKey = new NamespacedKey(plugin, "spectator_lobby");
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, BUNGEE_CHANNEL);
    }

    // ------------------------------------------------------------------
    // 进入 / 退出观战
    // ------------------------------------------------------------------

    public void enter(Player player) {
        PluginConfig config = plugin.getPluginConfig();

        player.closeInventory();
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setCanPickupItems(false);
        player.setCollidable(false);
        player.setFoodLevel(20);
        player.addPotionEffect(new PotionEffect(
                PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 0, false, false, false));

        // 队伍碰撞规则 NEVER：客户端据此关闭与观战者的碰撞（setCollidable 对玩家无效）
        plugin.getScoreboardService().markSpectator(player);
        hideFromAlive(player);

        if (config.isSpectatorItems()) {
            player.getInventory().setItem(normalizeSlot(config.getTeleporterSlot()) - 1, buildTeleporter());
            player.getInventory().setItem(normalizeSlot(config.getLobbySlot()) - 1, buildLobbyItem());
        }
    }

    public void exit(Player player) {
        player.closeInventory();
        plugin.getScoreboardService().unmarkSpectator(player);
        showToAll(player);
        player.removePotionEffect(PotionEffectType.INVISIBILITY);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setCanPickupItems(true);
        player.setCollidable(true);
        player.setGameMode(GameMode.SURVIVAL);

        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (isSpectatorItem(item)) {
                inventory.setItem(slot, null);
            }
        }
    }

    private int normalizeSlot(int slot) {
        return Math.max(1, Math.min(9, slot));
    }

    /**
     * 对存活玩家隐藏观战者实体。
     *
     * <p>隐身药水只隐藏身体，手持物品/盔甲仍然可见，所以这里用 hidePlayer 完全隐藏。</p>
     */
    private void hideFromAlive(Player spectator) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(spectator)) {
                continue;
            }
            if (plugin.getGameManager().isSpectator(online.getUniqueId())) {
                continue;
            }
            online.hidePlayer(plugin, spectator);
        }
    }

    private void showToAll(Player spectator) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.showPlayer(plugin, spectator);
        }
    }

    /**
     * 新玩家进服时，隐藏已经在观战的玩家（否则会看到他们的手持物品）。
     */
    public void hideAllSpectatorsFrom(Player viewer) {
        if (plugin.getGameManager().isSpectator(viewer.getUniqueId())) {
            return;
        }
        for (UUID uuid : plugin.getGameManager().getSpectators()) {
            Player spectator = Bukkit.getPlayer(uuid);
            if (spectator != null && !spectator.equals(viewer)) {
                viewer.hidePlayer(plugin, spectator);
            }
        }
    }

    // ------------------------------------------------------------------
    // 观战物品
    // ------------------------------------------------------------------

    private ItemStack buildTeleporter() {
        PluginConfig config = plugin.getPluginConfig();
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Text.color(config.getTeleporterName()));
            meta.setLore(colorList(config.getTeleporterLore()));
            meta.getPersistentDataContainer().set(teleporterKey, PersistentDataType.BYTE, (byte) 1);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack buildLobbyItem() {
        PluginConfig config = plugin.getPluginConfig();
        Material material = Material.matchMaterial(config.getLobbyMaterial());
        if (material == null) {
            material = Material.PAPER;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Text.color(config.getLobbyName()));
            meta.setLore(colorList(config.getLobbyLore()));
            meta.getPersistentDataContainer().set(lobbyKey, PersistentDataType.BYTE, (byte) 1);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<String> colorList(List<String> raw) {
        List<String> result = new ArrayList<>(raw.size());
        for (String line : raw) {
            result.add(Text.color(line));
        }
        return result;
    }

    private boolean isSpectatorItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        return meta.getPersistentDataContainer().has(teleporterKey, PersistentDataType.BYTE)
                || meta.getPersistentDataContainer().has(lobbyKey, PersistentDataType.BYTE);
    }

    private boolean isTeleporter(ItemStack item) {
        ItemMeta meta = item == null ? null : item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer()
                .has(teleporterKey, PersistentDataType.BYTE);
    }

    private boolean isLobbyItem(ItemStack item) {
        ItemMeta meta = item == null ? null : item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer()
                .has(lobbyKey, PersistentDataType.BYTE);
    }

    // ------------------------------------------------------------------
    // 菜单
    // ------------------------------------------------------------------

    public void openMenu(Player viewer) {
        GameManager game = plugin.getGameManager();
        GameSession session = game.getSession();
        Messages messages = plugin.getMessages();

        if (session == null) {
            messages.send(viewer, "spectator.empty");
            return;
        }

        List<UUID> alive = new ArrayList<>(session.getParticipants());
        if (alive.isEmpty()) {
            messages.send(viewer, "spectator.empty");
            return;
        }

        SpectatorMenuHolder holder = new SpectatorMenuHolder();
        int rows = Math.min(6, Math.max(1, (alive.size() + 8) / 9));
        Inventory inventory = Bukkit.createInventory(holder, rows * 9,
                messages.get("spectator.menu-title", Map.of("count", String.valueOf(alive.size()))));
        holder.setInventory(inventory);

        int slot = 0;
        for (UUID uuid : alive) {
            Player target = Bukkit.getPlayer(uuid);
            if (target == null) {
                continue;
            }
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta meta = head.getItemMeta();
            if (meta instanceof SkullMeta skull) {
                skull.setOwningPlayer(target);
                skull.setDisplayName(Text.color(messages.get("spectator.entry-name",
                        Map.of("player", target.getName()))));
                skull.setLore(List.of(Text.color(messages.get("spectator.entry-lore"))));
                head.setItemMeta(skull);
            }
            inventory.setItem(slot, head);
            holder.bind(slot, uuid);
            slot++;
        }

        viewer.openInventory(inventory);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SpectatorMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }

        UUID targetId = holder.targetAt(event.getRawSlot());
        if (targetId == null) {
            return;
        }

        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !plugin.getGameManager().isParticipant(targetId)) {
            plugin.getMessages().send(viewer, "spectator.target-gone");
            viewer.closeInventory();
            return;
        }

        viewer.closeInventory();
        // 略微抬高，避免观战者正好站在目标脚下，交换时被误认为“和旁观者换了位置”
        viewer.teleport(target.getLocation().add(0, 3, 0));
        plugin.getMessages().send(viewer, "spectator.teleported",
                Map.of("player", target.getName()));
    }

    // ------------------------------------------------------------------
    // 交互
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getGameManager().isSpectator(player.getUniqueId())) {
            return;
        }

        // 观战者不能与方块交互，只允许用两件观战物品
        switch (event.getAction()) {
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> {
                event.setCancelled(true);
                ItemStack item = event.getItem();
                if (isTeleporter(item)) {
                    openMenu(player);
                } else if (isLobbyItem(item)) {
                    returnToLobby(player);
                }
            }
            case LEFT_CLICK_BLOCK -> event.setCancelled(true);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpectatorInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && plugin.getGameManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpectatorDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && plugin.getGameManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorDrop(PlayerDropItemEvent event) {
        if (plugin.getGameManager().isSpectator(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorSwap(PlayerSwapHandItemsEvent event) {
        if (plugin.getGameManager().isSpectator(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player
                && plugin.getGameManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player
                && plugin.getGameManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player
                && plugin.getGameManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /**
     * 兜底：即使 canPickupItems 没生效，也直接拦截拾取事件。
     */
    @EventHandler
    public void onSpectatorPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player
                && plugin.getGameManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorEntityInteract(PlayerInteractEntityEvent event) {
        if (plugin.getGameManager().isSpectator(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorBreak(BlockBreakEvent event) {
        if (plugin.getGameManager().isSpectator(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectatorPlace(BlockPlaceEvent event) {
        if (plugin.getGameManager().isSpectator(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------
    // 返回大厅
    // ------------------------------------------------------------------

    private void returnToLobby(Player player) {
        PluginConfig config = plugin.getPluginConfig();
        Messages messages = plugin.getMessages();

        String server = config.getLobbyServer();
        if (server != null && !server.isBlank()) {
            sendConnect(player, server.trim());
            messages.send(player, "spectator.lobby-sending");
            return;
        }

        String command = config.getLobbyCommand();
        if (command != null && !command.isBlank()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    command.replace("{player}", player.getName()));
            messages.send(player, "spectator.lobby-sending");
            return;
        }

        messages.send(player, "spectator.lobby-unconfigured");
    }

    private void sendConnect(Player player, String server) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream data = new DataOutputStream(buffer);
            data.writeUTF("Connect");
            data.writeUTF(server);
            data.flush();
            player.sendPluginMessage(plugin, BUNGEE_CHANNEL, buffer.toByteArray());
        } catch (IOException exception) {
            plugin.getLogger().warning("发送 BungeeCord Connect 失败: " + exception.getMessage());
        }
    }

    /**
     * 观战者退出服务器前清理状态，避免下次登录残留隐身/飞行。
     */
    public void quit(Player player) {
        player.removePotionEffect(PotionEffectType.INVISIBILITY);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setCanPickupItems(true);
        player.setCollidable(true);
        exit(player);
    }
}
