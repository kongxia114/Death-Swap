# 死亡互换 DeathSwap

Paper / Spigot 小游戏插件：自动开局、随机分散、定时交换位置、淘汰观战、结算重启。
同一份 jar 同时兼容 **1.20.1 ~ 26.3**，编译基线为 1.20.1 API。

> 完整开发文档（构建、代码结构、实现细节）：[docs/详细说明.md](docs/详细说明.md)

---

## 0. 仓库结构

| 路径 | 说明 |
| --- | --- |
| `src/` | 插件源码 |
| `pom.xml` | Maven 构建配置 |
| `libs/TAB-6.2.1.jar` | TAB 编译期依赖（观战 TAB 隐藏用） |
| `docs/详细说明.md` | 完整开发文档 |
| `.打包/` | 本地测试服、发布包、杂物（已在 `.gitignore` 忽略，不入库） |

> 仓库只保留代码与构建所需文件；服务端 jar、地图、zip、ISO 等都在 `.打包/` 下，不会提交。

---

## 1. 环境变量与运行环境

| 项目 | 说明 |
| --- | --- |
| `JAVA_HOME` | 启动脚本优先使用它找 Java；没设时按 `PATH` → 常见安装目录查找 |
| Java 版本 | 1.20.x 服务端：**Java 17+**；26.x 服务端：**Java 25** |
| 内存参数 | 脚本默认 `-Xms1G -Xmx2G`，按机器改大（建议 2G~4G） |
| 服务端 | Paper / Spigot **1.20.1 ~ 26.3**（`api-version: 1.20`） |
| 编码 | 统一加 `-Dfile.encoding=UTF-8`，避免中文乱码 |
| 可选插件 | PlaceholderAPI（变量）、TAB（观战隐藏）、ViaVersion + ViaBackwards（旧客户端） |

> 1.20.1 用 Java 17 即可；26.3 必须 Java 25。以最低版本 API 编译，向上兼容已知 26.3 可用。

---

## 2. 指令与权限

`/deathswap` 与 `/ds` 完全等价（两个独立注册的指令）。

| 指令 | 说明 | 权限 |
| --- | --- | --- |
| `/ds help` | 查看帮助 | `deathswap.use`（默认所有人） |
| `/ds status` | 查看状态（人数、参与者、倒计时） | `deathswap.use` |
| `/ds start` | 跳过等待，立即开始一局 | `deathswap.admin`（默认 OP） |
| `/ds stop` | 强制结束当前一局 | `deathswap.admin` |
| `/ds reload` | 热重载 `config.yml` / `messages.yml` | `deathswap.admin` |
| `/ds test ...` | GM 测试菜单（见下） | `deathswap.admin` |

### GM 测试指令（`deathswap.admin`）

| 指令 | 作用 |
| --- | --- |
| `/ds test help` | 显示 GM 测试菜单 |
| `/ds test swap` | 立即触发一次位置交换 |
| `/ds test swapcd <秒>` | 减少距离下次交换的倒计时 |
| `/ds test eliminate <玩家>` | 直接淘汰指定玩家（进观战） |
| `/ds test revive <玩家>` | 让观战者复活并重新加入对局（随机落点） |
| `/ds test grace` | 立即结束开局准备时间，开启 PVP |
| `/ds test wait <秒>` | 减少等待期 / 开局倒计时剩余时间 |
| `/ds test title <start\|victory\|eliminated>` | 预览对应屏幕标题（帧动画） |

---

## 3. 配置（YML）

插件数据目录：`plugins/DeathSwap/`

- `config.yml`：玩法、计分板、观战、音乐、世界重置等
- `messages.yml`：聊天/标题文案，支持 `&` 颜色码与 `&#RRGGBB`

### config.yml 常用项

| 节点 | 默认 | 说明 |
| --- | --- | --- |
| `auto-start.enabled` | `true` | 是否启用人数自动开局 |
| `auto-start.min-players` | `3` | 进入等待/开局所需人数 |
| `auto-start.fast-start-players` | `5` | 满这个人数直接进入倒计时 |
| `auto-start.waiting-seconds` | `90` | 等待玩家加入时长 |
| `auto-start.countdown-seconds` | `15` | 开局倒计时秒数 |
| `auto-start.cooldown-seconds` | `60` | 两局之间最短间隔 |
| `game.swap-interval-seconds` | `300` | 两次交换的间隔（秒） |
| `game.swap-interval-random` | `false` | 是否在 min~max 之间随机间隔 |
| `game.swap-warning-seconds` | `5` | 交换前警告秒数 |
| `game.interval-decay.enabled` | `true` | 交换次数越多间隔越短 |
| `game.interval-decay.step-seconds` | `15` | 每次交换后减少的秒数 |
| `game.interval-decay.min-seconds` | `60` | 间隔下限（不会低于 10 秒） |
| `game.swap-protection-seconds` | `0` | 交换后无伤保护（0 = 传送后立刻可受伤） |
| `game.pvp-grace-seconds` | `90` | 开局准备期，期间禁止 PvP |
| `game.spread.min-radius` / `max-radius` | `300` / `1200` | 开局分散半径区间 |
| `game.fix-weather` | `true` | 开局固定白天/晴天 |
| `border.waiting-size` | `10` | 等待期世界边界大小 |
| `border.game-min-size` / `game-max-size` | `3000` / `5000` | 开局随机边界范围 |
| `scoreboard.enabled` | `true` | 是否显示侧边栏 |
| `scoreboard.max-players` | `15` | 计分板「xx/15」的分母 |
| `scoreboard.server-domain` | `mc.minecraft.net` | 计分板底部服务器域名 |
| `scoreboard.lines` | 内置模板 | 计分板模板，支持 `{players}` `{alive}` `{status}` 等 |
| `scoreboard.title-animation.enabled` | `true` | 标题帧动画开关 |
| `scoreboard.title-animation.interval-ticks` | `4` | 每帧停留 tick |
| `titles.start/victory/eliminated` | 内置文案 | 开局/胜利/淘汰屏幕标题（`title` 可写帧列表） |
| `overstats.enabled` | `true` | 对局结束结算块开关 |
| `overstats.message` | 内置模板 | 结算块内容（`{winner}` `{players}` 等） |
| `music.enabled` | `true` | 交换倒计时音乐开关 |
| `music.volume` | `1.0` | 音乐音量 |
| `music.lead-seconds` | `6` | 交换前多少秒开始播放 |
| `protection.block-break-before-start` | `true` | 开局前禁止破坏方块 |
| `protection.pvp-before-start` | `true` | 开局前禁止玩家 PvP |
| `celebration.fireworks` | `5` | 冠军附近烟花数量（0 = 关闭） |
| `restart.enabled` | `true` | 对局结束后是否自动重启 |
| `restart.countdown-seconds` | `15` | 重启倒计时 |
| `restart.command` | 空 | 结束指令；空 = 直接关服，由脚本重新拉起 |
| `spectator.items` | `true` | 死亡后是否发观战物品 |
| `spectator.teleporter.slot` | `1` | 传送指南针槽位（1-9） |
| `spectator.lobby.slot` | `9` | 返回大厅物品槽位（1-9） |
| `spectator.lobby.server` | 空 | 返回大厅的 BungeeCord 子服名 |
| `spectator.lobby.command` | 空 | 备用控制台指令，`{player}` 替换玩家名 |
| `bungee.enabled` | `true` | 是否开启 BungeeCord 状态查询 |
| `bungee.status-channel` | `deathswap:status` | 状态查询通道 |
| `bungee.reply-server` | 空 | 状态回复转发的子服；空 = 原路回复 |
| `world.reset-on-start` | `true` | 每次启动前重置主世界/下界/末地 |
| `world.force-empty-seed` | `true` | 强制清空 `level-seed`，保证下一局新图 |
| `general.debug` | `false` | 控制台调试日志 |

### messages.yml

所有聊天、标题、计分板文案都在这里；改完执行 `/ds reload` 生效。
支持 `&` 颜色码、`&#RRGGBB` 十六进制颜色和 `{变量}` 占位符。

---

## 4. 快速部署

1. 把 `DeathSwap.jar` 放进 `plugins/`
2. 启动服务端（首次会自动生成 `plugins/DeathSwap/config.yml` 和 `messages.yml`）
3. 按需改配置，`/ds reload` 或重启
4. 在线满 3 人自动进入等待/开局

### 启动脚本行为（Windows / Linux）

- 自动寻找 Java：`JAVA_HOME` → `PATH` → 常见安装目录
- 按服务端版本校验 Java：`paper.jar` 要求 17，`26.3-paper.jar` 要求 25
- 服务端停止后等待 5 秒自动重启，控制台标题显示重启次数
- 默认内存 `-Xms1G -Xmx2G`，按机器调整

> 对局结束后插件默认关闭服务端，由启动脚本重新拉起；
> 配合 `world.reset-on-start` 实现每局新地图。

---

## 5. 一局流程

1. **等待**：满 3 人进入等待期（默认 90 秒），可继续进人
2. **倒计时**：等待结束或满 5 人直接 15 秒倒计时
3. **分散**：随机远距离传送、清空背包/效果、固定白天
4. **准备期**：默认 90 秒禁止 PvP（`game.pvp-grace-seconds`）
5. **交换循环**：每 300 秒交换一次位置，交换前 6 秒播放音乐
   - 每人一定会换到别人的位置，不会留在原地
   - 交换次数越多，间隔逐步收紧（默认每次 -15 秒，最低 60）
6. **淘汰**：死亡即出局，自动进入观战
7. **结算**：剩余不足 2 人结束，广播前三名 + 结算块，放烟花
8. **重启**：15 秒倒计时后重启/关服，由脚本重新拉起并重置地图

---

## 6. 观战模式

死亡后自动进入观战（冒险模式 + 飞行 + 隐身 + 无碰撞）：

- 槽位 1：**传送指南针**，右键打开存活玩家列表并传送
- 槽位 9：**返回大厅**，通过 BungeeCord 子服或控制台指令返回
- 存活玩家的 TAB 列表里不显示观战者（装了 TAB 时通过 VanishIntegration 隐藏）

配置见 `spectator.*`，物品名称/lore 可在 `config.yml` 单独改。

---

## 7. PlaceholderAPI 变量

装了 PlaceholderAPI 后自动注册：

| 变量 | 说明 |
| --- | --- |
| `%deathswap_state%` | 中文状态（空闲 / 倒计时 / 进行中） |
| `%deathswap_state_id%` | 原始状态名 |
| `%deathswap_online%` / `%deathswap_players%` | 在线人数 |
| `%deathswap_max%` | 最大人数 |
| `%deathswap_participants%` | 本局参与者数量 |
| `%deathswap_countdown%` | 开局倒计时剩余秒数 |
| `%deathswap_restart%` | 重启倒计时剩余秒数 |
| `%deathswap_next_start%` | 下一局自动开局剩余秒数 |
| `%deathswap_running%` | 是否对局中 |

---

## 8. BungeeCord 状态接口

给前端大厅的 CD 菜单查询本服状态。

- 通道：`deathswap:status`（`bungee.status-channel`）
- 请求：UTF-8 字符串 `STATUS`
- 回复：`state=...;online=...;max=...;participants=...;countdown=...`
- 可选：`bungee.reply-server` 指定转发目标子服

---

## 9. 构建（开发）

```bash
mvn -B package
```

产物：`target/DeathSwap-1.0.0.jar`，复制到服务端 `plugins/` 即可。

- 编译基线：Spigot API 1.20.1，`--release 17`
- 只使用 `org.bukkit.*` 公共 API，不调用 Paper 专有类
- IDEA 可直接打开项目；测试服、启动脚本与发布包统一放在 `.打包/`（不入库）

### 自动发布（GitHub Actions）

`.github/workflows/release.yml` 会在以下情况自动构建并发布 Release：

- 推送 `v*` 标签（如 `v1.0.0`）
- 或手动运行 `Build and Release` workflow（可填任意 tag）

发布内容：`target/DeathSwap-*.jar`，同时上传一份 workflow artifact。

更详细的构建、代码结构和实现说明见 [docs/详细说明.md](docs/详细说明.md)。
