package org.moboxmc.MoBoxGame.Level.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;

/**
 * 插件运行期只读配置。
 */
public final class LevelSettings {
    private final String serverId;
    private final boolean rewardAutoClaim;
    private final int leaderboardPageSize;
    private final int leaderboardMaxSize;
    private final DatabaseSettings databaseSettings;

    private LevelSettings(String serverId,boolean rewardAutoClaim,int leaderboardPageSize,int leaderboardMaxSize,
                          DatabaseSettings databaseSettings) {
        this.serverId = serverId;
        this.rewardAutoClaim = rewardAutoClaim;
        this.leaderboardPageSize = leaderboardPageSize;
        this.leaderboardMaxSize = leaderboardMaxSize;
        this.databaseSettings = databaseSettings;
    }

    public static LevelSettings load(Config config) {
        String serverId = config.getString("server-id","level-1");
        if (serverId == null || serverId.trim().isEmpty()) {
            throw new IllegalArgumentException("server-id 不能为空");
        }
        int maxSize = Math.max(1,config.getInt("command.leaderboard-max-size",50));
        int pageSize = Math.max(1,config.getInt("command.leaderboard-page-size",10));
        if (pageSize > maxSize) {
            pageSize = maxSize;
        }
        return new LevelSettings(serverId.trim(),
                config.getBoolean("rewards.auto-claim",false),
                pageSize,
                maxSize,
                DatabaseSettings.load(config));
    }

    public String getServerId() {
        return serverId;
    }

    public boolean isRewardAutoClaim() {
        return rewardAutoClaim;
    }

    public int getLeaderboardPageSize() {
        return leaderboardPageSize;
    }

    public int getLeaderboardMaxSize() {
        return leaderboardMaxSize;
    }

    public DatabaseSettings getDatabaseSettings() {
        return databaseSettings;
    }
}