package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.util.Random;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec2f;

/**
 * 方块内自由移动 / 反缓降（移植自 Lalahack BurrowMoveModule）。
 */
public class BurrowMove extends Module {
    private final SliderSetting speed = this.add(new SliderSetting("Speed", 15.0, 0.0, 20.0, 1.0));
    private final BooleanSetting antiSlowFalling = this.add(new BooleanSetting("AntiSlowFalling", true));
    private final EnumSetting<GodModeBypass> asfMode = this.add(new EnumSetting<>("ASFMode", GodModeBypass.NCP_ALIGN,
            () -> this.antiSlowFalling.getValue()));
    private final SliderSetting asfPushUp = this.add(new SliderSetting("ASFPushUp", 0.2, 0.01, 0.2, 0.001,
            this::sendOffsetMode));
    private final SliderSetting asfPushDown = this.add(new SliderSetting("ASFPushDown", 0.2, 0.01, 0.2, 0.001,
            this::sendOffsetMode));
    private final SliderSetting asfPushDelay = this.add(new SliderSetting("ASFPushDelay", 8, 1, 50,
            this::sendOffsetMode));
    private final BooleanSetting asfExtraPackets = this.add(new BooleanSetting("ASFExtraPackets", true,
            this::sendOffsetMode));
    private final SliderSetting asfAlignY = this.add(new SliderSetting("ASFAlignY", 0.001, 0.001, 0.1, 1.0E-6,
            this::ncpAlignMode));
    private final BooleanSetting asfAutoJump = this.add(new BooleanSetting("ASFAutoJump", true,
            this::ncpAlignMode));
    private final SliderSetting asfJumpHeight = this.add(new SliderSetting("ASFJumpHeight", 0.11, 0.01, 0.42, 0.01,
            () -> this.ncpAlignMode() && this.asfAutoJump.getValue()));
    private final BooleanSetting asfAutoSneak = this.add(new BooleanSetting("ASFAutoSneak", true,
            () -> this.antiSlowFalling.getValue()));

    private boolean flag;
    private boolean burrowActive;
    private int count;
    private boolean packetSent;
    private Random random = new Random();

    public BurrowMove() {
        super("BurrowMove", Module.Category.Movement);
        this.setChinese("方块内移动");
    }

    @Override
    public void onEnable() {
        this.flag = false;
        this.burrowActive = false;
        this.packetSent = false;
        this.count = 0;
        this.random = new Random();
    }

    @Override
    public void onDisable() {
        if (this.flag) {
            this.sendPositionPacket();
        }
        if (this.burrowActive) {
            this.setSneakPressed(false);
        }
        this.flag = false;
        this.packetSent = false;
        this.count = 0;
    }

    @EventListener
    public void onMove(MoveEvent event) {
        if (nullCheck() || !this.isInsideBlock()) {
            return;
        }
        double moveSpeed = 0.002873 * this.speed.getValue();
        Vec2f input = mc.player.input.getMovementInput();
        double forward = input.y;
        double strafe = input.x;
        double yaw = mc.player.getYaw();
        if (forward == 0.0 && strafe == 0.0) {
            event.setX(0.0);
            event.setZ(0.0);
            return;
        }
        if (forward != 0.0 && strafe != 0.0) {
            forward *= Math.sin(Math.PI / 4.0);
            strafe *= Math.cos(Math.PI / 4.0);
        }
        double radians = Math.toRadians(yaw);
        event.setX(forward * moveSpeed * -Math.sin(radians) + strafe * moveSpeed * Math.cos(radians));
        event.setZ(forward * moveSpeed * Math.cos(radians) - strafe * moveSpeed * -Math.sin(radians));
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost() || !this.antiSlowFalling.getValue()) {
            return;
        }
        if (mc.player.getStatusEffect(StatusEffects.SLOW_FALLING) != null && this.isInsideBlock()) {
            this.startBurrow();
        } else {
            this.stopBurrow();
        }
        if (this.burrowActive && !mc.options.sneakKey.isPressed()) {
            mc.options.sneakKey.setPressed(true);
        }
    }

    @Override
    public String getInfo() {
        return this.antiSlowFalling.getValue() && this.flag ? "ASF:" + this.asfMode.getValue() : null;
    }

    private void startBurrow() {
        if (!this.flag) {
            this.flag = true;
            this.count = 0;
            this.packetSent = false;
            if (this.asfAutoSneak.getValue()) {
                this.setSneakPressed(true);
            }
            if (this.asfMode.getValue() == GodModeBypass.SEND_OFFSET_PACKET) {
                this.sendPositionPacket();
                this.applyPushUpOffset();
                this.packetSent = true;
            }
        }
        if (this.asfMode.getValue() == GodModeBypass.SEND_OFFSET_PACKET) {
            if (this.packetSent && this.count++ >= this.asfPushDelay.getValue()) {
                this.applyPushUpOffset();
                this.count = 0;
            }
        } else {
            this.tryAutoJump();
        }
    }

    private void stopBurrow() {
        if (this.flag) {
            this.sendPositionPacket();
            if (this.asfAutoSneak.getValue() && this.burrowActive) {
                this.setSneakPressed(false);
            }
            this.flag = false;
            this.packetSent = false;
        }
        this.count = 0;
    }

    private void tryAutoJump() {
        if (this.asfAutoJump.getValue() && this.isMovementKeyPressed() && mc.player.isOnGround()) {
            mc.player.setVelocity(mc.player.getVelocity().x, this.asfJumpHeight.getValue(), mc.player.getVelocity().z);
            return;
        }
        double align = this.asfAlignY.getValue();
        double y = mc.player.getY();
        double aligned = Math.floor(y / align) * align;
        double remainder = y - aligned;
        if (remainder > align * 0.6 && remainder < 0.05) {
            mc.player.setPosition(mc.player.getX(), aligned, mc.player.getZ());
            this.sendPosition(mc.player.getX(), aligned, mc.player.getZ(), mc.player.isOnGround());
        }
    }

    private void applyPushUpOffset() {
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        double pushUp = this.asfPushUp.getValue();
        double pushDown = this.asfPushDown.getValue();
        this.sendPosition(x, y + pushUp, z, false);
        if (this.random.nextBoolean() && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(mc.player.getYaw(), mc.player.getPitch(), false));
        }
        this.sendPosition(x, y - pushDown, z, true);
        if (this.asfExtraPackets.getValue()) {
            int extra = this.random.nextInt(3);
            for (int i = 0; i < extra; i++) {
                double offsetX = (this.random.nextDouble() - 0.5) * pushUp * 0.3;
                double offsetZ = (this.random.nextDouble() - 0.5) * pushUp * 0.3;
                double offsetY = this.random.nextBoolean() ? this.random.nextDouble() * pushUp * 0.5 : -this.random.nextDouble() * pushDown * 0.3;
                boolean onGround = this.random.nextDouble() < 0.3;
                this.sendPosition(x + offsetX, y + offsetY, z + offsetZ, onGround);
                if (this.random.nextFloat() < 0.4F && mc.getNetworkHandler() != null) {
                    mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                            mc.player.getYaw() + (this.random.nextFloat() - 0.5F) * 10.0F,
                            mc.player.getPitch() + (this.random.nextFloat() - 0.5F) * 10.0F,
                            onGround
                    ));
                }
            }
        }
        this.sendPosition(x, y - pushDown * 0.2, z, true);
    }

    private void sendPositionPacket() {
        if (nullCheck()) {
            return;
        }
        this.sendPosition(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.isOnGround());
    }

    private void sendPosition(double x, double y, double z, boolean onGround) {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, onGround));
        }
    }

    private void setSneakPressed(boolean pressed) {
        if (mc.options != null) {
            mc.options.sneakKey.setPressed(pressed);
            this.burrowActive = pressed;
        }
    }

    private boolean isInsideBlock() {
        return mc.world != null && mc.player != null
                && mc.world.getBlockCollisions(mc.player, mc.player.getBoundingBox().contract(1.0E-7)).iterator().hasNext();
    }

    private boolean isMovementKeyPressed() {
        return mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed();
    }

    private boolean sendOffsetMode() {
        return this.antiSlowFalling.getValue() && this.asfMode.getValue() == GodModeBypass.SEND_OFFSET_PACKET;
    }

    private boolean ncpAlignMode() {
        return this.antiSlowFalling.getValue() && this.asfMode.getValue() == GodModeBypass.NCP_ALIGN;
    }

    public enum GodModeBypass {
        SEND_OFFSET_PACKET,
        NCP_ALIGN
    }
}
