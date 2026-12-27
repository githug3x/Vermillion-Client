package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.text.DecimalFormat;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

/**
 * 爆炸击退加速 / 移动加速（移植自 Lalahack AccelerationModule）。
 */
public class Acceleration extends Module {
    private static final DecimalFormat DECIMAL = new DecimalFormat("0.00");
    private static Acceleration INSTANCE;

    private final BooleanSetting stop = this.add(new BooleanSetting("Stop", true));
    private final BooleanSetting move = this.add(new BooleanSetting("Move", true));
    private final BooleanSetting air = this.add(new BooleanSetting("Air", true));
    private final BooleanSetting damageBoost = this.add(new BooleanSetting("DamageBoost", true));
    private final SliderSetting boostSpeed = this.add(new SliderSetting("BoostSpeed", 0.53, 0.0, 2.0, 0.01, this::damageBoostVisible));
    private final SliderSetting boostFactor = this.add(new SliderSetting("BoostFactor", 0.04, 0.01, 1.0, 0.01, this::damageBoostVisible));
    private final SliderSetting boostDelay = this.add(new SliderSetting("BoostDelay", 200, 0, 2000, 25, this::damageBoostVisible));
    private final BooleanSetting distanceFix = this.add(new BooleanSetting("DistanceFix", true, this::damageBoostVisible));
    private final BooleanSetting paperKBFix = this.add(new BooleanSetting("PaperKBFix", true, this::damageBoostVisible));
    private final BooleanSetting lagCoolDown = this.add(new BooleanSetting("LagCoolDown", true, this::damageBoostVisible));
    private final SliderSetting coolDownTime = this.add(new SliderSetting("CoolDownTime", 3000.0, 0.0, 5000.0, 50.0, this::lagCoolDownVisible));
    private final SliderSetting lagbackCount = this.add(new SliderSetting("LagbackCount", 3, 1, 10, this::lagCoolDownVisible));
    private final SliderSetting lagbackWindow = this.add(new SliderSetting("LagbackWindow", 1000, 200, 5000, 100, this::lagCoolDownVisible));
    private final BooleanSetting debug = this.add(new BooleanSetting("Debug", true));

    private AnimationState state = AnimationState.IDLE;
    private double ratio;
    private volatile ExplosionS2CPacket lastExplosion;
    private final Timer stopwatch = new Timer();
    private final Timer boostStopwatch = new Timer();
    private final Timer cooldownStopwatch = new Timer();
    private final Deque<Long> lagbacks = new ArrayDeque<>();

    public Acceleration() {
        super("Acceleration", Module.Category.Movement);
        this.setChinese("加速");
        INSTANCE = this;
        this.boostStopwatch.setMs(100000L);
        this.cooldownStopwatch.setMs(100000L);
    }

    public static Acceleration getInstance() {
        return INSTANCE;
    }

    private boolean damageBoostVisible() {
        return this.damageBoost.getValue();
    }

    private boolean lagCoolDownVisible() {
        return this.damageBoost.getValue() && this.lagCoolDown.getValue();
    }

    @Override
    public void onEnable() {
        this.resetState();
        this.stopwatch.reset();
        this.lagbacks.clear();
        this.boostStopwatch.setMs(100000L);
        this.cooldownStopwatch.setMs(100000L);
    }

    @Override
    public void onDisable() {
        this.resetState();
        this.lastExplosion = null;
        this.lagbacks.clear();
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost() || !this.damageBoost.getValue() || this.isBoostOnCooldown()) {
            this.resetState();
            return;
        }
        if (this.state == AnimationState.IDLE) {
            return;
        }
        double baseSpeed = this.getBaseSpeed(mc.player);
        if (this.state == AnimationState.RAMPING) {
            this.ratio += this.boostFactor.getValue();
            if (this.ratio >= this.boostSpeed.getValue()) {
                this.ratio = this.boostSpeed.getValue();
                this.state = AnimationState.DECAYING;
            }
        } else if (this.state == AnimationState.DECAYING) {
            this.ratio -= this.boostFactor.getValue();
            if (this.ratio <= baseSpeed + 1.0E-6) {
                this.resetState();
            }
        }
    }

    @EventListener(priority = 100)
    public void onReceive(PacketEvent.Receive event) {
        this.stopwatch.reset();
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            long now = System.currentTimeMillis();
            long window = (long) this.lagbackWindow.getValue();
            while (!this.lagbacks.isEmpty() && now - this.lagbacks.peekFirst() > window) {
                this.lagbacks.pollFirst();
            }
            this.lagbacks.addLast(now);
            int size = this.lagbacks.size();
            if (this.debug.getValue()) {
                this.removeMessage("Lagback packet received. Window count: " + size + "/" + this.lagbackCount.getValueInt());
            }
            if (size >= this.lagbackCount.getValueInt()) {
                this.boostStopwatch.reset();
                this.lagbacks.clear();
                if (this.damageBoost.getValue() && this.lagCoolDown.getValue()) {
                    this.resetState();
                    if (this.debug.getValue()) {
                        this.removeMessage("§cLagback threshold exceeded! Cooldown triggered for " + this.coolDownTime.getValueInt() + "ms");
                    }
                }
            }
        } else if (event.getPacket() instanceof ExplosionS2CPacket explosion) {
            this.applyExplosionBoost(explosion, "PacketReceive");
        }
    }

    public static void onExplosionPacket(ExplosionS2CPacket packet) {
        Acceleration module = INSTANCE;
        if (module != null && module.isOn() && !nullCheck()) {
            module.applyExplosionBoost(packet, "DistanceFix");
        }
    }

    public void applyExplosionBoost(ExplosionS2CPacket packet, String source) {
        if (!this.damageBoost.getValue() || nullCheck()) {
            return;
        }
        boolean cooling = this.isBoostOnCooldown();
        Vec3d center = new Vec3d(packet.getX(), packet.getY(), packet.getZ());
        double distance = Math.sqrt(mc.player.getPos().squaredDistanceTo(center));
        long delay = (long) this.boostDelay.getValue();
        boolean delayActive = delay > 0L && !this.cooldownStopwatch.passed(delay);
        if (this.distanceFix.getValue() && mc.player.getPos().squaredDistanceTo(center) > 144.0) {
            if (this.debug.getValue()) {
                this.removeMessage("[" + source + "] Dist: " + DECIMAL.format(distance) + "m => BLOCKED (DistanceFix: > 12m)");
            }
            return;
        }

        Vec3d knockback = new Vec3d(packet.getPlayerVelocityX(), packet.getPlayerVelocityY(), packet.getPlayerVelocityZ());
        boolean hasKnockback = knockback.lengthSquared() > 1.0E-6;
        boolean paperBypass = this.paperKBFix.getValue() && distance <= 6.0;
        boolean valid = hasKnockback || paperBypass;
        if (this.debug.getValue()) {
            String kbText = hasKnockback ? "present (len=" + DECIMAL.format(Math.sqrt(knockback.lengthSquared())) + ")" : "EMPTY";
            String result = "OK";
            if (cooling) {
                result = "BLOCKED (LagCooldown active)";
            } else if (delayActive) {
                result = "BLOCKED (Delay: " + (delay - this.cooldownStopwatch.getMs()) + "ms left)";
            } else if (!valid) {
                result = "BLOCKED (No Knockback)";
            } else if (paperBypass && !hasKnockback) {
                result = "OK (PaperKBFix Bypass)";
            }
            this.removeMessage("[" + source + "] Dist: " + DECIMAL.format(distance) + "m | KB: " + kbText + " => " + result);
        }

        if (!cooling && !delayActive && valid) {
            this.cooldownStopwatch.reset();
            this.queueExplosionBoost(packet);
        }
    }

    private void removeMessage(String text) {
        CommandManager.sendMessageId("§7[Acc-Debug] §f" + text, 707809);
    }

    public double getCurrentSpeed() {
        if (!this.isOn()) {
            return this.getBaseSpeed(mc.player);
        }
        return this.isBoostActive() ? this.ratio : this.getBaseSpeed(mc.player);
    }

    @EventListener(priority = 1000)
    public void onMove(MoveEvent event) {
        if (nullCheck()) {
            return;
        }
        ClientPlayerEntity player = mc.player;
        if (player.isSneaking() || player.getAbilities().flying) {
            return;
        }
        if (!this.air.getValue() && !player.isOnGround()) {
            return;
        }
        boolean boostActive = this.isBoostActive() && !this.isBoostOnCooldown();
        if ((this.move.getValue() || boostActive) && this.applyMovement(player, event, boostActive ? this.ratio : this.getBaseSpeed(player))) {
            return;
        }
        Vec2f input = player.input.getMovementInput();
        boolean hasInput = Math.abs(input.x) > 1.0E-5F || Math.abs(input.y) > 1.0E-5F;
        if (!hasInput && this.stop.getValue()) {
            player.setVelocity(0.0, player.getVelocity().y, 0.0);
        }
    }

    /**
     * 在移动事件链末尾再次写入爆炸加速速度。
     * Vermillion 中可能存在 Speed 等后置移动模块，若只在优先级 1000 写入，会被它们覆盖，
     * 导致同样的配置下无法达到 Lalahack 的加速效果。
     */
    @EventListener(priority = -10000)
    public void onMoveLate(MoveEvent event) {
        if (nullCheck()) {
            return;
        }
        ClientPlayerEntity player = mc.player;
        if (player.isSneaking() || player.getAbilities().flying) {
            return;
        }
        if (!this.air.getValue() && !player.isOnGround()) {
            return;
        }
        if (!this.isBoostActive() || this.isBoostOnCooldown()) {
            return;
        }
        this.applyMovement(player, event, this.ratio);
    }

    private boolean applyMovement(ClientPlayerEntity player, MoveEvent event, double speed) {
        Vec2f input = player.input.getMovementInput();
        boolean hasInput = Math.abs(input.x) > 1.0E-5F || Math.abs(input.y) > 1.0E-5F;
        if (!hasInput || this.isInRestrictedState(player)) {
            return false;
        }
        float lengthSq = input.x * input.x + input.y * input.y;
        float normalize = lengthSq > 1.0F ? (float) (1.0 / Math.sqrt(lengthSq)) : 1.0F;
        float strafe = input.x * normalize;
        float forward = input.y * normalize;
        double yaw = Math.toRadians(player.getYaw());
        double motionX = forward * -Math.sin(yaw) + strafe * Math.cos(yaw);
        double motionZ = forward * Math.cos(yaw) + strafe * Math.sin(yaw);
        Vec3d velocity = new Vec3d(motionX * speed, player.getVelocity().y, motionZ * speed);
        player.setVelocity(velocity);
        event.setX(velocity.x);
        event.setY(velocity.y);
        event.setZ(velocity.z);
        return true;
    }

    public boolean isBoostActive() {
        return this.state != AnimationState.IDLE;
    }

    private boolean isBoostOnCooldown() {
        if (this.damageBoost.getValue() && this.lagCoolDown.getValue()) {
            long time = (long) this.coolDownTime.getValue();
            boolean cooldown = !this.boostStopwatch.passed(time);
            boolean idle = this.stopwatch.passed(1000L);
            return cooldown || idle;
        }
        return false;
    }

    private void queueExplosionBoost(ExplosionS2CPacket packet) {
        if (this.lastExplosion != packet) {
            this.lastExplosion = packet;
            mc.execute(this::applySpeedBoost);
        }
    }

    private void applySpeedBoost() {
        if (this.isOn() && this.damageBoost.getValue() && !nullCheck() && !this.isBoostOnCooldown()) {
            double baseSpeed = this.getBaseSpeed(mc.player);
            if (this.boostSpeed.getValue() > baseSpeed + 1.0E-6) {
                this.ratio = baseSpeed;
                this.state = AnimationState.RAMPING;
            }
        }
    }

    private void resetState() {
        this.state = AnimationState.IDLE;
        this.ratio = 0.0;
    }

    private boolean isInRestrictedState(ClientPlayerEntity player) {
        return player.fallDistance > 5.0 || player.isSubmergedInWater() || player.isInLava()
                || player.isClimbing() || player.isFallFlying() || player.inPowderSnow;
    }

    private double getBaseSpeed(ClientPlayerEntity player) {
        if (player == null) {
            return 0.287;
        }
        double speed = 0.287;
        StatusEffectInstance speedEffect = player.getStatusEffect(StatusEffects.SPEED);
        if (speedEffect != null) {
            speed *= 1.0 + 0.2 * (speedEffect.getAmplifier() + 1.0);
        }
        StatusEffectInstance slowness = player.getStatusEffect(StatusEffects.SLOWNESS);
        if (slowness != null) {
            speed /= 1.0 + 0.2 * (slowness.getAmplifier() + 1.0);
        }
        return speed;
    }

    private enum AnimationState {
        IDLE,
        RAMPING,
        DECAYING
    }
}
