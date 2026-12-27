package dev.speedom.vermillion.api.utils.player;

import dev.speedom.vermillion.mod.modules.impl.player.GhostHand;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;

/**
 * 鬼手射线检测上下文：把指定方块视为空形状，从而让准星穿透它们。
 */
public final class GhostHandRaycastContext extends RaycastContext {
    public GhostHandRaycastContext(Vec3d start, Vec3d end, boolean includeFluids, Entity entity) {
        super(start, end, ShapeType.OUTLINE, includeFluids ? FluidHandling.ANY : FluidHandling.NONE, entity);
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockView world, BlockPos pos) {
        return GhostHand.shouldBypassBlock(state) ? VoxelShapes.empty() : super.getBlockShape(state, world, pos);
    }
}
