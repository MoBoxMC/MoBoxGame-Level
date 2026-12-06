package org.moboxmc.MoBoxGame.Level.api;

import java.util.UUID;

/**
 * 排行榜条目。
 */
public final class LeaderboardEntry {
    private final int rank;
    private final UUID playerId;
    private final String playerName;
    private final long points;
    private final int level;

    public LeaderboardEntry(int rank,UUID playerId,String playerName,long points,int level) {
        this.rank = rank;
        this.playerId = playerId;
        this.playerName = playerName == null ? "" : playerName;
        this.points = points;
        this.level = level;
    }

    public int getRank() {
        return rank;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public long getPoints() {
        return points;
    }

    public int getLevel() {
        return level;
    }
}