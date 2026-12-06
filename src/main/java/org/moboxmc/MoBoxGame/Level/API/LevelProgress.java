package org.moboxmc.MoBoxGame.Level.API;

/**
 * 玩家等级进度快照。
 */
public final class LevelProgress {
    private final int level;
    private final long points;
    private final long levelStartPoints;
    private final int nextLevel;
    private final long nextLevelPoints;
    private final long pointsToNextLevel;
    private final int percent;

    public LevelProgress(int level,long points,long levelStartPoints,int nextLevel,
                         long nextLevelPoints,long pointsToNextLevel,int percent) {
        this.level = level;
        this.points = points;
        this.levelStartPoints = levelStartPoints;
        this.nextLevel = nextLevel;
        this.nextLevelPoints = nextLevelPoints;
        this.pointsToNextLevel = pointsToNextLevel;
        this.percent = percent;
    }

    public int getLevel() {
        return level;
    }

    public long getPoints() {
        return points;
    }

    public long getLevelStartPoints() {
        return levelStartPoints;
    }

    public int getNextLevel() {
        return nextLevel;
    }

    public long getNextLevelPoints() {
        return nextLevelPoints;
    }

    public long getPointsToNextLevel() {
        return pointsToNextLevel;
    }

    public int getPercent() {
        return percent;
    }
}