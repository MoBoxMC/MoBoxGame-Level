package org.moboxmc.MoBoxGame.Level.Reward;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Level.MoBoxGameLevel;
import org.moboxmc.MoBoxGame.Level.API.PointsException;
import org.moboxmc.MoBoxGame.Level.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Level.Database.RewardRepository;
import org.moboxmc.MoBoxGame.Lib.Config.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * 等级奖励领取与控制台命令发放。
 */
public final class RewardService {
    private final MoBoxGameLevel plugin;
    private final RewardRepository repository;
    private final ExecutorService databaseExecutor;
    private volatile Map<Integer,RewardDefinition> definitions;

    public RewardService(MoBoxGameLevel plugin,RewardRepository repository,ExecutorService databaseExecutor,
                         Config config) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件不能为空");
        }
        if (repository == null) {
            throw new IllegalArgumentException("奖励记录仓库不能为空");
        }
        if (databaseExecutor == null) {
            throw new IllegalArgumentException("数据库线程池不能为空");
        }
        this.plugin = plugin;
        this.repository = repository;
        this.databaseExecutor = databaseExecutor;
        reload(config);
    }

    public void reload(Config config) {
        this.definitions = RewardDefinition.loadAll(config);
    }

    public RewardDefinition getDefinition(int level) {
        return definitions.get(level);
    }

    public boolean hasDefinition(int level) {
        return definitions.containsKey(level);
    }

    public List<Integer> getRewardLevels() {
        List<Integer> levels = new ArrayList<Integer>(definitions.keySet());
        Collections.sort(levels);
        return levels;
    }

    public int countClaimable(UUID playerId,int currentLevel) throws PointsException {
        Set<Integer> claimed = repository.getClaimedLevels(playerId);
        int count = 0;
        for (RewardDefinition definition : definitions.values()) {
            if (definition.isEnabled() && definition.getLevel() <= currentLevel
                    && !claimed.contains(definition.getLevel())) {
                count++;
            }
        }
        return count;
    }

    public void claimEligible(final UUID playerId,final String playerName,final int currentLevel) {
        claimEligible(playerId,playerName,currentLevel,true);
    }

    public void claimEligible(final UUID playerId,final String playerName,final int currentLevel,
                                final boolean notifyWhenEmpty) {
        if (Bukkit.getPlayer(playerId) == null) {
            return;
        }
        try {
            final List<RewardDefinition> rewards = findRewardsToClaim(playerId,currentLevel);
            if (rewards.isEmpty()) {
                if (!notifyWhenEmpty) {
                    return;
                }
                plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        Player player = Bukkit.getPlayer(playerId);
                        if (player != null) {
                            player.sendMessage(plugin.message("level.claim-none"));
                        }
                    }
                });
                return;
            }
            plugin.runSync(new Runnable() {
                @Override
                public void run() {
                    grantOnMainThread(playerId,playerName,rewards);
                }
            });
        } catch (PointsException e) {
            plugin.getLibLogger().error("读取可领取等级奖励失败：" + playerId,e);
            plugin.sendPlayerLater(playerId,"general.database-error");
        }
    }

    public void resetClaim(final UUID playerId,final int rewardLevel) throws PointsException {
        repository.resetClaim(playerId,rewardLevel);
    }

    private List<RewardDefinition> findRewardsToClaim(UUID playerId,int currentLevel)
            throws PointsException {
        Set<Integer> claimed = repository.getClaimedLevels(playerId);
        List<RewardDefinition> candidates = new ArrayList<RewardDefinition>();
        for (RewardDefinition definition : definitions.values()) {
            if (definition.isEnabled() && definition.getLevel() <= currentLevel
                    && !claimed.contains(definition.getLevel())) {
                candidates.add(definition);
            }
        }
        Collections.sort(candidates,new Comparator<RewardDefinition>() {
            @Override
            public int compare(RewardDefinition left,RewardDefinition right) {
                return left.getLevel() < right.getLevel() ? -1 : (left.getLevel() == right.getLevel() ? 0 : 1);
            }
        });
        List<RewardDefinition> claimedNow = new ArrayList<RewardDefinition>();
        long now = System.currentTimeMillis();
        for (RewardDefinition definition : candidates) {
            if (repository.tryBeginClaim(playerId,definition.getLevel(),now)) {
                claimedNow.add(definition);
            }
        }
        return claimedNow;
    }

    private void grantOnMainThread(UUID playerId,String playerName,List<RewardDefinition> rewards) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            markFailed(playerId,rewards);
            return;
        }
        int successCount = 0;
        for (RewardDefinition reward : rewards) {
            boolean success = dispatchCommands(player,reward);
            final UUID targetId = playerId;
            final int rewardLevel = reward.getLevel();
            final String status = success ? RewardRepository.STATUS_GRANTED : RewardRepository.STATUS_FAILED;
            databaseExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        repository.finishClaim(targetId,rewardLevel,status,System.currentTimeMillis());
                    } catch (PointsException e) {
                        plugin.getLibLogger().error("更新等级奖励状态失败：" + targetId + " Lv." + rewardLevel,e);
                    }
                }
            });
            if (success) {
                successCount++;
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("reward",reward.getName());
                placeholders.put("level",String.valueOf(reward.getLevel()));
                placeholders.put("player",playerName);
                player.sendMessage(plugin.message(reward.getMessageKey(),placeholders));
            } else {
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("reward",reward.getName());
                placeholders.put("level",String.valueOf(reward.getLevel()));
                player.sendMessage(plugin.message("level.reward-failed",placeholders));
            }
        }
        Map<String,Object> summary = new LinkedHashMap<String,Object>();
        summary.put("count",String.valueOf(successCount));
        player.sendMessage(plugin.message("level.claim-summary",summary));
    }

    private boolean dispatchCommands(Player player,RewardDefinition reward) {
        boolean success = true;
        for (String rawCommand : reward.getCommands()) {
            if (rawCommand == null || rawCommand.trim().isEmpty()) {
                continue;
            }
            String command = rawCommand.trim();
            if (command.startsWith("/")) {
                command = command.substring(1);
            }
            command = command.replace("{player}",player.getName())
                    .replace("{uuid}",player.getUniqueId().toString())
                    .replace("{level}",String.valueOf(reward.getLevel()));
            try {
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(),command)) {
                    success = false;
                    plugin.getLogger().warning("等级奖励命令返回失败：Lv." + reward.getLevel() + " /" + command);
                }
            } catch (RuntimeException e) {
                success = false;
                plugin.getLibLogger().error("执行等级奖励命令异常：Lv." + reward.getLevel() + " /" + command,e);
            }
        }
        return success;
    }

    private void markFailed(UUID playerId,List<RewardDefinition> rewards) {
        for (final RewardDefinition reward : rewards) {
            databaseExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        repository.finishClaim(playerId,reward.getLevel(),
                                RewardRepository.STATUS_FAILED,System.currentTimeMillis());
                    } catch (PointsException e) {
                        plugin.getLibLogger().error("标记等级奖励失败：" + playerId + " Lv." + reward.getLevel(),e);
                    }
                }
            });
        }
    }
}