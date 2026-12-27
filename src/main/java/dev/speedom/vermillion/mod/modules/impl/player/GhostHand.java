package dev.speedom.vermillion.mod.modules.impl.player;

import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;

/**
 * 鬼手：准星射线忽略实体/基岩/蜘蛛网（移植自 Lalahack GhostHandModule）。
 */
public class GhostHand extends Module {
    private static GhostHand INSTANCE;

    private final BooleanSetting entity = this.add(new BooleanSetting("Entity", true));
    private final BooleanSetting block = this.add(new BooleanSetting("Block", true));
    private final BooleanSetting bedRock = this.add(new BooleanSetting("BedRock", true, this.block::getValue));
    private final BooleanSetting web = this.add(new BooleanSetting("Web", true, this.block::getValue));

    public GhostHand() {
        super("GhostHand", Module.Category.Player);
        this.setChinese("鬼手");
        INSTANCE = this;
    }

    public static boolean isGhostHandActive() {
        return INSTANCE != null && INSTANCE.isOn() && INSTANCE.entity.getValue();
    }

    public static boolean isBlockBypassActive() {
        return INSTANCE != null && INSTANCE.isOn() && INSTANCE.block.getValue()
                && (INSTANCE.bedRock.getValue() || INSTANCE.web.getValue());
    }

    public static boolean shouldBypassBlock(BlockState state) {
        if (!isBlockBypassActive()) {
            return false;
        }
        return INSTANCE.bedRock.getValue() && state.isOf(Blocks.BEDROCK)
                || INSTANCE.web.getValue() && state.isOf(Blocks.COBWEB);
    }
}
