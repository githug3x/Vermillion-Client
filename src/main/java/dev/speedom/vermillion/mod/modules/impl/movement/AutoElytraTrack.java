package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.eventbus.EventPriority;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.events.impl.TravelEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.api.utils.render.TextUtil;
import dev.speedom.vermillion.mod.gui.fonts.FontRenderers;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BindSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.awt.*;
import java.util.Comparator;

public class AutoElytraTrack extends Module {
    private final BindSetting aimKey = add(new BindSetting("AimKey", -1).setChinese("瞄准按键"));
    private final SliderSetting yOffset = add(new SliderSetting("YOffset", 0, -100, 100).setChinese("文字Y偏移"));
    private final SliderSetting stopRange = add(new SliderSetting("StopRange", 2.0, 0.1, 100.0).setChinese("停止距离"));
    private final SliderSetting syncYRange = add(new SliderSetting("SyncYRange", 10.0, 0.0, 50.0).setChinese("下降同步距离"));
    private final BooleanSetting silentRotate = add(new BooleanSetting("SilentRotate", true).setChinese("静默转向"));
    private final BooleanSetting avoidObstacles = add(new BooleanSetting("AvoidObstacles", true).setChinese("自动避障"));
    private final SliderSetting avoidRange = add(new SliderSetting("AvoidRange", 5.0, 1.0, 40.0).setChinese("避障检测距离"));

    private PlayerEntity target = null;
    private boolean lastPressed = false;

    public AutoElytraTrack() {
        super("AutoElytraTrack", Category.Movement);
        setChinese("自动鞘翅追踪");
    }

    @Override
    public void onDisable() {
        target = null;
    }

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (nullCheck()) return;
        // Handle AimKey toggle
        boolean isPressed = aimKey.isPressed();
        if (isPressed && !lastPressed) {
            if (target != null) {
                target = null;
            } else {
                target = findClosestPlayerToCrosshair();
            }
        }
        lastPressed = isPressed;

        if (target == null) return;

        // Check if target is valid
        if (!target.isAlive() || target.isRemoved() || mc.world.getPlayerByUuid(target.getUuid()) == null) {
            target = null;
            return;
        }

        // Check distance to stop
        double distance = mc.player.distanceTo(target);
        if (distance <= stopRange.getValue()) {
            target = null;
            return;
        }

        // Ensure we are flying if ElytraFly is on
        if (ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn() && !mc.player.isFallFlying()) {
            ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
            if (chest.isOf(Items.ELYTRA) && ElytraItem.isUsable(chest)) {
                ElytraFly.recastElytra(mc.player);
            }
        }
    }

    @EventListener(priority = EventPriority.HIGHEST)
    public void onTravel(TravelEvent event) {
        if (nullCheck() || target == null || event.isPost()) return;

        if (ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn() && mc.player.isFallFlying()) {
            ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
            if (chest.isOf(Items.ELYTRA) && ElytraItem.isUsable(chest)) {
                float[] rotations = getRotations(target);
                float yaw = rotations[0];
                float pitch = rotations[1];

                if (avoidObstacles.getValue()) {
                    float[] avoided = getAvoidanceRotations(yaw, pitch, avoidRange.getValue());
                    yaw = avoided[0];
                    pitch = avoided[1];
                }

                if (!silentRotate.getValue()) {
                    mc.player.setYaw(yaw);
                    mc.player.setPitch(pitch);
                }

                // Use ElytraFly's speed setting if available, otherwise default
                double speed = ElytraFly.INSTANCE.speed.getValue();
                double[] dir = directionSpeed(speed, yaw);

                // Apply movement
                MovementUtil.setMotionX(dir[0]);
                MovementUtil.setMotionZ(dir[1]);

                // Vertical movement
                double diffY = (target.getY() + 1.0) - mc.player.getY();
                double horizontalDist = Math.sqrt(mc.player.squaredDistanceTo(target.getX(), mc.player.getY(), target.getZ()));

                if (avoidObstacles.getValue() && pitch != rotations[1]) {
                    // If we adjusted pitch for avoidance, use that instead of target Y
                    double rad = Math.toRadians(pitch);
                    MovementUtil.setMotionY(-Math.sin(rad) * speed);
                } else {
                    double targetYVelocity;
                    // If we are above the target and far away horizontally, don't dive down
                    if (diffY < 0 && horizontalDist > syncYRange.getValue()) {
                        targetYVelocity = 0; // Maintain height
                    } else {
                        targetYVelocity = MathHelper.clamp(diffY, -speed, speed);
                    }
                    MovementUtil.setMotionY(targetYVelocity);
                }

                event.cancel();
                mc.player.move(MovementType.SELF, mc.player.getVelocity());
            }
        }
    }

    @EventListener
    public void onRotation(RotationEvent event) {
        if (target != null && silentRotate.getValue()) {
            event.setTarget(target.getEyePos(), 1.0f, 100f);
        }
    }

    @Override
    public void onRender2D(DrawContext drawContext, float tickDelta) {
        if (target == null) return;

        String text = "正在追踪: " + target.getName().getString();
        float x = mc.getWindow().getScaledWidth() / 2f - getHudWidth(text) / 2f;
        float y = mc.getWindow().getScaledHeight() / 2f - getHudHeight() - 10 + yOffset.getValueFloat();

        drawHudString(drawContext, text, x, y, Color.RED.getRGB());
    }

    private PlayerEntity findClosestPlayerToCrosshair() {
        return mc.world.getPlayers().stream()
                .filter(p -> p != mc.player && p.isAlive())
                .min(Comparator.comparingDouble(this::getAngleDiff))
                .orElse(null);
    }

    private double getAngleDiff(PlayerEntity entity) {
        Vec3d targetVec = entity.getPos().add(0, entity.getEyeHeight(entity.getPose()), 0).subtract(mc.player.getEyePos());
        double yaw = Math.toDegrees(Math.atan2(targetVec.z, targetVec.x)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(targetVec.y, Math.sqrt(targetVec.x * targetVec.x + targetVec.z * targetVec.z)));

        double yawDiff = Math.abs(MathHelper.wrapDegrees(yaw - mc.player.getYaw()));
        double pitchDiff = Math.abs(MathHelper.wrapDegrees(pitch - mc.player.getPitch()));

        return Math.sqrt(yawDiff * yawDiff + pitchDiff * pitchDiff);
    }

    private float[] getRotations(PlayerEntity entity) {
        Vec3d targetVec = entity.getPos().add(0, entity.getEyeHeight(entity.getPose()), 0).subtract(mc.player.getEyePos());
        double yaw = Math.toDegrees(Math.atan2(targetVec.z, targetVec.x)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(targetVec.y, Math.sqrt(targetVec.x * targetVec.x + targetVec.z * targetVec.z)));
        return new float[]{(float) yaw, (float) pitch};
    }

    private float[] getAvoidanceRotations(float yaw, float pitch, double range) {
        if (isPathBlocked(yaw, pitch, range)) {
            // Try flying up first
            for (float pOffset : new float[]{-15, -30, -45}) {
                float newPitch = MathHelper.clamp(pitch + pOffset, -90, 90);
                if (!isPathBlocked(yaw, newPitch, range)) {
                    return new float[]{yaw, newPitch};
                }
            }

            // Then try sides
            for (float yOffset : new float[]{30, -30, 60, -60, 90, -90}) {
                float newYaw = yaw + yOffset;
                if (!isPathBlocked(newYaw, pitch, range)) {
                    return new float[]{newYaw, pitch};
                }
            }
        }
        return new float[]{yaw, pitch};
    }

    private boolean isPathBlocked(float yaw, float pitch, double range) {
        Vec3d start = mc.player.getEyePos();
        Vec3d forward = Vec3d.fromPolar(pitch, yaw);

        // Multi-raycast to simulate player width (approx 0.6 blocks)
        // We check center, left, right, top, and bottom
        Vec3d right = Vec3d.fromPolar(0, yaw + 90).multiply(0.3);
        Vec3d up = Vec3d.fromPolar(pitch - 90, yaw).multiply(0.3);

        Vec3d[] offsets = {
                Vec3d.ZERO, // Center
                right,      // Right
                right.multiply(-1), // Left
                up,         // Top
                up.multiply(-1)     // Bottom
        };

        for (Vec3d offset : offsets) {
            Vec3d rayStart = start.add(offset);
            Vec3d rayEnd = rayStart.add(forward.multiply(range));
            BlockHitResult hit = mc.world.raycast(new RaycastContext(rayStart, rayEnd, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                return true;
            }
        }
        return false;
    }

    private double[] directionSpeed(double speed, float yaw) {
        float forward = 1.0f;
        float side = 0.0f;

        if (forward != 0.0f) {
            if (side > 0.0f) {
                yaw += (float) (forward > 0.0f ? -45 : 45);
            } else if (side < 0.0f) {
                yaw += (float) (forward > 0.0f ? 45 : -45);
            }
            side = 0.0f;
            if (forward > 0.0f) {
                forward = 1.0f;
            } else if (forward < 0.0f) {
                forward = -1.0f;
            }
        }

        double sin = Math.sin(Math.toRadians(yaw + 90.0f));
        double cos = Math.cos(Math.toRadians(yaw + 90.0f));
        double posX = (double) forward * speed * cos + (double) side * speed * sin;
        double posZ = (double) forward * speed * sin - (double) side * speed * cos;
        return new double[]{posX, posZ};
    }

    private void drawHudString(DrawContext drawContext, String text, float x, float y, int color) {
        if (FontRenderers.ui != null) {
            FontRenderers.ui.drawString(drawContext.getMatrices(), text, x, y, color);
        } else {
            TextUtil.drawString(drawContext, text, x, y, color);
        }
    }

    private float getHudWidth(String text) {
        if (FontRenderers.ui != null) {
            return FontRenderers.ui.getWidth(text);
        }
        return TextUtil.getWidth(text);
    }

    private float getHudHeight() {
        if (FontRenderers.ui != null) {
            return FontRenderers.ui.getFontHeight();
        }
        return TextUtil.getHeight();
    }
}
