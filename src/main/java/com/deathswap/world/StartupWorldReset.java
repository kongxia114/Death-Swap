package com.deathswap.world;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * 服务器启动前重置世界。
 *
 * <p>在 {@code onLoad()} 阶段调用：此时插件已经加载、但世界还没有创建，
 * 删除世界目录后服务端会用新的随机种子重新生成，不需要依赖 Maven 或启动脚本。</p>
 */
public final class StartupWorldReset {

    private StartupWorldReset() {
    }

    public static void apply(Path serverDir, Logger logger) {
        String levelName = readLevelName(serverDir.resolve("server.properties"));
        List<String> names = new ArrayList<>();
        names.add(levelName);
        names.add(levelName + "_nether");
        names.add(levelName + "_the_end");

        for (String name : names) {
            Path world = serverDir.resolve(name);
            if (!Files.isDirectory(world)) {
                continue;
            }
            // 没有 level.dat 说明是世界目录的残缺壳（Paper 启动早期会先建 uid.dat），
            // 这时删掉会打断服务端初始化，直接跳过。
            if (!Files.exists(world.resolve("level.dat"))) {
                continue;
            }
            try {
                // 保留 world/datapacks：数据包是在插件加载前扫描的，删掉会导致音乐包丢失
                Path datapacks = world.resolve("datapacks");
                Path backup = null;
                if (Files.isDirectory(datapacks)) {
                    backup = serverDir.resolve(".deathswap-datapacks");
                    // 上次异常退出可能留下备份目录，先清掉；不存在时不能调用删除
                    if (Files.exists(backup)) {
                        deleteRecursively(backup);
                    }
                    Files.move(datapacks, backup);
                }
                deleteRecursively(world);
                if (backup != null) {
                    Files.createDirectories(world);
                    Files.move(backup, world.resolve("datapacks"));
                }
                logger.info("启动前已重置世界: " + name);
            } catch (IOException exception) {
                logger.warning("重置世界失败: " + name + " (" + exception.getMessage() + ")");
            }
        }
    }

    /**
     * 强制把 server.properties 里的 level-seed 清空。
     *
     * <p>插件在 onLoad 阶段写入，下一次启动生成世界时就会用随机种子；
     * 配合「启动前删世界」可以保证每局都是新地图。</p>
     */
    public static void emptySeed(Path serverDir, Logger logger) {
        Path properties = serverDir.resolve("server.properties");
        if (!Files.exists(properties)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(properties, StandardCharsets.ISO_8859_1);
            boolean changed = false;
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index);
                if (!line.startsWith("level-seed=")) {
                    continue;
                }
                if (!line.equals("level-seed=")) {
                    lines.set(index, "level-seed=");
                    changed = true;
                }
            }
            if (changed) {
                Files.write(properties, lines, StandardCharsets.ISO_8859_1);
                logger.info("已强制清空 server.properties 的 level-seed，下次启动会生成新地图。");
            }
        } catch (IOException exception) {
            logger.warning("清空 level-seed 失败: " + exception.getMessage());
        }
    }

    private static String readLevelName(Path properties) {
        if (!Files.exists(properties)) {
            return "world";
        }
        try {
            for (String line : Files.readAllLines(properties, StandardCharsets.ISO_8859_1)) {
                if (line.startsWith("level-name=")) {
                    String value = line.substring("level-name=".length()).trim();
                    return value.isEmpty() ? "world" : value;
                }
            }
        } catch (IOException ignored) {
            // 读不到就用默认世界名
        }
        return "world";
    }

    private static void deleteRecursively(Path path) throws IOException {
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException exception) throws IOException {
                Files.deleteIfExists(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
