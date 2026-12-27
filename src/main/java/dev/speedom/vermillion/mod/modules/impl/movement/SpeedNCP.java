package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;
import net.minecraft.block.Blocks;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.BlockPos;

/**
 * SpeedNCP：按 NCP（NoCheatPlus）对合法玩家移动的预测模型限制自身水平速度。
 *
 * <p>核心思路：不固定设定速度，而是用与 NCP SurvivalFly 类似的“惯性 + 每 tick 加速度”模型
 * 计算当前状态下允许的最大水平位移，并保持在安全余量以内；落地/空中、版本、地面材质、
 * 碰撞、液体、潜行/进食等情况分别处理。检测到服务器位置回拉（setback）时自动降级策略。</p>
 */
public class SpeedNCP extends Module {
    public static SpeedNCP INSTANCE;

    public enum Strategy {
        /** 完全贴近原版合法速度，最保守。 */
        LEGIT,
        /** 仅在地面维持接近 NCP 地面阈值的速度，不自动跳跃。 */
        GROUND,
        /** 连续小跳并维持空中允许速度，速度最快。 */
        BUNNY_HOP,
        /** 默认：根据 setback 反馈在 BUNNY_HOP / GROUND / LEGIT 间自动切换。 */
        ADAPTIVE
    }

    public enum NCPVersion {
        /** 1.8 旧版摩擦模型，允许的空中速度更高。 */
        LEGACY_1_8,
        /** 1.13+ 摩擦模型，主流 NCP 配置。 */
        MODERN_1_13,
        /** 更严格的现代配置。 */
        LATEST
    }

    private final EnumSetting<Strategy> strategy = this.add(new EnumSetting<>("Strategy", Strategy.ADAPTIVE));
    private final EnumSetting<NCPVersion> ncpVersion = this.add(new EnumSetting<>("NCPVersion", NCPVersion.MODERN_1_13));
    private final SliderSetting maxSpeed = this.add(new SliderSetting("Speed", 9.0, 1.0, 14.0, 0.1).setSuffix("m/s"));
    private final SliderSetting groundFactor = this.add(new SliderSetting("GroundFactor", 1.0, 0.5, 1.2, 0.01));
    private final SliderSetting airFactor = this.add(new SliderSetting("AirFactor", 1.0, 0.5, 1.2, 0.01));
    private final SliderSetting safetyMargin = this.add(new SliderSetting("SafetyMargin", 0.003, 0.0, 0.02, 0.001));
    private final SliderSetting naturalVariance = this.add(new SliderSetting("NaturalVariance", 1.2, 0.0, 5.0, 0.1).setSuffix("%"));
    private final BooleanSetting autoJump = this.add(new BooleanSetting("AutoJump", true,
            () -> this.strategy.is(Strategy.BUNNY_HOP) || this.strategy.is(Strategy.ADAPTIVE)));
    /** NCP 对 bunnyhop 起跳位移额外放行的距离（Magic.BUNNYHOP_BOOST = 0.2）。 */
    private final SliderSetting bunnyHopBoost = this.add(new SliderSetting("BunnyHopBoost", 0.19, 0.0, 0.25, 0.01,
            () -> this.autoJump.getValue()));
    private final BooleanSetting setbackPause = this.add(new BooleanSetting("SetbackPause", true).setParent());
    private final SliderSetting pauseTime = this.add(new SliderSetting("PauseTime", 800.0, 200.0, 3000.0, 50.0,
            this.setbackPause::isOpen).setSuffix("ms"));
    private final SliderSetting adaptiveWindow = this.add(new SliderSetting("AdaptiveWindow", 5000.0, 1000.0, 10000.0, 250.0,
            () -> this.strategy.is(Strategy.ADAPTIVE)).setSuffix("ms"));
    private final SliderSetting violationLimit = this.add(new SliderSetting("ViolationLimit", 2, 1, 5,
            () -> this.strategy.is(Strategy.ADAPTIVE)));
    /** 调试：在聊天栏持续显示策略、目标速度、实际速度与当前跳过原因。 */
    private final BooleanSetting debug = this.add(new BooleanSetting("Debug", false));

    private final Timer pauseTimer = new Timer();
    private final Timer debugTimer = new Timer();
    private final Deque<Long> violations = new ConcurrentLinkedDeque<>();
    private double horizontalSpeed;
    private double variancePhase;
    private Strategy lastEffective = Strategy.BUNNY_HOP;
    private String lastSkipReason = "active";

    public SpeedNCP() {
        super("SpeedNCP", "NCP-compatible speed that mimics legal movement prediction.", Module.Category.Movement);
        this.setChinese("NCP加速");
        this.pauseTimer.setMs(999999L);
        INSTANCE = this;
    }

    @Override
    public String getInfo() {
        double target = mc.player == null ? 0.0 : this.targetSpeed(mc.player.isOnGround()) * 20.0;
        return this.lastEffective.name() + " " + String.format(java.util.Locale.ROOT, "%.1f", target);
    }

    @Override
    public void onEnable() {
        this.resetProfile();
    }

    @Override
    public void onDisable() {
        this.resetProfile();
    }

    // ---------------------------------------------------------------------
    // 公共 API
    // ---------------------------------------------------------------------

    /** 当前实际生效的策略（ADAPTIVE 会随回拉次数变化）。 */
    public Strategy getActiveStrategy() {
        return this.effectiveStrategy();
    }

    /** 外部强制指定策略，便于其他模块或脚本联动。 */
    public void setStrategy(Strategy value) {
        this.strategy.setValue(value);
    }

    public NCPVersion getNcpVersion() {
        return this.ncpVersion.getValue();
    }

    public void setNcpVersion(NCPVersion version) {
        this.ncpVersion.setValue(version);
    }

    /** 当前状态下允许使用的水平速度（格/tick，已包含安全余量与最大速度限制）。 */
    public double getAllowedSpeed(boolean onGround) {
        return this.targetSpeed(onGround);
    }

    /** 供外部反馈“疑似被检测/回拉”，会触发策略降级与短期暂停。 */
    public void notifyViolation() {
        long now = System.currentTimeMillis();
        this.violations.addLast(now);
        this.pruneViolations(now);
        this.horizontalSpeed = Math.min(this.horizontalSpeed, 0.221);
        if (this.setbackPause.getValue()) {
            this.pauseTimer.reset();
        }
    }

    /** 清空自适应状态与速度缓存。 */
    public void resetProfile() {
        this.violations.clear();
        this.horizontalSpeed = 0.0;
        this.variancePhase = 0.0;
        this.pauseTimer.setMs(999999L);
        this.debugTimer.setMs(999999L);
        this.lastEffective = Strategy.BUNNY_HOP;
        this.lastSkipReason = "active";
    }

    // ---------------------------------------------------------------------
    // 事件
    // ---------------------------------------------------------------------

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost() || nullCheck()) return;
        this.variancePhase += 0.15;
        this.pruneViolations(System.currentTimeMillis());
        this.lastEffective = this.effectiveStrategy();
        if (this.debug.getValue() && this.debugTimer.passed(1000L)) {
            this.debugTimer.reset();
            this.sendDebug();
        }
    }

    /** 优先级设为最低，确保在 Strafe/Speed/Acceleration 之后最后写入移动向量。 */
    @EventListener(priority = -20000)
    public void onMove(MoveEvent event) {
        if (nullCheck()) return;
        if (!this.pauseTimer.passed(this.pauseTime.getValueInt())) {
            this.lastSkipReason = "setback-pause";
            return;
        }
        if (!this.canModify()) return;
        if (!MovementUtil.isMoving()) {
            this.lastSkipReason = "not-moving";
            return;
        }

        // 碰撞/贴墙时交还原版处理，避免触发 NCP 的碰撞速度与边缘检测
        if (mc.player.horizontalCollision || mc.player.collidedSoftly) {
            this.lastSkipReason = "collision";
            this.horizontalSpeed = Math.min(this.horizontalSpeed, 0.221);
            return;
        }

        Strategy active = this.effectiveStrategy();
        boolean onGround = mc.player.isOnGround();
        double configuredMax = this.maxSpeed.getValue() / 20.0;
        double base = MovementUtil.getSpeed(true, mc.player.isSprinting() ? 0.2873 : 0.2210);
        double speed;

        if (this.horizontalSpeed <= 0.0) {
            this.horizontalSpeed = Math.min(MovementUtil.getPlayerSpeed(mc.player), configuredMax);
        }

        if (active == Strategy.LEGIT) {
            // 最保守：略低于原版，完全贴合合法玩家特征
            this.horizontalSpeed = Math.min(base * 0.99, configuredMax);
            speed = this.horizontalSpeed;
        } else if (active == Strategy.GROUND) {
            if (onGround) {
                this.horizontalSpeed = this.approach(this.horizontalSpeed, this.groundLimit(configuredMax), 0.045);
            } else {
                this.horizontalSpeed = base;
            }
            speed = this.horizontalSpeed;
        } else if (onGround) {
            // 地面自然加速到地面阈值
            this.horizontalSpeed = this.approach(this.horizontalSpeed, this.groundLimit(configuredMax), 0.045);
            // NCP 在起跳那一步额外允许 BUNNYHOP_BOOST 的水平位移，起跳 tick 把这部分预算释放掉
            if (this.autoJump.getValue()) {
                double burst = Math.min(configuredMax, this.groundLimit(configuredMax) + this.bunnyHopBoost.getValue());
                this.horizontalSpeed = Math.max(this.horizontalSpeed, burst);
                double jumpY = 0.42 + MovementUtil.getJumpSpeed();
                event.setY(jumpY);
                MovementUtil.setMotionY(jumpY);
            }
            speed = this.horizontalSpeed;
        } else {
            // 空中保持动量：与 NCP 预测一致的 0.91 惯性衰减，而不是被固定低阈值直接截断
            double airAcceleration = mc.player.isSprinting() ? 0.026 : 0.020;
            double momentum = this.horizontalSpeed * 0.91 + airAcceleration;
            this.horizontalSpeed = Math.min(configuredMax, Math.max(momentum, this.airLimit(configuredMax)));
            speed = this.horizontalSpeed;
        }

        // 自然化处理：只向下波动的平滑噪声，避免固定速度的机械特征
        double variance = 1.0 - this.naturalVariance.getValue() / 100.0
                * (0.5 + 0.5 * Math.sin(this.variancePhase));
        speed = Math.min(speed * variance, configuredMax);

        double[] dir = MovementUtil.directionSpeed(speed);
        event.setX(dir[0]);
        event.setZ(dir[1]);
    }

    @EventListener(priority = 100)
    public void onReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            this.notifyViolation();
        }
    }

    // ---------------------------------------------------------------------
    // 内部实现
    // ---------------------------------------------------------------------

    private Strategy effectiveStrategy() {
        Strategy configured = this.strategy.getValue();
        if (configured != Strategy.ADAPTIVE) return configured;
        int limit = this.violationLimit.getValueInt();
        int count = this.violations.size();
        if (count >= limit * 2) return Strategy.LEGIT;
        if (count >= limit) return Strategy.GROUND;
        return Strategy.BUNNY_HOP;
    }

    private void pruneViolations(long now) {
        long window = this.adaptiveWindow.getValueInt();
        while (!this.violations.isEmpty() && now - this.violations.peekFirst() > window) {
            this.violations.pollFirst();
        }
    }

    /** 当前状态下的参考速度上限（格/tick），供调试与公共 API 使用。 */
    private double targetSpeed(boolean onGround) {
        if (mc.player == null) return 0.0;
        double configuredMax = this.maxSpeed.getValue() / 20.0;
        Strategy active = this.effectiveStrategy();
        double base = MovementUtil.getSpeed(true, mc.player.isSprinting() ? 0.2873 : 0.2210);
        if (active == Strategy.LEGIT) {
            return Math.min(base * 0.99, configuredMax);
        }
        if (active == Strategy.GROUND) {
            return onGround ? this.groundLimit(configuredMax) : base;
        }
        if (onGround) {
            double burst = this.groundLimit(configuredMax)
                    + (this.autoJump.getValue() ? this.bunnyHopBoost.getValue() : 0.0);
            return Math.min(burst, configuredMax);
        }
        double momentum = this.horizontalSpeed * 0.91 + 0.026;
        return Math.min(configuredMax, Math.max(momentum, this.airLimit(configuredMax)));
    }

    /** 地面允许速度：原版冲刺基准 × 版本系数 + 用户系数 − 安全余量。 */
    private double groundLimit(double configuredMax) {
        double base = MovementUtil.getSpeed(true, mc.player.isSprinting() ? 0.2873 : 0.2210);
        double version = switch (this.ncpVersion.getValue()) {
            case LEGACY_1_8 -> 1.10;
            case MODERN_1_13 -> 1.02;
            case LATEST -> 1.00;
        };
        double limit = base * version * this.groundFactor.getValue() - this.safetyMargin.getValue();
        return Math.max(0.0, Math.min(limit, configuredMax));
    }

    /** 空中速度下限（动量衰减的兜底值，不用于直接推进）。 */
    private double airLimit(double configuredMax) {
        double base = MovementUtil.getSpeed(true, mc.player.isSprinting() ? 0.2873 : 0.2210);
        double version = switch (this.ncpVersion.getValue()) {
            case LEGACY_1_8 -> 1.08;
            case MODERN_1_13 -> 1.02;
            case LATEST -> 1.00;
        };
        double limit = base * version * this.airFactor.getValue() - this.safetyMargin.getValue();
        return Math.max(0.0, Math.min(limit, configuredMax));
    }

    /** 当前环境是否适合接管移动；不适合时完全交还原版。 */
    private boolean canModify() {
        if (mc.player == null || mc.world == null) return this.skip("no-player");
        if (!MovementUtil.isMoving()) return this.skip("not-moving");
        // 与已有加速模块互斥，避免多个模块同时改写移动向量
        if (Speed.INSTANCE != null && Speed.INSTANCE.isOn()) return this.skip("speed-module");
        // Acceleration 仅在爆炸爆发生效时让位，平时不应阻塞本模块
        if (Acceleration.getInstance() != null && Acceleration.getInstance().isOn()
                && Acceleration.getInstance().isBoostActive()) return this.skip("acceleration-boost");
        if (mc.player.isCreative() || mc.player.isSpectator()) return this.skip("creative");
        if (mc.player.isRiding() || mc.player.getAbilities().flying || mc.player.isFallFlying()) return this.skip("riding/flying");
        if (mc.player.isTouchingWater() || mc.player.isSubmergedInWater() || mc.player.isInLava()) return this.skip("liquid");
        if (mc.player.isClimbing() || mc.player.isHoldingOntoLadder()) return this.skip("climbing");
        if (mc.player.isSneaking() || mc.player.isUsingItem()) return this.skip("sneak/use-item");
        if (EntityUtil.isInsideBlock()) return this.skip("inside-block");
        BlockPos pos = mc.player.getBlockPos();
        if (BlockUtil.getBlock(pos) == Blocks.COBWEB || BlockUtil.getBlock(pos.down()) == Blocks.COBWEB) return this.skip("cobweb");
        this.lastSkipReason = "active";
        return true;
    }

    private boolean skip(String reason) {
        this.lastSkipReason = reason;
        return false;
    }

    private void sendDebug() {
        boolean onGround = mc.player.isOnGround();
        double target = this.targetSpeed(onGround) * 20.0;
        double actual = MovementUtil.getPlayerSpeed(mc.player) * 20.0;
        String text = String.format(java.util.Locale.ROOT,
                "策略=%s 目标=%.1fm/s 实际=%.1fm/s 地面=%s 状态=%s",
                this.lastEffective.name(), target, actual, onGround, this.lastSkipReason);
        CommandManager.sendMessageId("§7[SpeedNCP] §f" + text, 707810);
    }

    private double approach(double current, double target, double acceleration) {
        if (current < target) return Math.min(target, current + acceleration);
        return Math.max(target, current - acceleration);
    }
}
