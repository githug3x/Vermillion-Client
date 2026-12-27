package dev.speedom.vermillion.api.utils.combat;

import dev.speedom.vermillion.api.utils.math.ExplosionUtil;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.mod.modules.impl.client.ClientSetting;
import dev.speedom.vermillion.mod.modules.impl.player.PacketMine;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class CrystalUtil {
    private CrystalUtil() {
    }

    public static boolean canPlaceCrystal(BlockPos pos, boolean ignoreCrystal, boolean ignoreItem) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) {
            return false;
        }
        BlockPos obsPos = pos.down();
        BlockPos boost = obsPos.up();
        BlockPos boost2 = boost.up();
        return !(BlockUtil.getBlock(obsPos) != Blocks.BEDROCK && BlockUtil.getBlock(obsPos) != Blocks.OBSIDIAN
                || BlockUtil.getClickSideStrict(obsPos) == null
                || !noEntityBlockCrystal(boost, ignoreCrystal, ignoreItem)
                || !noEntityBlockCrystal(boost2, ignoreCrystal, ignoreItem)
                || !mc.world.isAir(boost) && (!BlockUtil.hasCrystal(boost) || BlockUtil.getBlock(boost) != Blocks.FIRE)
                || ClientSetting.INSTANCE.lowVersion.getValue() && !mc.world.isAir(boost2));
    }

    private static boolean noEntityBlockCrystal(BlockPos pos, boolean ignoreCrystal, boolean ignoreItem) {
        for (Entity entity : BlockUtil.getEntities(new Box(pos))) {
            if (!entity.isAlive() || entity instanceof ItemEntity && ignoreItem || entity instanceof EndCrystalEntity && ignoreCrystal) {
                continue;
            }
            return false;
        }
        return true;
    }

    public static float calculateDamage(BlockPos pos, PlayerEntity player, PlayerEntity predict) {
        return calculateDamage(new Vec3d((double) pos.getX() + 0.5, (double) pos.getY(), (double) pos.getZ() + 0.5), player, predict);
    }

    public static float calculateDamage(Vec3d pos, PlayerEntity player, PlayerEntity predict) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null
                && PacketMine.getBreakPos() != null
                && mc.player.getEyePos().distanceTo(PacketMine.getBreakPos().toCenterPos()) <= PacketMine.INSTANCE.range.getValue()
                && PacketMine.progress >= 0.9) {
            CombatUtil.modifyPos = PacketMine.getBreakPos();
            CombatUtil.modifyBlockState = Blocks.AIR.getDefaultState();
        }
        CombatUtil.terrainIgnore = true;
        float damage = ExplosionUtil.calculateDamage(pos, player, predict, 6.0f);
        CombatUtil.modifyPos = null;
        CombatUtil.terrainIgnore = false;
        return damage;
    }
}
