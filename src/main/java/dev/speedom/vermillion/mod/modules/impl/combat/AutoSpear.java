package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import dev.speedom.vermillion.mod.modules.settings.impl.BindSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.util.Locale;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * 动能长矛直刺（移植自 Lalahack AutoSpearModule）。
 */
public class AutoSpear extends Module {
    private static AutoSpear INSTANCE;

    private final SliderSetting range = this.add(new SliderSetting("Range", 100.0, 10.0, 100.0, 1.0).setSuffix("m"));
    private final SliderSetting hitRange = this.add(new SliderSetting("HitRange", 0.5, 0.5, 3.0, 0.1).setSuffix("m"));
    private final SliderSetting passDist = this.add(new SliderSetting("PassDist", 9.0, 1.0, 40.0, 1.0).setSuffix("m"));
    private final SliderSetting yOffset = this.add(new SliderSetting("Y-Offset", -0.1, -2.0, 2.0, 0.1));
    private final SliderSetting downSpeed = this.add(new SliderSetting("DownSpeed", 0.7, 0.2, 5.0, 0.1));
    private final SliderSetting predictTicks = this.add(new SliderSetting("PredictTicks", 6.0, 0.0, 6.0, 0.5));
    private final BooleanSetting boost = this.add(new BooleanSetting("Boost", false));
    private final BindSetting boostBind = this.add(new BindSetting("BoostBind", -1));
    private final SliderSetting boostYTolerance = this.add(new SliderSetting("BoostYTolerance", 5.0, 0.2, 5.0, 0.1));
    private final BooleanSetting render = this.add(new BooleanSetting("Render", true));
    private final BooleanSetting filled = this.add(new BooleanSetting("Filled", true, this::fillVisible));
    private final BooleanSetting outline = this.add(new BooleanSetting("Outline", true, this::outlineVisible));
    private final SliderSetting lineWidth = this.add(new SliderSetting("LineWidth", 1.5, 0.5, 5.0, 0.1, () -> this.render.getValue() && this.outline.getValue()));
    private final ColorSetting targetFill = this.add(new ColorSetting("TargetFill", new Color(255, 50, 50, 45), () -> this.render.getValue() && this.filled.getValue()));
    private final ColorSetting targetOutline = this.add(new ColorSetting("TargetOutline", new Color(255, 50, 50, 220), () -> this.render.getValue() && this.outline.getValue()));

    private AnchorState anchorState = AnchorState.CHARGING;
    private LivingEntity target;
    private int previousSlot = -1;
    private Vec3d passVec = Vec3d.ZERO;
    private boolean flagValue;
    private Vec3d aimTarget;

    public AutoSpear() {
        super("AutoSpear", Module.Category.Spear);
        this.setChinese("自动长矛突刺");
        INSTANCE = this;
    }

    public static AutoSpear getInstance() {
        return INSTANCE;
    }

    private boolean fillVisible() {
        return this.render.getValue() && this.filled.getValue();
    }

    private boolean outlineVisible() {
        return this.render.getValue() && this.outline.getValue();
    }

    public boolean shouldBoostAim() {
        if (!this.isOn() || !this.boost.getValue() || !this.boostBind.isPressed() || this.target == null || mc.player == null) {
            return false;
        }
        return Math.abs(mc.player.getY() - this.target.getY()) <= this.boostYTolerance.getValue();
    }

    @Override
    public void onDisable() {
        this.releaseMovementKeys();
        this.stopUsingItemAndReset();
        this.anchorState = AnchorState.CHARGING;
        this.flagValue = false;
        this.aimTarget = null;
        Vermillion.ROTATION.snapBack();
    }

    @EventListener
    public void onRotate(RotationEvent event) {
        if (this.aimTarget != null && this.isOn()) {
            event.setTarget(this.aimTarget, 1.0F, 900.0F);
        }
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost()) {
            return;
        }
        if (this.target != null && (!this.isValidTarget(this.target)
                || mc.player.distanceTo(this.target) > this.range.getValue() + this.passDist.getValue())) {
            this.target = null;
            this.anchorState = AnchorState.CHARGING;
            this.flagValue = false;
            this.aimTarget = null;
        }

        if (this.target == null) {
            this.target = this.findTarget();
            if (this.target == null) {
                this.releaseMovementKeys();
                this.stopUsingItemAndReset();
                this.aimTarget = null;
                return;
            }
        }

        int slot = this.findWeaponSlot();
        boolean offhand = this.isKineticWeapon(mc.player.getOffHandStack());
        if (slot == -1 && !offhand) {
            this.releaseMovementKeys();
            this.stopUsingItemAndReset();
            this.aimTarget = null;
            return;
        }

        if (slot != -1 && mc.player.getInventory().selectedSlot != slot) {
            if (this.previousSlot == -1) {
                this.previousSlot = mc.player.getInventory().selectedSlot;
            }
            this.selectHotbarSlot(slot);
        }

        Hand hand = offhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
        double distance = mc.player.distanceTo(this.target);
        this.startUsingItem(hand);
        mc.options.forwardKey.setPressed(true);
        mc.options.sneakKey.setPressed(false);

        if (this.anchorState == AnchorState.CHARGING) {
            double dx = this.target.getX() - this.target.prevX;
            double dy = this.target.getY() - this.target.prevY;
            double dz = this.target.getZ() - this.target.prevZ;
            Vec3d motion = new Vec3d(dx, dy, dz);
            Vec3d center = this.target.getBoundingBox().getCenter();
            if (this.predictTicks.getValue() > 0.0 && motion.lengthSquared() > 1.0E-4) {
                center = center.add(motion.multiply(this.predictTicks.getValue()));
            }

            double aimY = center.y + this.yOffset.getValue();
            double offsetY = aimY - mc.player.getY();
            double offsetX = center.x - mc.player.getX();
            double offsetZ = center.z - mc.player.getZ();
            double horizontal = Math.sqrt(offsetX * offsetX + offsetZ * offsetZ);
            if (horizontal < 3.5 && Math.abs(offsetY) > 2.0) {
                this.flagValue = true;
                this.aimTarget = new Vec3d(
                        center.x + (offsetX < 0.0 ? -10 : 10),
                        mc.player.getY(),
                        center.z + (offsetZ < 0.0 ? -10 : 10)
                );
            } else {
                this.flagValue = false;
                this.aimTarget = new Vec3d(center.x, aimY, center.z);
            }

            mc.options.jumpKey.setPressed(false);
            Box selfBox = mc.player.getBoundingBox();
            Box targetBox = this.target.getBoundingBox();
            boolean colliding = (selfBox.intersects(targetBox) || distance <= this.hitRange.getValue()) && !this.flagValue;
            if (colliding) {
                Vec3d direction = new Vec3d(offsetX, 0.0, offsetZ).normalize();
                this.passVec = direction.lengthSquared() > 0.01 ? direction : mc.player.getRotationVector();
                this.anchorState = AnchorState.PASSING;
            }
        } else if (this.anchorState == AnchorState.PASSING) {
            this.aimTarget = mc.player.getEyePos().add(this.passVec.multiply(10.0));
            mc.options.jumpKey.setPressed(false);
            mc.options.sneakKey.setPressed(false);
            if (distance >= this.passDist.getValue()) {
                this.anchorState = AnchorState.CHARGING;
            }
        }
    }

    @EventListener
    public void onMove(MoveEvent event) {
        if (nullCheck() || this.target == null || this.anchorState != AnchorState.CHARGING) {
            return;
        }
        Vec3d velocity = new Vec3d(event.getX(), event.getY(), event.getZ());
        Vec3d center = this.target.getBoundingBox().getCenter();
        double aimY = center.y + this.yOffset.getValue();
        double offsetY = aimY - mc.player.getY();
        double vY;
        if (offsetY < -0.2) {
            vY = -this.downSpeed.getValue();
        } else if (offsetY > 0.2) {
            vY = Math.min(1.2, offsetY * 0.5);
        } else {
            vY = 0.0;
        }

        double offsetX = center.x - mc.player.getX();
        double offsetZ = center.z - mc.player.getZ();
        double horizontalDist = Math.sqrt(offsetX * offsetX + offsetZ * offsetZ);
        double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double vX = velocity.x;
        double vZ = velocity.z;
        if (this.flagValue) {
            double backX = mc.player.getX() - center.x;
            double backZ = mc.player.getZ() - center.z;
            double backDist = Math.sqrt(backX * backX + backZ * backZ);
            if (backDist < 0.1) {
                Vec3d rotation = mc.player.getRotationVector();
                backX = rotation.x;
                backZ = rotation.z;
                backDist = Math.sqrt(backX * backX + backZ * backZ);
            }
            if (backDist > 0.01) {
                vX = backX / backDist * speed;
                vZ = backZ / backDist * speed;
            }
        } else if (horizontalDist > 0.01) {
            vX = offsetX / horizontalDist * speed;
            vZ = offsetZ / horizontalDist * speed;
        }

        event.setX(vX);
        event.setY(vY);
        event.setZ(vZ);
        mc.player.setVelocity(vX, vY, vZ);
    }

    @Override
    public void onRender3D(MatrixStack matrixStack) {
        if (nullCheck() || !this.render.getValue() || this.target == null || !this.target.isAlive()) {
            return;
        }
        Box box = this.target.getBoundingBox();
        double distance = mc.player.distanceTo(this.target);
        boolean hit = distance <= this.hitRange.getValue();
        Color fill = hit ? new Color(50, 255, 100, 70) : this.targetFill.getValue();
        Color outline = hit ? new Color(50, 255, 100, 255) : this.targetOutline.getValue();
        if (this.filled.getValue() && fill.getAlpha() > 0) {
            Render3DUtil.drawFill(matrixStack, box, fill);
        }
        if (this.outline.getValue() && outline.getAlpha() > 0) {
            Render3DUtil.drawBox(matrixStack, box, outline, this.lineWidth.getValueFloat());
        }
    }

    private void startUsingItem(Hand hand) {
        mc.options.useKey.setPressed(true);
        if (!mc.player.isUsingItem() && mc.interactionManager != null) {
            mc.interactionManager.interactItem(mc.player, hand);
        }
    }

    private void stopUsingItemAndReset() {
        mc.options.useKey.setPressed(false);
        if (mc.interactionManager != null && mc.player != null && mc.player.isUsingItem()) {
            mc.interactionManager.stopUsingItem(mc.player);
        }
        this.target = null;
        if (this.previousSlot != -1 && mc.player != null) {
            this.selectHotbarSlot(this.previousSlot);
            this.previousSlot = -1;
        }
    }

    private void releaseMovementKeys() {
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
    }

    private void selectHotbarSlot(int slot) {
        if (slot >= 0 && slot <= 8) {
            mc.player.getInventory().selectedSlot = slot;
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            }
        }
    }

    private boolean isKineticWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        try {
            if (SpearFix.INSTANCE != null && SpearFix.INSTANCE.shouldAnimate(stack)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        return name.contains("spear") || name.contains("长矛") || name.contains("矛");
    }

    private int findWeaponSlot() {
        for (int i = 0; i < 9; i++) {
            if (this.isKineticWeapon(mc.player.getInventory().getStack(i))) {
                return i;
            }
        }
        return -1;
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        if (entity instanceof PlayerEntity player) {
            if (player == mc.player || player.isSpectator() || player.isCreative()) {
                return false;
            }
            return !Vermillion.FRIEND.isFriend(player);
        }
        return true;
    }

    private LivingEntity findTarget() {
        if (mc.world == null || mc.player == null) {
            return null;
        }
        double rangeSq = this.range.getValue() * this.range.getValue();
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            if (!(entity instanceof PlayerEntity player) || !this.isValidTarget(player)) {
                continue;
            }
            double dist = mc.player.squaredDistanceTo(player);
            if (dist <= rangeSq && dist < bestDist) {
                bestDist = dist;
                best = player;
            }
        }
        return best;
    }

    private enum AnchorState {
        CHARGING,
        PASSING
    }
}
