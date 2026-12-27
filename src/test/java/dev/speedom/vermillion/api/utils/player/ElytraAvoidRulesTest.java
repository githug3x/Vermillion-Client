package dev.speedom.vermillion.api.utils.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * ElytraHelper 绕障航向选择与高度滞回决策的单元测试。
 */
public class ElytraAvoidRulesTest {

    // 相对基准航向的候选角度：0, 左15, 右15, 左30, 右30, 左45, 右45
    private static final int[] OFFSETS = {0, -15, 15, -30, 30, -45, 45};

    // ---------- 航向选择 ----------

    @Test
    public void clearPathGoesStraight() {
        double[] clear = {10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0};
        assertEquals(0, ElytraAvoidRules.chooseSteer(OFFSETS, clear, 8.0));
    }

    @Test
    public void picksSmallestDetourThatIsClear() {
        // 正前方被堵，左侧 15 度即可通行 -> 优先小角度
        double[] clear = {3.0, 9.0, 3.0, 10.0, 10.0, 10.0, 10.0};
        assertEquals(-15, ElytraAvoidRules.chooseSteer(OFFSETS, clear, 8.0));
    }

    @Test
    public void turnsRightWhenOnlyRightIsOpen() {
        double[] clear = {2.0, 4.0, 3.0, 5.0, 9.0, 6.0, 10.0};
        assertEquals(30, ElytraAvoidRules.chooseSteer(OFFSETS, clear, 8.0));
    }

    @Test
    public void fallsBackToClearestSideWhenNothingIsClear() {
        // 全部低于阈值，但左侧 45 度明显更空
        double[] clear = {1.0, 2.0, 1.5, 2.5, 2.0, 6.0, 2.2};
        assertEquals(-45, ElytraAvoidRules.chooseSteer(OFFSETS, clear, 8.0));
    }

    @Test
    public void staysStraightWhenEverythingIsEquallyBlocked() {
        // 全堵且没有明显更空的一侧，交给爬升处理
        double[] clear = {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0};
        assertEquals(0, ElytraAvoidRules.chooseSteer(OFFSETS, clear, 8.0));
    }

    @Test
    public void invalidInputStaysStraight() {
        assertEquals(0, ElytraAvoidRules.chooseSteer(null, null, 8.0));
        assertEquals(0, ElytraAvoidRules.chooseSteer(new int[]{0}, new double[]{1.0, 2.0}, 8.0));
    }

    // ---------- 高度滞回 ----------

    @Test
    public void ascendTriggersOnlyOutsideTolerance() {
        assertTrue(ElytraAvoidRules.shouldAscend(118.0, 120.0, 1.0, false));
        assertFalse(ElytraAvoidRules.shouldAscend(119.5, 120.0, 1.0, false));
    }

    @Test
    public void ascendStopsNearTargetWhileHeld() {
        // 已经上升中：接近目标（0.2 容差）就停，不来回切换
        assertTrue(ElytraAvoidRules.shouldAscend(119.5, 120.0, 1.0, true));
        assertFalse(ElytraAvoidRules.shouldAscend(119.9, 120.0, 1.0, true));
    }

    @Test
    public void descendIsSymmetric() {
        assertTrue(ElytraAvoidRules.shouldDescend(122.0, 120.0, 1.0, false));
        assertFalse(ElytraAvoidRules.shouldDescend(120.5, 120.0, 1.0, false));
        assertTrue(ElytraAvoidRules.shouldDescend(120.5, 120.0, 1.0, true));
        assertFalse(ElytraAvoidRules.shouldDescend(120.1, 120.0, 1.0, true));
    }

    // ---------- 兜底 ----------

    @Test
    public void fallbackAfterThreeFailures() {
        assertFalse(ElytraAvoidRules.shouldFallback(0));
        assertFalse(ElytraAvoidRules.shouldFallback(2));
        assertTrue(ElytraAvoidRules.shouldFallback(3));
    }
}
