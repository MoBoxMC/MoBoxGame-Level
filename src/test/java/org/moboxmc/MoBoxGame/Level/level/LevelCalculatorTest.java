package org.moboxmc.MoBoxGame.Level.level;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Level.api.LevelProgress;

import static org.junit.Assert.assertEquals;

/**
 * 固定等级规则边界测试。
 */
public class LevelCalculatorTest {
    private final LevelCalculator calculator = new LevelCalculator();

    @Test
    public void levelBoundariesFollowConfiguredRules() {
        assertEquals(1,calculator.levelForPoints(0L));
        assertEquals(1,calculator.levelForPoints(99L));
        assertEquals(2,calculator.levelForPoints(100L));
        assertEquals(10,calculator.levelForPoints(999L));
        assertEquals(11,calculator.levelForPoints(1000L));
        assertEquals(11,calculator.levelForPoints(1499L));
        assertEquals(12,calculator.levelForPoints(1500L));
        assertEquals(30,calculator.levelForPoints(10500L));
        assertEquals(31,calculator.levelForPoints(11000L));
        assertEquals(100,calculator.levelForPoints(80999L));
        assertEquals(101,calculator.levelForPoints(81000L));
        assertEquals(101,calculator.levelForPoints(85999L));
        assertEquals(102,calculator.levelForPoints(86000L));
    }

    @Test
    public void reverseThresholdsMatchLevelBoundaries() {
        assertEquals(0L,calculator.pointsForLevel(1));
        assertEquals(100L,calculator.pointsForLevel(2));
        assertEquals(900L,calculator.pointsForLevel(10));
        assertEquals(1000L,calculator.pointsForLevel(11));
        assertEquals(10500L,calculator.pointsForLevel(30));
        assertEquals(11000L,calculator.pointsForLevel(31));
        assertEquals(80000L,calculator.pointsForLevel(100));
        assertEquals(81000L,calculator.pointsForLevel(101));
        assertEquals(86000L,calculator.pointsForLevel(102));
    }

    @Test
    public void upgradeCostUsesCurrentLevelSegment() {
        assertEquals(100L,calculator.upgradeCostForLevel(1));
        assertEquals(100L,calculator.upgradeCostForLevel(10));
        assertEquals(500L,calculator.upgradeCostForLevel(11));
        assertEquals(500L,calculator.upgradeCostForLevel(30));
        assertEquals(1000L,calculator.upgradeCostForLevel(31));
        assertEquals(1000L,calculator.upgradeCostForLevel(100));
        assertEquals(5000L,calculator.upgradeCostForLevel(101));
    }

    @Test
    public void progressContainsNextThresholdAndPercent() {
        LevelProgress progress = calculator.progress(550L);
        assertEquals(6,progress.getLevel());
        assertEquals(7,progress.getNextLevel());
        assertEquals(600L,progress.getNextLevelPoints());
        assertEquals(50L,progress.getPointsToNextLevel());
        assertEquals(50,progress.getPercent());
    }

    @Test
    public void veryHighPointsDoNotOverflowLevel() {
        assertEquals(Integer.MAX_VALUE,calculator.levelForPoints(Long.MAX_VALUE));
        LevelProgress progress = calculator.progress(Long.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE,progress.getLevel());
        assertEquals(100,progress.getPercent());
    }
}