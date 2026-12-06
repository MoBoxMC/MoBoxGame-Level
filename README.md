# MoBoxGame-Level

MoBoxGame 系列 Spigot 1.8.8 积分与等级插件。

## 功能概览

- 使用 MySQL 保存玩家积分、等级和积分流水。
- 按积分自动计算等级，并在升级时提示玩家。
- 支持积分排行榜和等级排行榜。
- 支持 `/points`、`/level`、`/leveladmin` 命令。
- 支持可配置等级奖励，同一玩家同一等级只能领取一次。
- 配置、消息和奖励全部通过文件维护。

## 安装

### 环境要求

- Spigot 1.8.8
- MySQL 数据库
- 共享插件 `MoBoxGame-Lib-Spigot`

### 安装步骤

1. 将 `MoBoxGame-Lib-Spigot-*.jar` 放入服务器 `plugins` 目录。
2. 将 `MoBoxGame-Level.jar` 放入同一个 `plugins` 目录。
3. 启动一次服务器。
4. 编辑 `plugins/MoBoxGame-Level/config.yml`，填写 MySQL 连接信息。
5. 如有需要，在 `plugins/MoBoxGame-Lib/config.yml` 中设置共享 Lib 的 `server-id`。
6. 重启服务器，插件会自动检查并创建数据表。
7. 编辑等级奖励配置后，可执行 `/leveladmin reload` 重载。

默认数据表：

- `moboxgame_level_players`
- `moboxgame_level_transactions`
- `moboxgame_level_reward_claims`

数据库连接信息和表前缀修改后需要重启服务器。普通配置和消息可以通过 `/leveladmin reload` 重载。

## 积分与等级规则

0 积分对应 1 级。升级所需积分按当前等级所在区间计算：

| 当前等级 | 升到下一级所需积分 |
| --- | ---: |
| 1-10 | 100 |
| 11-30 | 500 |
| 31-100 | 1000 |
| 101 及以上 | 5000 |

关键等级边界：

| 等级 | 所需累计积分 |
| --- | ---: |
| 1 | 0 |
| 2 | 100 |
| 10 | 900 |
| 11 | 1000 |
| 30 | 10500 |
| 31 | 11000 |
| 100 | 80000 |
| 101 | 81000 |
| 102 | 86000 |

积分扣减不会产生负数余额。游戏结算使用幂等键，同一笔结算重复提交不会重复增加或扣除积分。

## 等级奖励配置

等级奖励位于 `plugins/MoBoxGame-Level/config.yml` 的 `rewards` 节点。

```yaml
rewards:
  # true：升级后自动领取符合条件的奖励
  # false：玩家需要执行 /level claim 手动领取
  auto-claim: false

  definitions:
    "10":
      enabled: true
      name: "10级礼包"
      message-key: "reward.claimed"
      commands:
        - "give {player} diamond 5"
```

配置说明：

| 配置项 | 说明 |
| --- | --- |
| `rewards.auto-claim` | `true` 时升级后自动尝试领取奖励 |
| `rewards.definitions` | 等级奖励列表，键名为奖励要求的等级 |
| `enabled` | `false` 时不会发放该奖励 |
| `name` | 奖励显示名称 |
| `message-key` | 领取成功时使用的消息键，默认 `reward.claimed` |
| `commands` | 领取成功后由控制台逐条执行的命令 |

奖励命令占位符：

| 占位符 | 替换内容 |
| --- | --- |
| `{player}` | 玩家名称 |
| `{uuid}` | 玩家 UUID |
| `{level}` | 奖励等级 |

每个玩家每个等级的奖励只能领取一次。管理员可使用 `/leveladmin resetreward <玩家> <等级>` 清除领取记录。

## 命令

`/points` 的别名是 `/pts`，`/level` 的别名是 `/lvl`。

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/points` | 查看自己的积分和等级 | 无额外权限 |
| `/points <玩家>` | 查看其他在线玩家的积分和等级 | `moboxgame.level.points.other` |
| `/points top [页码]` | 查看积分排行榜 | 无额外权限 |
| `/level` | 查看自己的等级进度和可领取奖励数量 | 无额外权限 |
| `/level claim` | 领取所有符合条件的等级奖励 | 无额外权限 |
| `/level top [页码]` | 查看等级排行榜 | 无额外权限 |
| `/leveladmin add <玩家> <数量> [幂等键]` | 增加玩家积分 | `moboxgame.level.admin` |
| `/leveladmin take <玩家> <数量> [幂等键]` | 扣除玩家积分，不允许负余额 | `moboxgame.level.admin` |
| `/leveladmin set <玩家> <积分> [幂等键]` | 设置玩家积分 | `moboxgame.level.admin` |
| `/leveladmin reload` | 重载配置和消息 | `moboxgame.level.admin` |
| `/leveladmin resetreward <玩家> <等级>` | 重置玩家指定等级的奖励领取记录 | `moboxgame.level.admin` |

管理命令未填写幂等键时，插件会自动生成一个时间戳键。

## 权限

| 权限节点 | 默认 | 说明 |
| --- | --- | --- |
| `moboxgame.level.points.other` | OP | 允许查看其他在线玩家的积分和等级 |
| `moboxgame.level.admin` | OP | 允许使用全部 `/leveladmin` 管理命令 |

权限建议通过 LuckPerms 统一维护。

## 排行榜使用

积分排行榜：

```text
/points top
/points top 2
```

等级排行榜：

```text
/level top
/level top 2
```

排行榜默认每页显示 10 条。页码从 1 开始，排行榜按积分从高到低排列。

每页数量可在 `config.yml` 中修改：

```yaml
command:
  leaderboard-page-size: 10
  leaderboard-max-size: 50
```

## 消息占位符

`messages.yml` 中的玩家提示支持以下常用占位符：

| 占位符 | 说明 |
| --- | --- |
| `{player}` | 玩家名称 |
| `{points}` | 当前积分 |
| `{level}` | 当前等级或奖励等级 |
| `{next_level}` | 下一等级 |
| `{next_at}` | 下一等级所需累计积分 |
| `{points_to_next}` | 距离下一等级还需积分 |
| `{progress}` | 当前等级进度百分比 |
| `{rank}` | 排行榜名次 |
| `{page}` | 当前排行榜页码 |
| `{next_page}` | 下一页页码 |
| `{reward}` | 奖励名称 |
| `{count}` | 奖励或处理数量 |
| `{amount}` | 积分变化数量 |
| `{old_level}` | 升级前等级 |
| `{new_level}` | 升级后等级 |

## 常见问题

### 玩家没有积分或等级数据

确认 Level 的 MySQL 配置正确、数据库可连接，并检查服务器控制台是否有数据库错误。数据库连接配置修改后需要重启服务器。

### 玩家无法查看其他玩家积分

给玩家或对应权限组添加：

```text
moboxgame.level.points.other
```

### 玩家无法领取等级奖励

检查以下内容：

1. 奖励等级是否已经达到。
2. `enabled` 是否为 `true`。
3. 该玩家是否已经领取过该等级奖励。
4. 奖励命令是否能够被控制台正常执行。

### 修改奖励后没有立即生效

执行：

```text
/leveladmin reload
```

数据库连接和表前缀修改不能通过该命令生效，需要重启服务器。

### 排行榜页码超出范围

页码从 1 开始。超出范围的页面会显示为空排行榜。

### 如何重新测试等级奖励

先确认玩家当前等级已经达到奖励等级，再执行：

```text
/leveladmin resetreward <玩家> <等级>
```

随后让玩家执行 `/level claim`。