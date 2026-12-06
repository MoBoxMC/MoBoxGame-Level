package org.moboxmc.MoBoxGame.Level.level;

import org.moboxmc.MoBoxGame.Level.api.LevelProgress;

/**
 * 固定等级规则计算器。
 *
 * 规则按“当前等级升到下一级”的成本计算：
 * 1-10 级每级 100 分，11-30 级每级 500 分，
 * 31-100 级每级 1000 分，101 级及以上每级 5000 分。
 * 0 分时等级为 1。
 */
public final class LevelCalculator {
    private static final long FIRST_SEGMENT_END = 1000L;
    private static final long SECOND_SEGMENT_END = 11000L;
    private static final long THIRD_SEGMENT_END = 81000L;
    private static final long HIGH_SEGMENT_STEP = 5000L;

    public int levelForPoints(long points) {
        if (points <= 0L) {
            return 1;
        }
        if (points < FIRST_SEGMENT_END) {
            return 1 + (int) (points / 100L);
        }
        if (points < SECOND_SEGMENT_END) {
            return 11 + (int) ((points - FIRST_SEGMENT_END) / 500L);
        }
        if (points < THIRD_SEGMENT_END) {
            return 31 + (int) ((points - SECOND_SEGMENT_END) / 1000L);
        }
        long highLevel = 101L + (points - THIRD_SEGMENT_END) / HIGH_SEGMENT_STEP;
        return highLevel > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) highLevel;
    }

    public long pointsForLevel(int level) {
        if (level <= 1) {
            return 0L;
        }
        if (level <= 11) {
            return (long) (level - 1) * 100L;
        }
        if (level <= 31) {
            return FIRST_SEGMENT_END + (long) (level - 11) * 500L;
        }
        if (level <= 101) {
            return SECOND_SEGMENT_END + (long) (level - 31) * 1000L;
        }
        return THIRD_SEGMENT_END + (long) (level - 101) * HIGH_SEGMENT_STEP;
    }

    public long upgradeCostForLevel(int currentLevel) {
        if (currentLevel < 1) {
            currentLevel = 1;
        }
        if (currentLevel <= 10) {
            return 100L;
        }
        if (currentLevel <= 30) {
            return 500L;
        }
        if (currentLevel <= 100) {
            return 1000L;
        }
        return HIGH_SEGMENT_STEP;
    }

    public LevelProgress progress(long points) {
        long safePoints = Math.max(0L,points);
        int level = levelForPoints(safePoints);
        long levelStart = pointsForLevel(level);
        if (level >= Integer.MAX_VALUE) {
            return new LevelProgress(level,safePoints,levelStart,level,levelStart,0L,100);
        }
        int nextLevel = level + 1;
        long nextAt = pointsForLevel(nextLevel);
        long span = Math.max(1L,nextAt - levelStart);
        long completed = Math.max(0L,Math.min(span,safePoints - levelStart));
        int percent = (int) Math.min(100L,(completed * 100L) / span);
        return new LevelProgress(level,safePoints,levelStart,nextLevel,nextAt,
                Math.max(0L,nextAt - safePoints),percent);
    }
}