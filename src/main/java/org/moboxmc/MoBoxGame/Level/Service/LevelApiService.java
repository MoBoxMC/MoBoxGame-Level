package org.moboxmc.MoBoxGame.Level.Service;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Level.MoBoxGameLevel;
import org.moboxmc.MoBoxGame.Level.API.LeaderboardEntry;
import org.moboxmc.MoBoxGame.Level.API.LevelProgress;
import org.moboxmc.MoBoxGame.Level.API.MoBoxGameLevelApi;
import org.moboxmc.MoBoxGame.Level.API.PointAccount;
import org.moboxmc.MoBoxGame.Level.API.PointChangeCallback;
import org.moboxmc.MoBoxGame.Level.API.PointChangeResult;
import org.moboxmc.MoBoxGame.Level.API.PointsException;
import org.moboxmc.MoBoxGame.Level.Level.LevelCalculator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * MoBoxGame-Level 公开 API 的独立实现。
 *
 * 主类只负责创建与注册本服务；游戏插件应通过 Bukkit ServicesManager 获取接口。
 */
public final class LevelApiService implements MoBoxGameLevelApi {
    private final MoBoxGameLevel plugin;
    private final PointsService pointsService;
    private final LevelCalculator calculator;

    public LevelApiService(MoBoxGameLevel plugin,PointsService pointsService,LevelCalculator calculator) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件不能为空");
        }
        if (pointsService == null) {
            throw new IllegalArgumentException("积分服务不能为空");
        }
        if (calculator == null) {
            throw new IllegalArgumentException("等级计算器不能为空");
        }
        this.plugin = plugin;
        this.pointsService = pointsService;
        this.calculator = calculator;
    }

    @Override
    public String getApiVersion() {
        return API_VERSION;
    }

    @Override
    public LevelProgress getProgress(long points) {
        return calculator.progress(points);
    }

    @Override
    public PointAccount getAccount(UUID playerId) throws PointsException {
        return pointsService.getAccount(playerId);
    }

    @Override
    public PointChangeResult changePoints(UUID playerId,String playerName,long amount,String transactionKey,
                                          String reason,String source) throws PointsException {
        PointChangeResult result = pointsService.changePoints(playerId,playerName,amount,
                transactionKey,reason,source);
        afterPointChange(result);
        return result;
    }

    @Override
    public PointChangeResult setPoints(UUID playerId,String playerName,long targetPoints,String transactionKey,
                                       String reason,String source) throws PointsException {
        PointChangeResult result = pointsService.setPoints(playerId,playerName,targetPoints,
                transactionKey,reason,source);
        afterPointChange(result);
        return result;
    }

    @Override
    public void changePointsAsync(final UUID playerId,final String playerName,final long amount,
                                  final String transactionKey,final String reason,final String source,
                                  final PointChangeCallback callback) {
        if (callback == null) {
            throw new IllegalArgumentException("回调不能为空");
        }
        ExecutorService executor = plugin.getDatabaseExecutor();
        if (executor == null || plugin.isShuttingDown()) {
            callback.onFailure(new IllegalStateException("插件尚未完成初始化或正在停用"));
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                PointChangeResult result;
                try {
                    result = changePoints(playerId,playerName,amount,transactionKey,reason,source);
                } catch (Exception exception) {
                    callback.onFailure(exception);
                    return;
                }
                try {
                    callback.onResult(result);
                } catch (Exception exception) {
                    plugin.getLibLogger().error("积分异步回调执行异常",exception);
                }
            }
        });
    }

    @Override
    public List<LeaderboardEntry> getLeaderboard(int limit) throws PointsException {
        return pointsService.getLeaderboard(limit);
    }

    @Override
    public List<LeaderboardEntry> getLeaderboard(int limit,int offset) throws PointsException {
        return pointsService.getLeaderboard(limit,offset);
    }

    private void afterPointChange(PointChangeResult result) {
        if (result == null || !result.isApplied()) {
            return;
        }
        final PointAccount before = result.getAccountBefore();
        final PointAccount after = result.getAccountAfter();
        if (before == null || after == null || after.getLevel() <= before.getLevel()) {
            return;
        }
        final UUID playerId = after.getPlayerId();
        final String playerName = after.getPlayerName();
        plugin.runSync(new Runnable() {
            @Override
            public void run() {
                Player player = Bukkit.getPlayer(playerId);
                if (player == null) {
                    return;
                }
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("player",playerName);
                placeholders.put("old_level",String.valueOf(before.getLevel()));
                placeholders.put("new_level",String.valueOf(after.getLevel()));
                player.sendMessage(plugin.message("level.level-up",placeholders));
            }
        });
        if (plugin.getSettings().isRewardAutoClaim()) {
            final ExecutorService executor = plugin.getDatabaseExecutor();
            if (executor != null && !plugin.isShuttingDown()) {
                final int level = after.getLevel();
                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        plugin.getRewardService().claimEligible(playerId,playerName,level,false);
                    }
                });
            }
        }
    }
}