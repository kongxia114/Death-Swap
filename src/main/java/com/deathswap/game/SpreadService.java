package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 开局分散：把玩家随机传送到地图上相距很远的位置。
 *
 * <p>先强制加载目标区块再传送，避免目标区块未加载导致掉入虚空；
 * 传送后清空背包、血量、饥饿值和状态效果，保证公平起跑。</p>
 */
public final class SpreadService {

    private final DeathSwapPlugin plugin;

    public SpreadService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public void spread(Collection<? extends Player> players, int borderSize) {
        if (players.isEmpty() || Bukkit.getWorlds().isEmpty()) {
            return;
        }

        World world = Bukkit.getWorlds().get(0);
        if (plugin.getPluginConfig().isFixWeather()) {
            world.setTime(1000L);
            world.setStorm(false);
            world.setThundering(false);
        }

        double maxRadius = Math.min(plugin.getPluginConfig().getSpreadMaxRadius(),
                borderSize / 2.0 - 100);
        if (maxRadius < 50) {
            maxRadius = 50;
        }
        double minRadius = Math.min(plugin.getPluginConfig().getSpreadMinRadius(), maxRadius);

        Location spawn = world.getSpawnLocation();
        int centerX = spawn.getBlockX();
        int centerZ = spawn.getBlockZ();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        List<Location> targets = new ArrayList<>(players.size());
        for (Player ignored : players) {
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = minRadius + random.nextDouble() * Math.max(0, maxRadius - minRadius);
            int x = centerX + (int) Math.round(Math.cos(angle) * radius);
            int z = centerZ + (int) Math.round(Math.sin(angle) * radius);

            // 先加载目标区块，再取最高点，避免传送到未加载区块
            world.getChunkAt(x >> 4, z >> 4);
            int y = world.getHighestBlockYAt(x, z) + 1;
            targets.add(new Location(world, x + 0.5, y, z + 0.5));
        }

        int index = 0;
        for (Player player : players) {
            resetPlayer(player);
            player.teleport(targets.get(index++));
        }
    }

    private void resetPlayer(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.setGameMode(GameMode.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setExhaustion(0.0F);
        player.setLevel(0);
        player.setExp(0.0F);
        player.setFireTicks(0);
        player.setFallDistance(0.0F);
    }
}
