# MoBoxGame-Level

MoBoxGame 系列 Spigot 1.8.8 积分与等级插件。

## 功能

- MySQL 持久化玩家积分、等级和积分流水。
- 游戏插件通过公开 API 加扣分，使用幂等键避免比赛重复结算。
- 固定等级规则、升级提示和积分/等级排行榜。
- `/points`、`/level`、`/leveladmin` 命令。
- 文件化等级奖励，使用数据库唯一领取记录防止重复领取。
- 配置和消息均带中文注释，不使用 Redis。
- 运行时依赖共享 `MoBoxGame-Lib` 插件；Level JAR 只内嵌 MySQL JDBC 驱动，不打包任何 Lib 或 SnakeYAML 类。

## 构建

工作区本地 Maven 仓库由主线程安装 Lib 后位于 `..\.m2repo`。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

或直接执行：

```powershell
.\mvnw.cmd -B "-Dmaven.repo.local=D:/CodeX/Projects/MoBoxGames/.m2repo" clean package
```

产物：`target\MoBoxGame-Level.jar`。

## 部署

1. 将 `MoBoxGame-Lib-Spigot-*.jar` 放入 Spigot 1.8.8 服务器的 `plugins` 目录。
2. 将 `MoBoxGame-Level.jar` 放入同一 `plugins` 目录。
3. 启动一次服务器，生成 `plugins/MoBoxGame-Lib/config.yml`、`plugins/MoBoxGame-Level/config.yml` 与 `messages.yml`。
4. 修改 Level 的 MySQL 连接配置；共享 Lib 的 `server-id` 在 `plugins/MoBoxGame-Lib/config.yml` 维护。
5. 重启服务器，插件会自动检查并创建三张表。
6. 在 Level 的 `config.yml` 中启用或新增等级奖励。

数据库表默认名：

- `moboxgame_level_players`
- `moboxgame_level_transactions`
- `moboxgame_level_reward_claims`

## 命令

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/points` | 查看自己的积分和等级 | 默认可用 |
| `/points <玩家>` | 查看在线玩家积分 | `moboxgame.level.points.other` |
| `/points top [页码]` | 积分排行榜 | 默认可用 |
| `/level` | 查看等级进度与可领取奖励数 | 默认可用 |
| `/level claim` | 领取所有符合条件的等级奖励 | 默认可用 |
| `/level top [页码]` | 等级排行榜 | 默认可用 |
| `/leveladmin add <玩家> <数量> [幂等键]` | 增加积分 | `moboxgame.level.admin` |
| `/leveladmin take <玩家> <数量> [幂等键]` | 扣除积分，不允许负余额 | `moboxgame.level.admin` |
| `/leveladmin set <玩家> <积分> [幂等键]` | 设置积分 | `moboxgame.level.admin` |
| `/leveladmin reload` | 重载配置与消息 | `moboxgame.level.admin` |
| `/leveladmin resetreward <玩家> <等级>` | 重置奖励领取记录 | `moboxgame.level.admin` |

## 公开 API

通过 Bukkit 服务管理器获取：

```java
org.moboxmc.MoBoxGame.Level.API.MoBoxGameLevelApi api =
        Bukkit.getServicesManager().load(org.moboxmc.MoBoxGame.Level.API.MoBoxGameLevelApi.class);
```

异步结算示例：

```java
String key = "bedwars:" + matchId + ":" + player.getUniqueId();
api.changePointsAsync(player.getUniqueId(), player.getName(), 120L, key,
        "BedWars 胜利结算", "MoBoxGame-BedWars", new PointChangeCallback() {
            @Override
            public void onResult(PointChangeResult result) {
                // 回调在数据库线程执行，不可直接操作 Bukkit 世界或实体
            }

            @Override
            public void onFailure(Throwable throwable) {
                // 记录日志并按业务策略重试
            }
        });
```

同一 `transactionKey` 重复提交只会生效一次。游戏插件应使用 `游戏名:比赛ID:玩家UUID` 这类稳定键。

> 破坏性变更：公开 API 包已从 `org.moboxmc.MoBoxGame.Level.api` 改为 `org.moboxmc.MoBoxGame.Level.API`。消费者应通过 `ServicesManager` 获取接口，不要强转插件主类。

## 文档

- 总体规划：`../Plan/总体开发规划.md`
- 本插件开发文档：`../Plan/MoBoxGame-Level-开发文档.md`
## GitHub Actions 自动构建

- push / pull request：自动执行 Maven 构建、测试，并校验 JAR 不包含 `org/moboxmc/MoBoxGame/Lib/**` 与 `org/yaml/snakeyaml/**`。
- 推送 `v*` 标签：自动构建并创建 GitHub Release，附加 JAR 和 SHA256SUMS.txt。

