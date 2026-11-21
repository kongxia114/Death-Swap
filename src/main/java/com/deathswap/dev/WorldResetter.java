package com.deathswap.dev;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * 开发用：删除测试服的世界目录并清空种子。
 *
 * <p>由 Maven 在 {@code package} 阶段调用，保证每次 IDEA 点 Run
 * 都会生成一张新地图。如果对应的 Paper 服务端正在运行，则自动跳过，
 * 避免把正在使用的地图删掉。</p>
 */
public final class WorldResetter {

    private static final List<String> SERVERS = List.of("1.20.1", "26.3");
    private static final List<String> WORLDS = List.of("world", "world_nether", "world_the_end");

    private WorldResetter() {
    }

    public static void main(String[] args) {
        Path root = Paths.get(args.length > 0 ? args[0] : ".").toAbsolutePath().normalize();
        for (String server : SERVERS) {
            reset(root.resolve("run").resolve(server));
        }
    }

    private static void reset(Path serverDir) {
        if (!Files.isDirectory(serverDir)) {
            return;
        }

        Path paperJar = serverDir.resolve("paper.jar");
        if (isServerRunning(paperJar)) {
            System.out.println("[DeathSwap] " + serverDir.getFileName()
                    + " 服务端正在运行，跳过地图重置");
            return;
        }

        for (String name : WORLDS) {
            Path world = serverDir.resolve(name);
            if (!Files.exists(world)) {
                continue;
            }
            try {
                deleteRecursively(world);
                System.out.println("[DeathSwap] 已删除 " + world);
            } catch (IOException exception) {
                System.out.println("[DeathSwap] 删除失败 " + world + ": " + exception.getMessage());
            }
        }

        resetSeed(serverDir.resolve("server.properties"));
    }

    /**
     * 世界被删掉后，把插件数据目录里的音乐数据包放回 world/datapacks，
     * 这样服务端启动时（早于插件加载）就能扫描到。
     */
    private static void installDatapacks(Path serverDir) {
        Path source = serverDir.resolve("plugins").resolve("DeathSwap").resolve("datapacks");
        if (!Files.isDirectory(source)) {
            return;
        }
        Path targetDir = serverDir.resolve("world").resolve("datapacks");
        try {
            Files.createDirectories(targetDir);
            try (var files = Files.list(source)) {
                for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".zip")).toList()) {
                    Files.copy(file, targetDir.resolve(file.getFileName()),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    System.out.println("[DeathSwap] 已安装音乐数据包 " + file.getFileName());
                }
            }
        } catch (IOException exception) {
            System.out.println("[DeathSwap] 安装音乐数据包失败: " + exception.getMessage());
        }
    }

    private static boolean isServerRunning(Path paperJar) {
        String needle = paperJar.toString();
        String directory = paperJar.getParent().toString();
        return ProcessHandle.allProcesses()
                .filter(ProcessHandle::isAlive)
                .map(handle -> handle.info().commandLine().orElse(""))
                .anyMatch(command -> command.contains(needle)
                        || (command.contains("paper.jar") && command.contains(directory)));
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

    /**
     * 清空 level-seed，让服务端重新随机生成种子。
     * 用 ISO-8859-1 读写是为了原样保留其他字节（例如中文 MOTD）。
     */
    private static void resetSeed(Path properties) {
        if (!Files.exists(properties)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(properties, StandardCharsets.ISO_8859_1);
            List<String> updated = new ArrayList<>(lines.size());
            boolean changed = false;
            for (String line : lines) {
                if (line.startsWith("level-seed=")) {
                    updated.add("level-seed=");
                    changed = true;
                } else {
                    updated.add(line);
                }
            }
            Files.write(properties, updated, StandardCharsets.ISO_8859_1);
            if (changed) {
                System.out.println("[DeathSwap] 已清空 " + properties.getFileName() + " 的 level-seed");
            }
        } catch (IOException exception) {
            System.out.println("[DeathSwap] 重置种子失败: " + exception.getMessage());
        }
    }
}
