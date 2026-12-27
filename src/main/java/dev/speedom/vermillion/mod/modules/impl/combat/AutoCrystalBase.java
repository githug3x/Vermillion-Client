package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.math.ExplosionUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * 自动黑曜石底座铺设（移植自 Lalahack AutoCrystalBaseModule）。
 */
public class AutoCrystalBase extends Module {
    private final SliderSetting placeDelay = this.add(new SliderSetting("PlaceDelay", 100.0, 0.0, 1000.0, 10.0).setSuffix("ms"));
    private final SliderSetting placeRange = this.add(new SliderSetting("PlaceRange", 5.0, 1.0, 6.0, 0.1).setSuffix("m"));
    private final SliderSetting targetRange = this.add(new SliderSetting("TargetRange", 12.0, 5.0, 15.0, 0.5).setSuffix("m"));
    private final SliderSetting minDamage = this.add(new SliderSetting("MinDamage", 8.0, 1.0, 36.0, 0.5).setSuffix("dmg"));
    private final SliderSetting maxSelfDamage = this.add(new SliderSetting("MaxSelfDamage", 36.0, 1.0, 36.0, 0.5).setSuffix("dmg"));
    private final BooleanSetting eatPause = this.add(new BooleanSetting("EatPause", true));
    private final BooleanSetting mobs = this.add(new BooleanSetting("Mobs", true));
    private final BooleanSetting support = this.add(new BooleanSetting("Support", true));
    private final EnumSetting<RotateMode> rotateMode = this.add(new EnumSetting<>("RotateMode", RotateMode.NONE));
    private final EnumSetting<SwitchMode> switchMode = this.add(new EnumSetting<>("SwitchMode", SwitchMode.INVENTORY));
    private final EnumSetting<SwingMode> swing = this.add(new EnumSetting<>("Swing", SwingMode.PACKET));
    private final BooleanSetting render = this.add(new BooleanSetting("Render", true));
    private final ColorSetting boxColor = this.add(new ColorSetting("BoxColor", new Color(99, 201, 219, 45)));
    private final ColorSetting outlineColor = this.add(new ColorSetting("OutlineColor", new Color(98, 207, 216, 21)));

    private final Timer stopwatch = new Timer();
    private final Timer placeDelayTimer = new Timer();
    private final Map<BlockPos, Long> damageCache = new ConcurrentHashMap<>();
    private BlockPos blockPos;

    public AutoCrystalBase() {
        super("AutoCrystalBase", Module.Category.Combat);
        this.setChinese("自动水晶底座");
    }

    @Override
    public void onDisable() {
        this.blockPos = null;
        this.damageCache.clear();
        Vermillion.ROTATION.snapBack();
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost()) {
            return;
        }
        if (this.eatPause.getValue() && mc.player.isUsingItem()) {
            this.blockPos = null;
            return;
        }
        long delay = Math.max(50L, (long) this.placeDelay.getValue());
        if (!this.placeDelayTimer.passed(delay)) {
            return;
        }
        this.placeDelayTimer.reset();
        long now = System.currentTimeMillis();
        this.damageCache.entrySet().removeIf(entry -> now - entry.getValue() > 1000L);

        LivingEntity target = this.findTarget();
        if (target == null || this.shouldPlaceOnPlayer(target)) {
            this.blockPos = null;
            return;
        }

        BlockPos best = null;
        float bestDamage = 0.0F;
        BlockPos eyePos = BlockPos.ofFloored(mc.player.getEyePos());
        int range = (int) Math.ceil(this.placeRange.getValue());
        double rangeSq = this.placeRange.getValue() * this.placeRange.getValue();
        double targetRangeSq = 36.0;

        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    BlockPos pos = eyePos.add(x, y, z);
                    if (mc.player.getEyePos().squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq) {
                        continue;
                    }
                    if (target.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) > targetRangeSq) {
                        continue;
                    }
                    if (this.isSolidSupport(pos) || this.damageCache.containsKey(pos) || !this.isReplaceableAt(pos)
                            || !this.isReplaceableAt(pos.up()) || !this.isReplaceableAt(pos.up(2))
                            || !this.isObstructed(pos) || !this.isObstructed(pos.up())) {
                        continue;
                    }
                    Direction direction = this.findDirection(pos, this.placeRange.getValue());
                    if (direction == null) {
                        continue;
                    }
                    Vec3d vec = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.01, pos.getZ() + 0.5);
                    float selfDamage = ExplosionUtil.calculateDamage(vec, mc.player, mc.player, 6.0F);
                    if (selfDamage > this.maxSelfDamage.getValue()) {
                        continue;
                    }
                    float damage = ExplosionUtil.calculateDamage(vec, target, target, 6.0F);
                    if (damage < this.minDamage.getValue() || damage <= bestDamage) {
                        continue;
                    }
                    bestDamage = damage;
                    best = pos.toImmutable();
                }
            }
        }

        if (best == null) {
            this.blockPos = null;
            return;
        }
        this.placeSupportBlock(best);
    }

    private LivingEntity findTarget() {
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        double rangeSq = this.targetRange.getValue() * this.targetRange.getValue();
        for (PlayerEntity player : CombatUtil.getEnemies(this.targetRange.getValue())) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
                continue;
            }
            double dist = mc.player.squaredDistanceTo(player);
            if (dist <= rangeSq && dist < bestDist) {
                bestDist = dist;
                best = player;
            }
        }
        if (this.mobs.getValue()) {
            for (Entity entity : Vermillion.THREAD.getEntities()) {
                if (!(entity instanceof Monster) || !(entity instanceof LivingEntity mob)
                        || entity instanceof PlayerEntity || !mob.isAlive()) {
                    continue;
                }
                double dist = mc.player.squaredDistanceTo(mob);
                if (dist <= rangeSq && dist < bestDist) {
                    bestDist = dist;
                    best = mob;
                }
            }
        }
        return best;
    }

    private boolean shouldPlaceOnPlayer(LivingEntity player) {
        Box box = player.getBoundingBox().expand(6.0);
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive()) {
                continue;
            }
            float damage = ExplosionUtil.calculateDamage(crystal.getPos(), player, player, 6.0F);
            if (damage >= this.minDamage.getValue()) {
                return true;
            }
        }

        BlockPos eyePos = BlockPos.ofFloored(mc.player.getEyePos());
        int range = (int) Math.ceil(this.placeRange.getValue());
        double rangeSq = this.placeRange.getValue() * this.placeRange.getValue();
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    BlockPos pos = eyePos.add(x, y, z);
                    if (mc.player.getEyePos().squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq) {
                        continue;
                    }
                    if (player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) > 36.0) {
                        continue;
                    }
                    if (!this.isSolidSupport(pos) && !this.damageCache.containsKey(pos)) {
                        continue;
                    }
                    BlockPos up1 = pos.up();
                    BlockPos up2 = pos.up(2);
                    if (!this.isReplaceableAt(up1) || !this.isReplaceableAt(up2) || !this.isObstructed(up1) || !this.isObstructed(up2)) {
                        continue;
                    }
                    Vec3d vec = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.01, pos.getZ() + 0.5);
                    if (ExplosionUtil.calculateDamage(vec, player, player, 6.0F) >= this.minDamage.getValue()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void placeSupportBlock(BlockPos pos) {
        Direction direction = this.findDirection(pos, this.placeRange.getValue());
        BlockPos below = pos.down();
        Direction belowDirection = this.findDirection(below, this.placeRange.getValue());
        if (direction == null && this.support.getValue() && belowDirection != null && !this.isSolidSupport(below)
                && !this.damageCache.containsKey(below) && this.isReplaceableAt(below) && this.isObstructed(below)) {
            this.tryPlaceCrystal(below, belowDirection);
        } else if (direction != null) {
            this.tryPlaceCrystal(pos, direction);
            this.blockPos = pos;
        } else {
            this.blockPos = null;
        }
    }

    private void tryPlaceCrystal(BlockPos pos, Direction direction) {
        SwitchMode mode = this.switchMode.getValue();
        int slot = this.findObsidianSlot(mode);
        if (slot == -1) {
            return;
        }
        int previous = mc.player.getInventory().selectedSlot;
        boolean swapped = false;
        if (mode != SwitchMode.NONE && slot != previous) {
            if (mode == SwitchMode.INVENTORY) {
                if (!EntityUtil.inInventory()) {
                    return;
                }
                InventoryUtil.inventorySwap(slot, previous);
            } else {
                InventoryUtil.switchToSlot(slot);
            }
            swapped = true;
        }
        try {
            Runnable action = () -> this.placeObsidianBase(pos, direction);
            RotateMode mode2 = this.rotateMode.getValue();
            if (mode2 == RotateMode.NONE) {
                action.run();
            } else {
                Vec3d vec = Vec3d.ofCenter(pos.offset(direction)).add(-direction.getOffsetX() * 0.5, -direction.getOffsetY() * 0.5, -direction.getOffsetZ() * 0.5);
                Vermillion.ROTATION.lookAt(vec);
                action.run();
                Vermillion.ROTATION.snapBack();
            }
        } finally {
            if (swapped) {
                if (mode == SwitchMode.INVENTORY) {
                    InventoryUtil.inventorySwap(slot, previous);
                } else {
                    InventoryUtil.switchToSlot(previous);
                }
            }
        }
    }

    private int findObsidianSlot(SwitchMode mode) {
        int selected = mc.player.getInventory().selectedSlot;
        if (this.isObsidian(mc.player.getMainHandStack()) || this.isObsidian(mc.player.getOffHandStack())) {
            return selected;
        }
        if (mode == SwitchMode.NONE) {
            return -1;
        }
        if (mode == SwitchMode.INVENTORY) {
            return InventoryUtil.findItemInventorySlot(Items.OBSIDIAN);
        }
        return InventoryUtil.findItem(Items.OBSIDIAN);
    }

    private void placeObsidianBase(BlockPos pos, Direction direction) {
        BlockPos clickPos = pos.offset(direction);
        if (!this.isSolidSupportBlock(clickPos) || !mc.world.getBlockState(pos).isReplaceable() || !this.isObstructed(pos)) {
            return;
        }
        Hand hand = this.isObsidian(mc.player.getOffHandStack()) ? Hand.OFF_HAND : Hand.MAIN_HAND;
        BlockUtil.clickBlock(clickPos, direction.getOpposite(), false, hand, true);
        this.swingHand(Hand.MAIN_HAND);
        this.damageCache.put(pos.toImmutable(), System.currentTimeMillis());
        this.stopwatch.reset();
    }

    private void swingHand(Hand hand) {
        switch (this.swing.getValue()) {
            case CLIENT -> mc.player.swingHand(hand, false);
            case MAIN -> mc.player.swingHand(Hand.MAIN_HAND);
            case OFF -> mc.player.swingHand(Hand.OFF_HAND);
            case PACKET -> {
                if (mc.getNetworkHandler() != null) {
                    mc.getNetworkHandler().sendPacket(new HandSwingC2SPacket(hand));
                }
            }
        }
    }

    private Direction findDirection(BlockPos pos, double range) {
        Direction direction = this.findClosestValidDirection(pos, range, false);
        return direction != null ? direction : this.findClosestValidDirection(pos, range, true);
    }

    private Direction findClosestValidDirection(BlockPos pos, double range, boolean interactive) {
        Direction best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction direction : Direction.values()) {
            if (!this.isFaceWithinReach(pos, direction, range) || this.isInteractiveContainerBlock(mc.world.getBlockState(pos.offset(direction))) != interactive) {
                continue;
            }
            Vec3d vec = this.getPlacementVec(pos, direction);
            double dist = mc.player.getEyePos().squaredDistanceTo(vec);
            if (dist < bestDist) {
                bestDist = dist;
                best = direction;
            }
        }
        return best;
    }

    private boolean isFaceWithinReach(BlockPos pos, Direction direction, double range) {
        if (!this.isSolidSupportBlock(pos.offset(direction))) {
            return false;
        }
        return mc.player.getEyePos().squaredDistanceTo(this.getPlacementVec(pos, direction)) <= range * range;
    }

    private Vec3d getPlacementVec(BlockPos pos, Direction direction) {
        return Vec3d.ofCenter(pos.offset(direction))
                .add(-direction.getOffsetX() * 0.5, -direction.getOffsetY() * 0.5, -direction.getOffsetZ() * 0.5);
    }

    private boolean isSolidSupportBlock(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return !state.isAir() && !state.isReplaceable() && state.getFluidState().isEmpty()
                && !state.getCollisionShape(mc.world, pos).isEmpty();
    }

    private boolean isInteractiveContainerBlock(BlockState state) {
        return BlockUtil.isClickable(state.getBlock());
    }

    private boolean isSolidSupport(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    private boolean isReplaceableAt(BlockPos pos) {
        return mc.world.getBlockState(pos).isReplaceable();
    }

    private boolean isObstructed(BlockPos pos) {
        Box box = new Box(pos).contract(0.01);
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            if (!entity.isAlive() || !entity.getBoundingBox().intersects(box)) {
                continue;
            }
            if (entity instanceof ItemEntity || entity instanceof ExperienceOrbEntity) {
                continue;
            }
            return false;
        }
        return true;
    }

    private boolean isObsidian(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isOf(Items.OBSIDIAN);
    }

    @Override
    public void onRender3D(MatrixStack matrixStack) {
        if (nullCheck() || !this.render.getValue() || this.blockPos == null) {
            return;
        }
        Box box = new Box(this.blockPos);
        Color fill = this.boxColor.getValue();
        Color outline = this.outlineColor.getValue();
        if (fill.getAlpha() > 0) {
            Render3DUtil.drawFill(matrixStack, box, fill);
        }
        if (outline.getAlpha() > 0) {
            Render3DUtil.drawBox(matrixStack, box, outline, 1.5F);
        }
    }

    public enum RotateMode {
        NONE,
        SMOOTH,
        ONTICK,
        C06
    }

    public enum SwitchMode {
        NONE,
        NORMAL,
        SILENT,
        INVENTORY
    }

    public enum SwingMode {
        CLIENT,
        MAIN,
        OFF,
        PACKET
    }
}
