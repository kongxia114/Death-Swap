package com.deathswap.music;

import com.deathswap.DeathSwapPlugin;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * 倒计时音乐：直接用原版音符盒音效还原旋律，不依赖数据包或资源包。
 *
 * <p>音符序列内置在 {@link AstronomiaTrack}；播放时按倒计时长度做时间缩放，
 * 让最后一个音符正好落在倒计时结束的那一刻。</p>
 */
public final class MusicService {

    private final DeathSwapPlugin plugin;
    private final List<BukkitTask> tasks = new ArrayList<>();

    public MusicService(DeathSwapPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 从交换倒计时剩余多少秒开始播放（原速，不拉伸）。
     */
    public int getStartSeconds() {
        double lastTick = AstronomiaTrack.TICKS[AstronomiaTrack.TICKS.length - 1];
        return Math.max(1, (int) Math.ceil(lastTick / 20.0));
    }

    public void playAll() {
        if (!plugin.getPluginConfig().isMusicEnabled()) {
            return;
        }
        stopAll();

        float volume = (float) plugin.getPluginConfig().getMusicVolume();
        // 原速播放：每个音符按谱面 tick 直接调度，最后一个音符正好落在交换时刻
        for (int index = 0; index < AstronomiaTrack.TICKS.length; index++) {
            long delay = Math.max(0L, Math.round(AstronomiaTrack.TICKS[index]));
            int noteIndex = index;
            tasks.add(Bukkit.getScheduler().runTaskLater(plugin,
                    () -> playNote(noteIndex, volume), delay));
        }
    }

    private void playNote(int index, float volume) {
        String[] sounds = AstronomiaTrack.SOUNDS[index];
        float[] pitches = AstronomiaTrack.PITCHES[index];
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) {
            for (int i = 0; i < sounds.length && i < pitches.length; i++) {
                player.playSound(player.getLocation(), sounds[i],
                        SoundCategory.RECORDS, volume, pitches[i]);
            }
        }
    }

    public void stopAll() {
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
    }
}
