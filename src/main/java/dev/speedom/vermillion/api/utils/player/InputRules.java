package dev.speedom.vermillion.api.utils.player;

import java.util.Locale;

/**
 * 纯逻辑判定规则（不依赖 Minecraft 运行时），便于单元测试。
 */
public final class InputRules {
    private InputRules() {
    }

    /**
     * 鞘翅自动展开：条件满足即立即展开，不存在任何延迟判定。
     */
    public static boolean shouldStartElytra(boolean fallFlying, boolean hasElytra, boolean onGround,
                                            double velocityY, boolean autoStart, boolean infiniteDura) {
        return !fallFlying && hasElytra && !onGround && autoStart && velocityY < -0.05 && !infiniteDura;
    }

    /**
     * 综合地面接触判定：着地、向下竖直碰撞、液体、攀爬或脚下近距离存在方块都视为贴近地面。
     */
    public static boolean isGroundContact(boolean onGround, boolean verticalCollision, double velocityY,
                                          boolean inWater, boolean inLava, boolean climbing, boolean blockBelow) {
        return onGround || (verticalCollision && velocityY <= 0.0) || inWater || inLava || climbing || blockBelow;
    }

    /**
     * 右键换苹果：主手持有长矛类物品时一律禁止，其余原有条件保持不变。
     */
    public static boolean canGapSwitch(boolean triggerMatched, boolean useKeyPressed, boolean gapSwitchEnabled,
                                       boolean simulatingSpear, boolean holdingSpear) {
        return triggerMatched && useKeyPressed && gapSwitchEnabled && !simulatingSpear && !holdingSpear;
    }

    /** 长矛判定：物品 id 路径包含 "spear"。 */
    public static boolean isSpearItemId(String itemIdPath) {
        return itemIdPath != null && itemIdPath.toLowerCase(Locale.ROOT).contains("spear");
    }

    /** 长矛判定：物品显示名包含 "spear" 或中文 "长矛"/"矛"。 */
    public static boolean isSpearName(String displayName) {
        if (displayName == null) return false;
        String name = displayName.toLowerCase(Locale.ROOT);
        return name.contains("spear") || name.contains("长矛") || name.contains("矛");
    }

    /**
     * 长矛类物品综合判定：覆盖 id、命名空间、类名与显示名的常见命名（含长枪、戟、三叉戟等近似武器）。
     */
    public static boolean isSpearLike(String itemIdPath, String namespace, String className, String displayName) {
        String text = (safe(itemIdPath) + " " + safe(namespace) + " " + safe(className) + " " + safe(displayName))
                .toLowerCase(Locale.ROOT);
        return text.contains("spear") || text.contains("lance") || text.contains("pike")
                || text.contains("halberd") || text.contains("glaive") || text.contains("partisan")
                || text.contains("trident") || text.contains("长矛") || text.contains("矛")
                || text.contains("长枪") || text.contains("戟");
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
