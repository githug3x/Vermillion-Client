package dev.speedom.vermillion.api.utils.player;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 覆盖 ElytraFly 立即展开判定与 Offhand 长矛禁用右键的纯逻辑规则。
 */
public class InputRulesTest {

    // ---------- 鞘翅立即展开 ----------

    @Test
    public void elytraStartsImmediatelyWhenConditionsMet() {
        // 未飞行、有鞘翅、空中、正在下降、开启 AutoStart、非无限耐久 => 本 tick 立即展开
        assertTrue(InputRules.shouldStartElytra(false, true, false, -0.08, true, false));
    }

    @Test
    public void elytraDoesNotStartOnGround() {
        assertFalse(InputRules.shouldStartElytra(false, true, true, -0.08, true, false));
    }

    @Test
    public void elytraDoesNotStartWhenAlreadyFlying() {
        assertFalse(InputRules.shouldStartElytra(true, true, false, -0.08, true, false));
    }

    @Test
    public void elytraDoesNotStartWithoutElytra() {
        assertFalse(InputRules.shouldStartElytra(false, false, false, -0.08, true, false));
    }

    @Test
    public void elytraDoesNotStartWhenNotDescending() {
        assertFalse(InputRules.shouldStartElytra(false, true, false, 0.0, true, false));
        // 微小下降速度不触发，避免落地瞬间的误判
        assertFalse(InputRules.shouldStartElytra(false, true, false, -0.01, true, false));
        assertFalse(InputRules.shouldStartElytra(false, true, false, 0.1, true, false));
    }

    @Test
    public void elytraDoesNotStartWhenAutoStartDisabled() {
        assertFalse(InputRules.shouldStartElytra(false, true, false, -0.08, false, false));
    }

    @Test
    public void elytraDoesNotStartWithInfiniteDura() {
        assertFalse(InputRules.shouldStartElytra(false, true, false, -0.08, true, true));
    }

    // ---------- Offhand 右键换苹果 ----------

    @Test
    public void gapSwitchAllowedWithSwordOrNormalItem() {
        assertTrue(InputRules.canGapSwitch(true, true, true, false, false));
    }

    @Test
    public void gapSwitchDisabledWhenHoldingSpear() {
        // 主手长矛：即使触发器、右键、GapSwitch 全开，也必须禁止
        assertFalse(InputRules.canGapSwitch(true, true, true, false, true));
    }

    @Test
    public void gapSwitchDisabledWhileSimulatingSpear() {
        assertFalse(InputRules.canGapSwitch(true, true, true, true, false));
    }

    @Test
    public void gapSwitchRequiresTriggerAndUseKeyAndSetting() {
        assertFalse(InputRules.canGapSwitch(false, true, true, false, false));
        assertFalse(InputRules.canGapSwitch(true, false, true, false, false));
        assertFalse(InputRules.canGapSwitch(true, true, false, false, false));
    }

    // ---------- 地面接触判定 ----------

    @Test
    public void groundContactDetectedForLandingStates() {
        assertTrue(InputRules.isGroundContact(true, false, -0.2, false, false, false, false));
        assertTrue(InputRules.isGroundContact(false, true, -0.2, false, false, false, false));
        assertTrue(InputRules.isGroundContact(false, false, -0.2, true, false, false, false));
        assertTrue(InputRules.isGroundContact(false, false, -0.2, false, true, false, false));
        assertTrue(InputRules.isGroundContact(false, false, -0.2, false, false, true, false));
        assertTrue(InputRules.isGroundContact(false, false, -0.2, false, false, false, true));
    }

    @Test
    public void noGroundContactWhileAirborne() {
        assertFalse(InputRules.isGroundContact(false, false, -0.2, false, false, false, false));
        // 向上碰撞（撞头）不算落地
        assertFalse(InputRules.isGroundContact(false, true, 0.2, false, false, false, false));
    }

    // ---------- 长矛识别 ----------

    @Test
    public void spearDetectedByItemId() {
        assertTrue(InputRules.isSpearItemId("iron_spear"));
        assertTrue(InputRules.isSpearItemId("diamond_spear"));
        assertTrue(InputRules.isSpearItemId("SPEAR"));
        assertFalse(InputRules.isSpearItemId("diamond_sword"));
        assertFalse(InputRules.isSpearItemId(null));
    }

    @Test
    public void spearDetectedByDisplayName() {
        assertTrue(InputRules.isSpearName("Wooden Spear"));
        assertTrue(InputRules.isSpearName("下界长矛"));
        assertFalse(InputRules.isSpearName("Diamond Sword"));
        assertFalse(InputRules.isSpearName(null));
    }

    @Test
    public void spearLikeDetectedAcrossNamingSchemes() {
        // 常见英文命名
        assertTrue(InputRules.isSpearLike("iron_spear", "mod", "com.example.SpearItem", "Iron Spear"));
        assertTrue(InputRules.isSpearLike("lance", "mod", "com.example.LanceItem", "Knight Lance"));
        assertTrue(InputRules.isSpearLike("halberd", "mod", "com.example.Item", "Halberd"));
        // 类名识别（id 与显示名都不含关键字）
        assertTrue(InputRules.isSpearLike("custom_weapon", "mod", "com.example.SpearItem", "Mystery Weapon"));
        // 中文命名
        assertTrue(InputRules.isSpearLike("custom", "mod", "com.example.Item", "下界长枪"));
        assertTrue(InputRules.isSpearLike("custom", "mod", "com.example.Item", "方天画戟"));
        // 普通武器不应误判
        assertFalse(InputRules.isSpearLike("diamond_sword", "minecraft", "net.minecraft.item.SwordItem", "Diamond Sword"));
        assertFalse(InputRules.isSpearLike("iron_pickaxe", "minecraft", "net.minecraft.item.PickaxeItem", "Iron Pickaxe"));
        assertFalse(InputRules.isSpearLike(null, null, null, null));
    }
}
