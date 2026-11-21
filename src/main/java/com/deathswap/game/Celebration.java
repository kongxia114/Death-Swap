package com.deathswap.game;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 胜利庆祝：在冠军附近随机放几枚烟花。
 */
public final class Celebration {

    private static final List<Color> COLORS = List.of(
            Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME,
            Color.AQUA, Color.BLUE, Color.PURPLE, Color.FUCHSIA, Color.WHITE);

    private static final List<FireworkEffect.Type> TYPES = List.of(
            FireworkEffect.Type.BALL,
            FireworkEffect.Type.BALL_LARGE,
            FireworkEffect.Type.STAR,
            FireworkEffect.Type.BURST,
            FireworkEffect.Type.CREEPER);

    private final DeathSwapPlugin plugin;

    public Celebration(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    public void play(Player winner) {
        int count = plugin.getPluginConfig().getFireworkCount();
        if (count <= 0 || winner == null) {
            return;
        }

        World world = winner.getWorld();
        Location base = winner.getLocation().clone();

        for (int index = 0; index < count; index++) {
            long delay = index * 8L;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (!winner.isOnline()) {
                    return;
                }
                ThreadLocalRandom random = ThreadLocalRandom.current();
                Location location = base.clone().add(
                        random.nextDouble(-2.5, 2.5),
                        1.5 + random.nextDouble(0.0, 2.5),
                        random.nextDouble(-2.5, 2.5));

                Firework firework = world.spawn(location, Firework.class);
                FireworkMeta meta = firework.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder()
                        .with(TYPES.get(random.nextInt(TYPES.size())))
                        .withColor(COLORS.get(random.nextInt(COLORS.size())))
                        .withFade(COLORS.get(random.nextInt(COLORS.size())))
                        .flicker(random.nextBoolean())
                        .trail(random.nextInt(3) == 0)
                        .build());
                meta.setPower(1);
                firework.setFireworkMeta(meta);
            }, delay);
        }
    }
}
