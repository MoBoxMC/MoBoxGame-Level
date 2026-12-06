package org.moboxmc.MoBoxGame.Level.api;

import java.util.List;
import java.util.UUID;

/**
 * MoBoxGame-Level 公开积分 API。
 *
 * 同步方法会访问 MySQL，游戏插件应在线程池或异步任务中调用。
 * 所有积分变更必须提供稳定、唯一的幂等键；同一比赛重复结算不会重复入账。
 */
public interface MoBoxGameLevelApi {
    String API_VERSION = "1.0";

    String getApiVersion();

    LevelProgress getProgress(long points);

    PointAccount getAccount(UUID playerId) throws PointsException;

    PointChangeResult changePoints(UUID playerId,String playerName,long amount,String transactionKey,
                                   String reason,String source) throws PointsException;

    PointChangeResult setPoints(UUID playerId,String playerName,long targetPoints,String transactionKey,
                                String reason,String source) throws PointsException;

    void changePointsAsync(UUID playerId,String playerName,long amount,String transactionKey,
                           String reason,String source,PointChangeCallback callback);

    List<LeaderboardEntry> getLeaderboard(int limit) throws PointsException;

    List<LeaderboardEntry> getLeaderboard(int limit,int offset) throws PointsException;
}