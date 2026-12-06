package org.moboxmc.MoBoxGame.Level.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;

/**
 * 插件运行期只读配置。
 */
public final class LevelSettings {
    private final boolean rewardAutoClaim;
    private final int leaderboardPageSize;
    private final int leaderboardMaxSize;
    private final DatabaseSettings databaseSettings;

    private LevelSettings(boolean rewardAutoClaim,int leaderboardPageSize,int leaderboardMaxSize,
                          DatabaseSettings databaseSettings) {
        this.rewardAutoClaim = rewardAutoClaim;
        this.leaderboardPageSize = leaderboardPageSize;
        this.leaderboardMaxSize = leaderboardMaxSize;
        this.databaseSettings = databaseSettings;
    }

    public static LevelSettings load(Config config) {
        int maxSize = Math.max(1,config.getInt("command.leaderboard-max-size",50));
        int pageSize = Math.max(1,config.getInt("command.leaderboard-page-size",10));
        if (pageSize > maxSize) {
            pageSize = maxSize;
        }
        return new LevelSettings(
                config.getBoolean("rewards.auto-claim",false),
                pageSize,
                maxSize,
                DatabaseSettings.load(config));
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