package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.eventbus.EventPriority;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.events.impl.TravelEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.api.utils.render.TextUtil;
import dev.speedom.vermillion.mod.gui.fonts.FontRenderers;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.awt.*;
import java.util.Comparator;

public class AutoElytraTrack2 extends Module {
    private final SliderSetting fov = add(new SliderSetting("Fov", 60, 1, 180).setChinese("视野"));
    private final SliderSetting predict = add(new SliderSetting("Predict", 6, 0, 10).setChinese("预测"));
    private final BooleanSetting predictY = add(new BooleanSetting("PredictY", true).setChinese("Y预测"));
    private final BooleanSetting lockView = add(new BooleanSetting("Aim", false).setChinese("锁定视角"));
    private final BooleanSetting checkGround = add(new BooleanSetting("CheckGround", true).setChinese("检查地面"));
    private final BooleanSetting autoDisable = add(new BooleanSetting("AutoDisable", true).setChinese("自动禁用"));
    private final BooleanSetting sendMSG = add(new BooleanSetting("SendMSG", true).setChinese("提示消息"));
    private final EnumSetting<Mode> mode = add(new EnumSetting<>("Mode", Mode.Normal).setChinese("模式"));
    private final SliderSetting boomHigh = add(new SliderSetting("BoomHigh", 12, 0, 20, () -> mode.is(Mode.Mace)).setChinese("起爆高度"));
    private final BooleanSetting noWhenFirst = add(new BooleanSetting("NoWhenFirst", true, () -> mode.is(Mode.Mace)).setChinese("首次不跟"));
    private final BooleanSetting disabilities = add(new BooleanSetting("Disabilities", true, () -> mode.is(Mode.Mace)).setParent().setChinese("解除限制"));
    private final SliderSetting pitch = add(new SliderSetting("Pitch", 55, 45, 90, () -> mode.is(Mode.Mace) && disabilities.isOpen()).setChinese("俯仰"));
    private final BooleanSetting leave = add(new BooleanSetting("Leave", true, () -> mode.is(Mode.Mace) && disabilities.isOpen()).setParent().setChinese("脱离"));
    private final SliderSetting leaveRange = add(new SliderSetting("LeaveRange", 15, 1, 20, () -> mode.is(Mode.Mace) && disabilities.isOpen() && leave.isOpen()).setChinese("脱离范围"));
    private final BooleanSetting onlyLow = add(new BooleanSetting("OnlyLow", false, () -> mode.is(Mode.Mace) && disabilities.isOpen() && leave.isOpen()).setChinese("仅低位"));
    private final BooleanSetting keepSafe = add(new BooleanSetting("KeepSafe", true, () -> mode.is(Mode.Mace)).setParent().setChinese("保持安全"));
    private final SliderSetting allowHigh = add(new SliderSetting("AllowHigh", 2.5, 0.0, 5.0, 0.1, () -> mode.is(Mode.Mace) && keepSafe.isOpen()).setChinese("允许高度"));
    private final SliderSetting stopRange = add(new SliderSetting("StopRange", 2.0, 0.1, 100.0).setChinese("停止距离"));
    private final SliderSetting yOffset = add(new SliderSetting("YOffset", 0, -100, 100).setChinese("文字Y偏移"));

    private PlayerEntity target;
    private boolean canFollow;
    private boolean waitMace = true;
    private boolean firstFollower = true;
    private boolean warnedMissingElytraFly;

    public AutoElytraTrack2() {
        super("AutoElytraTrack2", Category.Movement);
        setChinese("自动鞘翅追踪2");
    }

    @Override
    public String getInfo() {
        return mode.getValue().name();
    }

    @Override
    public void onEnable() {
        firstFollower = true;
        waitMace = true;
        warnedMissingElytraFly = false;
        target = null;
        canFollow = false;
    }

    @Override
    public void onDisable() {
        target = null;
        canFollow = false;
        waitMace = true;
        warnedMissingElytraFly = false;
    }

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (nullCheck()) {
            return;
        }

        AutoElytraTrack2Helper.IntegrationMode integrationMode = getIntegrationMode();
        if (integrationMode == AutoElytraTrack2Helper.IntegrationMode.WARN_AND_IDLE) {
            canFollow = false;
            warnMissingDependency();
            return;
        }
        warnedMissingElytraFly = false;

        if (mc.player.isOnGround() && checkGround.getValue()) {
            canFollow = false;
            if (autoDisable.getValue()) {
                if (sendMSG.getValue()) {
                    sendMessage("§cAutoElytraTrackPlus disabled on ground.");
                }
                disable();
            }
            return;
        }

        switch (mode.getValue()) {
            case Normal -> updateNormal(integrationMode);
            case Mace -> updateMace(integrationMode);
        }
    }

    @EventListener(priority = EventPriority.HIGHEST)
    public void onRotation(RotationEvent event) {
        if (nullCheck() || target == null || !canFollow) {
            return;
        }

        AutoElytraTrack2Helper.IntegrationMode integrationMode = getIntegrationMode();
        if (integrationMode == AutoElytraTrack2Helper.IntegrationMode.WARN_AND_IDLE
                || integrationMode == AutoElytraTrack2Helper.IntegrationMode.PASSIVE_ONLY) {
            return;
        }

        if (!lockView.getValue() && integrationMode != AutoElytraTrack2Helper.IntegrationMode.ROTATION_ASSIST) {
            return;
        }

        float[] rotations = getRotation(mc.player.getEyePos(), getTargetAimPos(), false);
        event.setRotation(getTargetYaw(rotations[0]), getTargetPitch(rotations[1]), 1.0f, 100.0f);
    }

    @EventListener(priority = EventPriority.HIGHEST)
    public void onTravel(TravelEvent event) {
        if (nullCheck() || event.isPost() || target == null || !canFollow) {
            return;
        }

        AutoElytraTrack2Helper.IntegrationMode integrationMode = getIntegrationMode();
        if (integrationMode != AutoElytraTrack2Helper.IntegrationMode.FULL_CONTROL) {
            return;
        }

        ElytraFly elytraFly = ElytraFly.INSTANCE;
        if (elytraFly == null || elytraFly.isOff() || !mc.player.isFallFlying()) {
            return;
        }

        ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        if (!chest.isOf(Items.ELYTRA) || !ElytraItem.isUsable(chest)) {
            return;
        }

        float[] rotations = getRotation(mc.player.getEyePos(), getTargetAimPos(), false);
        float yaw = getTargetYaw(rotations[0]);
        float pitchValue = getTargetPitch(rotations[1]);
        double speed = elytraFly.speed.getValue();
        double[] dir = directionSpeed(speed, yaw);
        MovementUtil.setMotionX(dir[0]);
        MovementUtil.setMotionZ(dir[1]);

        Vec3d predicted = getPredictedTargetPos();
        double diffY = (predicted.y + target.getHeight()) - mc.player.getY();
        double horizontalDist = Math.sqrt(mc.player.squaredDistanceTo(predicted.x, mc.player.getY(), predicted.z));
        double targetYVelocity;

        if (keepSafe.getValue() && mode.is(Mode.Mace)) {
            double highDiff = mc.player.getY() - target.getY();
            if (highDiff > allowHigh.getValue()) {
                targetYVelocity = -Math.min(speed, highDiff - allowHigh.getValue());
            } else {
                targetYVelocity = MathHelper.clamp(diffY, -speed, speed);
            }
        } else if (mode.is(Mode.Mace) && waitMace) {
            targetYVelocity = Math.max(0.0, Math.sin(Math.toRadians(Math.abs(pitchValue))) * speed * 0.6);
        } else if (diffY < 0 && horizontalDist > 6.0) {
            targetYVelocity = 0.0;
        } else {
            targetYVelocity = MathHelper.clamp(diffY, -speed, speed);
        }

        MovementUtil.setMotionY(targetYVelocity);
        event.cancel();
        mc.player.move(MovementType.SELF, mc.player.getVelocity());
    }

    @Override
    public void onRender2D(DrawContext drawContext, float tickDelta) {
        String targetName = target != null ? target.getName().getString() : null;
        String text = AutoElytraTrack2HudHelper.resolveText(getIntegrationMode(), targetName);
        if (text == null) {
            return;
        }

        float x = mc.getWindow().getScaledWidth() / 2f - getHudWidth(text) / 2f;
        float y = mc.getWindow().getScaledHeight() / 2f - getHudHeight() - 10 + yOffset.getValueFloat();
        drawHudString(drawContext, text, x, y, Color.RED.getRGB());
    }

    private void updateNormal(AutoElytraTrack2Helper.IntegrationMode integrationMode) {
        canFollow = false;

        if (target == null || !isValidTarget(target)) {
            target = getClosestFrontPlayer(fov.getValueInt());
        }
        if (target == null) {
            return;
        }

        if (mc.player.distanceTo(target) <= stopRange.getValue()) {
            target = null;
            return;
        }

        if (lockView.getValue()) {
            float[] rotations = getRotation(mc.player.getEyePos(), getTargetAimPos(), false);
            mc.player.setYaw(getTargetYaw(rotations[0]));
            mc.player.setPitch(getTargetPitch(rotations[1]));
            canFollow = integrationMode != AutoElytraTrack2Helper.IntegrationMode.PASSIVE_ONLY;
        } else {
            canFollow = integrationMode != AutoElytraTrack2Helper.IntegrationMode.PASSIVE_ONLY;
        }
    }

    private void updateMace(AutoElytraTrack2Helper.IntegrationMode integrationMode) {
        canFollow = false;

        if (mc.player.isOnGround() && checkGround.getValue() && ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn()) {
            if (sendMSG.getValue()) {
                sendMessage("§cOnGround");
            }
            waitMace = true;
        }

        if (target == null || !isValidTarget(target)) {
            target = firstFollower ? getClosestFrontPlayer(fov.getValueInt()) : CombatUtil.getClosestEnemy(999.0);
            if (target != null) {
                firstFollower = false;
            }
        }
        if (target == null) {
            return;
        }

        if (mc.player.distanceTo(target) <= stopRange.getValue()) {
            target = null;
            return;
        }

        if (mc.player.getY() - target.getY() >= boomHigh.getValue()) {
            waitMace = false;
        }

        if (disabilities.getValue() && leave.getValue() && mc.player.distanceTo(target) > leaveRange.getValue()) {
            if (!onlyLow.getValue() || mc.player.getY() <= target.getY()) {
                target = null;
                canFollow = false;
                return;
            }
        }

        if (!disabilities.getValue() && waitMace && noWhenFirst.getValue()) {
            target = null;
            return;
        }

        if (lockView.getValue()) {
            float[] rotations = getRotation(mc.player.getEyePos(), getTargetAimPos(), false);
            mc.player.setYaw(getTargetYaw(rotations[0]));
            mc.player.setPitch(getTargetPitch(rotations[1]));
            canFollow = integrationMode != AutoElytraTrack2Helper.IntegrationMode.PASSIVE_ONLY;
        } else {
            canFollow = integrationMode != AutoElytraTrack2Helper.IntegrationMode.PASSIVE_ONLY;
        }
    }

    private AutoElytraTrack2Helper.IntegrationMode getIntegrationMode() {
        ElytraFly elytraFly = ElytraFly.INSTANCE;
        ElytraFly.Mode currentMode = elytraFly != null ? elytraFly.mode.getValue() : ElytraFly.Mode.Control;
        return AutoElytraTrack2Helper.resolve(elytraFly != null && elytraFly.isOn(), currentMode);
    }

    private void warnMissingDependency() {
        if (!sendMSG.getValue() || warnedMissingElytraFly) {
            return;
        }
        sendMessage("§eAutoElytraTrackPlus requires ElytraFly to be enabled.");
        warnedMissingElytraFly = true;
    }

    private boolean isValidTarget(PlayerEntity player) {
        return player != null && player.isAlive() && !player.isRemoved() && mc.world.getPlayerByUuid(player.getUuid()) != null;
    }

    private PlayerEntity getClosestFrontPlayer(int maxFov) {
        double maxAngle = Math.max(1.0, maxFov) / 2.0;
        return mc.world.getPlayers().stream()
                .filter(player -> player != mc.player && CombatUtil.isValid(player))
                .filter(player -> getAngleDiff(player) <= maxAngle)
                .min(Comparator.comparingDouble(this::getAngleDiff))
                .orElse(null);
    }

    private double getAngleDiff(PlayerEntity entity) {
        Vec3d targetVec = entity.getPos().add(0, entity.getEyeHeight(entity.getPose()), 0).subtract(mc.player.getEyePos());
        double yaw = Math.toDegrees(Math.atan2(targetVec.z, targetVec.x)) - 90.0;
        double pitchValue = -Math.toDegrees(Math.atan2(targetVec.y, Math.sqrt(targetVec.x * targetVec.x + targetVec.z * targetVec.z)));
        double yawDiff = Math.abs(MathHelper.wrapDegrees(yaw - mc.player.getYaw()));
        double pitchDiff = Math.abs(MathHelper.wrapDegrees(pitchValue - mc.player.getPitch()));
        return Math.sqrt(yawDiff * yawDiff + pitchDiff * pitchDiff);
    }

    private Vec3d getPredictedTargetPos() {
        if (target == null) {
            return mc.player.getPos();
        }
        double motionX = target.getX() - target.prevX;
        double motionY = predictY.getValue() ? target.getY() - target.prevY : 0.0;
        double motionZ = target.getZ() - target.prevZ;
        return target.getPos().add(motionX * predict.getValue(), motionY * predict.getValue(), motionZ * predict.getValue());
    }

    private Vec3d getTargetAimPos() {
        Vec3d predictPos = getPredictedTargetPos();
        return predictPos.add(0.0, target != null ? target.getHeight() : 0.0, 0.0);
    }

    private float getTargetPitch(float targetPitch) {
        float playerPitch = mc.player.getPitch();
        if (!canFollow || target == null) {
            return playerPitch;
        }
        return switch (mode.getValue()) {
            case Normal -> targetPitch;
            case Mace -> waitMace ? (disabilities.getValue() ? -pitch.getValueFloat() : -Math.abs(targetPitch)) : targetPitch;
        };
    }

    private float getTargetYaw(float targetYaw) {
        return canFollow && target != null ? targetYaw : mc.player.getYaw();
    }

    private float[] getRotation(Vec3d eyesPos, Vec3d vec, boolean back) {
        double diffX = vec.x - eyesPos.x;
        double diffY = vec.y - eyesPos.y;
        double diffZ = vec.z - eyesPos.z;
        if (back) {
            diffX = eyesPos.x - vec.x;
            diffY = eyesPos.y - vec.y;
            diffZ = eyesPos.z - vec.z;
        }
        double diffXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);
        float yaw = (float) Math.toDegrees(Math.atan2(diffZ, diffX)) - 90.0f;
        float pitchValue = (float) (-Math.toDegrees(Math.atan2(diffY, diffXZ)));
        return new float[]{MathHelper.wrapDegrees(yaw), MathHelper.wrapDegrees(pitchValue)};
    }

    private double[] directionSpeed(double speed, float yaw) {
        double sin = Math.sin(Math.toRadians(yaw + 90.0f));
        double cos = Math.cos(Math.toRadians(yaw + 90.0f));
        return new double[]{speed * cos, speed * sin};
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

    public enum Mode {
        Normal,
        Mace
    }
}
