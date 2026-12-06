package org.moboxmc.MoBoxGame.Level.API;

import java.util.UUID;

/**
 * 玩家积分账户快照。
 */
public final class PointAccount {
    private final UUID playerId;
    private final String playerName;
    private final long points;
    private final int level;
    private final long updatedAt;

    public PointAccount(UUID playerId,String playerName,long points,int level,long updatedAt) {
        this.playerId = playerId;
        this.playerName = playerName == null ? "" : playerName;
        this.points = points;
        this.level = level;
        this.updatedAt = updatedAt;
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

    public long getUpdatedAt() {
        return updatedAt;
    }
}