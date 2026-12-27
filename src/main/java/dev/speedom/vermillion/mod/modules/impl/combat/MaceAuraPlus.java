package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.utils.math.PredictUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.movement.ElytraFly;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class MaceAuraPlus extends Module {
    private enum AttackMode {
        Normal,
        Mace,
        Elytra,
        GroundSpoof,
        Xin
    }

    private enum TargetPriority {
        Distance,
        Angle,
        Health
    }

    public enum SwapMode {
        None, Normal, Silent, Inventory
    }

    private static final class MaceSwapContext {
        private final SwapMode mode;
        private final int restoreSlot;
        private final int selectedSlot;

        private MaceSwapContext(SwapMode mode, int restoreSlot, int selectedSlot) {
            this.mode = mode;
            this.restoreSlot = restoreSlot;
            this.selectedSlot = selectedSlot;
        }
    }

    private final EnumSetting<AttackMode> mode = this.add(new EnumSetting<>("Mode", AttackMode.Mace).setChinese("模式"));
    private final EnumSetting<TargetPriority> priority = this.add(new EnumSetting<>("Priority", TargetPriority.Distance).setChinese("优先级"));
    private final SliderSetting range = this.add(new SliderSetting("Range", 3.0, 1.0, 6.0, 0.1).setChinese("范围"));
    private final SliderSetting moveDistance = this.add(new SliderSetting("MoveDistance", 8.0, 1.0, 20.0, 0.1).setChinese("移动距离"));
    private final BooleanSetting paperServer = this.add(new BooleanSetting("PaperServer", true).setChinese("Paper服务器"));
    private final SliderSetting vClip = this.add(new SliderSetting("VClip", 10.0, 1.0, 512.0, 1.0).setChinese("纵向位移"));
    private final SliderSetting moveYRange = this.add(new SliderSetting("MoveYRange", 5.0, 3.0, 20.0, 0.1, () -> this.mode.is(AttackMode.Elytra)).setChinese("鞘翅抬升高度"));
    private final BooleanSetting useArmored = this.add(new BooleanSetting("UseArmoredFly", false, () -> this.mode.is(AttackMode.Elytra)).setChinese("使用装甲鞘翅"));
    private final SliderSetting spoofFallDistance = this.add(new SliderSetting("SpoofFall", 3.0, 0.5, 20.0, 0.1, () -> this.mode.is(AttackMode.GroundSpoof)).setChinese("模拟坠落距离"));
    private final SliderSetting spoofTicks = this.add(new SliderSetting("SpoofTicks", 12, 4, 60, 1, () -> this.mode.is(AttackMode.GroundSpoof)).setChinese("坠落持续刻数"));
    private final SliderSetting spoofYStep = this.add(new SliderSetting("SpoofYStep", 0.25, 0.05, 1.0, 0.01, () -> this.mode.is(AttackMode.GroundSpoof)).setChinese("每刻虚假Y"));
    private final SliderSetting spoofUpOffset = this.add(new SliderSetting("SpoofUpOffset", 1.0, 0.1, 10.0, 0.1, () -> this.mode.is(AttackMode.GroundSpoof)).setChinese("攻击后拉回抬升"));
    private final BooleanSetting movementAssist = this.add(new BooleanSetting("MovementAssist", true, () -> this.mode.is(AttackMode.GroundSpoof)).setChinese("下落移动辅助"));
    private final SliderSetting assistSpeed = this.add(new SliderSetting("AssistSpeed", 0.28, 0.05, 1.0, 0.01, () -> this.mode.is(AttackMode.GroundSpoof) && this.movementAssist.getValue()).setChinese("辅助速度"));
    private final SliderSetting extrapolation = this.add(new SliderSetting("Extrapolation", 0, 0, 20, 1, () -> this.mode.is(AttackMode.GroundSpoof) && this.movementAssist.getValue()).setChinese("预判刻数"));
    private final SliderSetting attackCooldownTicks = this.add(new SliderSetting("AttackCooldown", 4, 0, 40, 1, () -> this.mode.is(AttackMode.GroundSpoof)).setChinese("攻击间隔刻数"));
    // Xin：GroundSpoof 虚假坠落 + setback 后合法跳跃升空循环
    // 流程：地面 spoof falling → 攻击 → rubberband 触发 setback → 合法跳跃升空 → 继续 spoof falling
    // 关键：NCP setback 后认为玩家在地面（from.onGround=true），合法跳跃 yDistance=0.42 被接受
    // 每次跳跃升 1.25 格，多次跳跃到达目标高度后继续 spoof falling
    private final SliderSetting xinSpoofFall = this.add(new SliderSetting("XinSpoofFall", 5.0, 0.5, 20.0, 0.1, () -> this.mode.is(AttackMode.Xin)).setChinese("模拟坠落距离"));
    private final SliderSetting xinSpoofTicks = this.add(new SliderSetting("XinSpoofTicks", 12, 4, 60, 1, () -> this.mode.is(AttackMode.Xin)).setChinese("坠落持续刻数"));
    private final SliderSetting xinSpoofYStep = this.add(new SliderSetting("XinSpoofYStep", 0.25, 0.05, 1.0, 0.01, () -> this.mode.is(AttackMode.Xin)).setChinese("每刻虚假Y"));
    private final SliderSetting xinRubberbandY = this.add(new SliderSetting("XinRubberY", 4.0, 0.0, 50.0, 0.5, () -> this.mode.is(AttackMode.Xin)).setChinese("拉回高度"));
    private final BooleanSetting xinMovementAssist = this.add(new BooleanSetting("XinMoveAssist", true, () -> this.mode.is(AttackMode.Xin)).setChinese("下落移动辅助"));
    private final SliderSetting xinAssistSpeed = this.add(new SliderSetting("XinAssistSpeed", 0.28, 0.05, 1.0, 0.01, () -> this.mode.is(AttackMode.Xin) && this.xinMovementAssist.getValue()).setChinese("辅助速度"));
    private final SliderSetting xinExtrapolation = this.add(new SliderSetting("XinExtrapolation", 0, 0, 20, 1, () -> this.mode.is(AttackMode.Xin) && this.xinMovementAssist.getValue()).setChinese("预判刻数"));
    private final SliderSetting xinAttackCooldown = this.add(new SliderSetting("XinAttackCD", 2, 0, 20, 1, () -> this.mode.is(AttackMode.Xin)).setChinese("攻击间隔刻数"));
    private final BooleanSetting damageOverride = this.add(new BooleanSetting("DamageVClip", true).setChinese("伤害覆盖位移"));
    private final SliderSetting overrideVClip = this.add(new SliderSetting("OverrideVClip", 30.0, 1.0, 512.0, 1.0).setChinese("覆盖纵向位移"));
    private final BooleanSetting swingHand = this.add(new BooleanSetting("SwingHand", false).setChinese("挥手"));
    private final EnumSetting<SwapMode> autoSwap = this.add(new EnumSetting<>("AutoSwap", SwapMode.Silent).setChinese("自动切换"));
    private final BooleanSetting cooldown = this.add(new BooleanSetting("Cooldown", true).setChinese("攻击冷却"));
    private final SliderSetting cooldownBase = this.add(new SliderSetting("CooldownBase", 0.75, 0.1, 1.0, 0.05, this.cooldown::getValue).setChinese("冷却阈值"));
    private final SliderSetting attackDelay = this.add(new SliderSetting("AttackDelay", 50, 1, 2000, 1, () -> !this.cooldown.getValue()).setChinese("攻击延迟"));
    private final BooleanSetting players = this.add(new BooleanSetting("Players", true).setChinese("玩家"));
    private final BooleanSetting animals = this.add(new BooleanSetting("Animals", false).setChinese("动物"));
    private final BooleanSetting mobs = this.add(new BooleanSetting("Mobs", false).setChinese("怪物"));
    private final BooleanSetting villagers = this.add(new BooleanSetting("Villagers", false).setChinese("村民"));
    private final BooleanSetting slimes = this.add(new BooleanSetting("Slimes", false).setChinese("史莱姆"));
    private LivingEntity target;
    private Vec3d desiredLookVec;
    private final Timer attackTimer = new Timer();
    private final Timer recastTimer = new Timer();
    private final Timer fireworkTimer = new Timer();
    private boolean rotationReady;
    private boolean elytraAttacking;
    private boolean reachedElytraHeight;
    private boolean waitingForFallAttack;
    private boolean enabledElytraFlyByAura;
    private Vec3d cycleStartPos;
    private int spoofTickCount;
    private boolean awaitingSetback;
    private int cooldownUntilTick;
    private int lastAttackTick = -999;
    private XinPhase xinPhase = XinPhase.IDLE;
    private Vec3d xinOriginalPos;
    private int xinSpoofTick;
    private int xinCooldownUntilTick;
    private boolean xinAwaitingSetback;
    private int xinJumpTick;
    private double xinCurrentY;
    private double xinTargetY;

    private enum XinPhase {
        IDLE,
        SPOOF_FALLING,
        WAIT_SETBACK,
        ASCENDING,
        COOLDOWN
    }

    public MaceAuraPlus() {
        super("MaceAura+", Module.Category.Mace);
        this.setChinese("重锤光环+");
    }

    @Override
    public void onEnable() {
        this.target = null;
        this.desiredLookVec = null;
        this.rotationReady = false;
        this.attackTimer.reset();
        this.fireworkTimer.reset();
        this.cycleStartPos = null;
        this.spoofTickCount = 0;
        this.awaitingSetback = false;
        this.cooldownUntilTick = 0;
        this.lastAttackTick = -999;
        this.xinPhase = XinPhase.IDLE;
        this.xinOriginalPos = null;
        this.xinSpoofTick = 0;
        this.xinCooldownUntilTick = 0;
        this.xinAwaitingSetback = false;
        this.xinJumpTick = 0;
        this.xinCurrentY = 0.0;
        this.xinTargetY = 0.0;
        this.resetElytraState();
    }

    @Override
    public void onDisable() {
        this.target = null;
        this.desiredLookVec = null;
        this.rotationReady = false;
        this.cycleStartPos = null;
        this.spoofTickCount = 0;
        this.awaitingSetback = false;
        this.cooldownUntilTick = 0;
        this.lastAttackTick = -999;
        this.xinPhase = XinPhase.IDLE;
        this.xinOriginalPos = null;
        this.xinSpoofTick = 0;
        this.xinCooldownUntilTick = 0;
        this.xinAwaitingSetback = false;
        this.xinJumpTick = 0;
        this.xinCurrentY = 0.0;
        this.xinTargetY = 0.0;
        this.resetElytraState();
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost()) {
            return;
        }
        if (nullCheck()) {
            return;
        }
        this.updateTarget();
        if (this.target == null) {
            this.desiredLookVec = null;
            this.rotationReady = false;
            this.resetElytraState();
            this.cycleStartPos = null;
            this.spoofTickCount = 0;
            this.xinPhase = XinPhase.IDLE;
            return;
        }
        this.prepareRotation();

        if (this.mode.is(AttackMode.GroundSpoof)) {
            this.handleGroundSpoofCycle();
            if (this.mode.is(AttackMode.Elytra) && this.elytraAttacking) {
                this.handleElytraAttack();
            }
            return;
        }

        if (this.mode.is(AttackMode.Xin)) {
            this.handleXinCycle();
            return;
        }

        if (!this.isReadyToAttack() || !this.rotationReady) {
            if (this.mode.is(AttackMode.Elytra) && this.elytraAttacking) {
                this.handleElytraAttack();
            }
            return;
        }
        this.doAura();
    }

    private void prepareRotation() {
        if (this.target == null) {
            this.desiredLookVec = null;
            this.rotationReady = false;
            return;
        }
        if (this.mode.is(AttackMode.Elytra)) {
            this.desiredLookVec = null;
            this.rotationReady = true;
            return;
        }
        Vec3d hitVec = this.getClosestPointOnBB(this.target.getBoundingBox(), mc.player.getEyePos());
        this.desiredLookVec = hitVec;
        this.rotationReady = true;
    }

    @EventListener
    public void onRotate(RotationEvent event) {
        if (this.mode.is(AttackMode.Elytra)) {
            return;
        }
        if (this.desiredLookVec != null) {
            event.setTarget(this.desiredLookVec, 1.0f, 10.0f);
        }
    }

    private void updateTarget() {
        if (this.elytraAttacking && this.isValidElytraTarget() && this.getDistanceScore(this.target) <= this.getTargetAcquireRange()) {
            return;
        }
        List<LivingEntity> candidates = new ArrayList<>();
        double rangeValue = this.getTargetAcquireRange();
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (living == mc.player || !living.isAlive() || living.isRemoved()) {
                continue;
            }
            if (!this.isEntityTypeEnabled(living)) {
                continue;
            }
            if (!this.isValidTarget(living)) {
                continue;
            }
            if (this.getDistanceScore(living) > rangeValue) {
                continue;
            }
            candidates.add(living);
        }
        if (this.priority.is(TargetPriority.Distance)) {
            candidates.sort(Comparator.comparingDouble(this::getDistanceScore));
        } else if (this.priority.is(TargetPriority.Angle)) {
            candidates.sort(Comparator.comparingDouble(this::getAngleScore));
        } else {
            candidates.sort(Comparator.comparingDouble(entity -> entity.getHealth() + entity.getAbsorptionAmount()));
        }
        this.target = candidates.isEmpty() ? null : candidates.get(0);
    }

    private boolean isEntityTypeEnabled(LivingEntity entity) {
        if (entity instanceof SlimeEntity) {
            return this.slimes.getValue();
        }
        if (entity instanceof PlayerEntity) {
            return this.players.getValue();
        }
        if (entity instanceof VillagerEntity || entity instanceof WanderingTraderEntity) {
            return this.villagers.getValue();
        }
        if (entity instanceof AnimalEntity) {
            return this.animals.getValue();
        }
        if (entity instanceof MobEntity) {
            return this.mobs.getValue();
        }
        return false;
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (this.slimes.getValue()) {
            return entity instanceof SlimeEntity;
        }
        return true;
    }

    private double getDistanceScore(LivingEntity entity) {
        return mc.player.getEyePos().distanceTo(this.getClosestPointOnBB(entity.getBoundingBox(), mc.player.getEyePos()));
    }

    private double getAngleScore(LivingEntity entity) {
        Vec3d hitVec = this.getClosestPointOnBB(entity.getBoundingBox(), mc.player.getEyePos());
        Vec3d diff = hitVec.subtract(mc.player.getEyePos());
        double yaw = Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90.0;
        double pitch = -Math.toDegrees(Math.atan2(diff.y, Math.sqrt(diff.x * diff.x + diff.z * diff.z)));
        double yawDiff = Math.abs(MathHelper.wrapDegrees(yaw - mc.player.getYaw()));
        double pitchDiff = Math.abs(MathHelper.wrapDegrees(pitch - mc.player.getPitch()));
        return yawDiff * yawDiff + pitchDiff * pitchDiff;
    }

    private Vec3d getClosestPointOnBB(Box box, Vec3d point) {
        double x = MathHelper.clamp(point.x, box.minX, box.maxX);
        double y = MathHelper.clamp(point.y, box.minY, box.maxY);
        double z = MathHelper.clamp(point.z, box.minZ, box.maxZ);
        return new Vec3d(x, y, z);
    }

    private boolean isReadyToAttack() {
        if (this.cooldown.getValue()) {
            return mc.player.getAttackCooldownProgress(0.5f) >= this.cooldownBase.getValueFloat();
        }
        return this.attackTimer.passedMs(this.attackDelay.getValue());
    }

    private void doAura() {
        if (this.target == null) {
            return;
        }
        if (this.getDistanceScore(this.target) > this.range.getValue()) {
            if (!this.mode.is(AttackMode.Elytra)) {
                return;
            }
        }
        if (this.mode.is(AttackMode.Normal)) {
            this.doNormalAttack();
            this.attackTimer.reset();
        } else if (this.mode.is(AttackMode.Mace)) {
            this.doMaceAttack(this.vClip.getValue());
            if (this.damageOverride.getValue()) {
                this.doMaceAttack(this.overrideVClip.getValue());
            }
            this.attackTimer.reset();
        } else {
            this.handleElytraAttack();
        }
    }

    private void doNormalAttack() {
        if (this.target == null) {
            return;
        }
        this.attack();
    }

    private void doElytraMaceAttack() {
        if (nullCheck() || this.target == null) {
            return;
        }
        MaceSwapContext swapContext = this.prepareMaceSwap();
        if (swapContext == null) {
            return;
        }
        this.attack();
        this.restoreMaceSwap(swapContext);
    }

    private void doMaceAttack(double vClipValue) {
        if (nullCheck() || this.target == null) {
            return;
        }
        MaceSwapContext swapContext = this.prepareMaceSwap();
        if (swapContext == null) {
            return;
        }
        Vec3d startPos = mc.player.getPos();
        Vec3d targetPos = startPos.add(0.0, vClipValue, 0.0);
        if (this.paperServer.getValue()) {
            for (int i = 0; i < 4; i++) {
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
            }
        }
        this.doTp(startPos, targetPos, this.moveDistance.getValue(), false, 20);
        this.sendMovePacket(startPos, false);
        this.attack();
        this.sendMovePacket(mc.player.getX(), mc.player.getY() + 1.0E-4, mc.player.getZ(), false);
        this.restoreMaceSwap(swapContext);
    }

    private enum SpoofPhase {
        IDLE,
        SPOOF_FALLING,
        WAIT_SETBACK,
        COOLDOWN
    }

    private SpoofPhase spoofPhase = SpoofPhase.IDLE;

    private void handleGroundSpoofCycle() {
        if (this.target == null) {
            this.spoofPhase = SpoofPhase.IDLE;
            this.cycleStartPos = null;
            this.spoofTickCount = 0;
            return;
        }

        final int currentTick = mc.player.age;
        final boolean inRange = this.getDistanceScore(this.target) <= this.range.getValue();
        final boolean hasMace = mc.player.getMainHandStack().isOf(Items.MACE)
                || mc.player.getOffHandStack().isOf(Items.MACE);

        switch (this.spoofPhase) {
            case IDLE -> {
                if (!inRange || !hasMace) {
                    return;
                }
                if (currentTick < this.cooldownUntilTick) {
                    return;
                }
                if (!this.rotationReady) {
                    return;
                }
                this.cycleStartPos = mc.player.getPos();
                this.spoofTickCount = 0;
                this.spoofPhase = SpoofPhase.SPOOF_FALLING;
                mc.player.setOnGround(false);
                mc.player.fallDistance = 0.0f;
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
            }
            case SPOOF_FALLING -> {
                this.spoofTickCount++;
                final int maxTicks = this.spoofTicks.getValueInt();
                final double yStep = this.spoofYStep.getValue();
                final double spoofY = this.cycleStartPos.y - yStep * this.spoofTickCount;
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                        mc.player.getX(), spoofY, mc.player.getZ(), false));
                if (mc.player.fallDistance < this.spoofFallDistance.getValueFloat()) {
                    mc.player.fallDistance = this.spoofFallDistance.getValueFloat();
                }
                if (this.spoofTickCount >= maxTicks
                        || mc.player.fallDistance >= this.spoofFallDistance.getValueFloat()) {
                    this.fireRubberbandAttack();
                }
            }
            case WAIT_SETBACK -> {
                //wait setback
            }
            case COOLDOWN -> {
                if (currentTick >= this.cooldownUntilTick) {
                    this.spoofPhase = SpoofPhase.IDLE;
                    this.cycleStartPos = null;
                    this.spoofTickCount = 0;
                }
            }
        }
    }

    private void fireRubberbandAttack() {
        if (this.target == null) {
            this.spoofPhase = SpoofPhase.IDLE;
            return;
        }
        if (this.getDistanceScore(this.target) > this.range.getValue() + 1.0) {
            this.spoofPhase = SpoofPhase.IDLE;
            return;
        }
        MaceSwapContext swapContext = this.prepareMaceSwap();
        if (swapContext == null) {
            this.spoofPhase = SpoofPhase.IDLE;
            return;
        }
        this.attack();
        this.lastAttackTick = mc.player.age;
        this.restoreMaceSwap(swapContext);
        final double upOffset = this.spoofUpOffset.getValue();
        final Vec3d anchor = this.cycleStartPos != null ? this.cycleStartPos : mc.player.getPos();
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                anchor.x, anchor.y + upOffset, anchor.z, false));
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                anchor.x, anchor.y, anchor.z, false));
        this.awaitingSetback = true;
        this.spoofPhase = SpoofPhase.WAIT_SETBACK;
        this.attackTimer.reset();
    }

    @EventListener
    public void onPacketReceive(PacketEvent.Receive event) {
        if (this.mode.is(AttackMode.GroundSpoof)) {
            if (this.awaitingSetback && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
                mc.player.setOnGround(false);
                mc.player.fallDistance = 0.0f;
                this.awaitingSetback = false;
                final int cd = this.attackCooldownTicks.getValueInt();
                this.cooldownUntilTick = mc.player.age + Math.max(0, cd);
                this.spoofPhase = SpoofPhase.COOLDOWN;
            }
        }
        if (this.mode.is(AttackMode.Xin)) {
            if (this.xinAwaitingSetback && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
                // NCP setback 回地面，NCP 认为玩家在地面，可以合法跳跃
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(mc.player.isOnGround()));
                mc.player.fallDistance = 0.0f;
                this.xinAwaitingSetback = false;
                this.xinOriginalPos = null;
                this.xinCooldownUntilTick = mc.player.age + Math.max(0, this.xinAttackCooldown.getValueInt());
                this.xinPhase = XinPhase.COOLDOWN;
            }
        }
    }

    @EventListener
    public void onMove(MoveEvent event) {
        if (this.mode.is(AttackMode.GroundSpoof) && this.movementAssist.getValue()) {
            if (this.target == null) {
                return;
            }
            if (this.spoofPhase != SpoofPhase.SPOOF_FALLING) {
                return;
            }
            if (this.getDistanceScore(this.target) <= this.range.getValue()) {
                return;
            }
            Vec3d targetPos = (this.extrapolation.getValueInt() > 0 && this.target instanceof PlayerEntity targetPlayer)
                    ? PredictUtil.getPos(targetPlayer, this.extrapolation.getValueInt())
                    : this.target.getPos();
            double dx = targetPos.x - mc.player.getX();
            double dz = targetPos.z - mc.player.getZ();
            double lengthSq = dx * dx + dz * dz;
            if (lengthSq <= 1.0E-6) {
                return;
            }
            double length = Math.sqrt(lengthSq);
            double speed = this.assistSpeed.getValue();
            event.setX(dx / length * speed);
            event.setZ(dz / length * speed);
        } else if (this.mode.is(AttackMode.Xin) && this.xinMovementAssist.getValue()) {
            if (this.target == null) {
                return;
            }
            if (this.xinPhase != XinPhase.SPOOF_FALLING) {
                return;
            }
            if (this.getDistanceScore(this.target) <= this.range.getValue()) {
                return;
            }
            Vec3d targetPos = (this.xinExtrapolation.getValueInt() > 0 && this.target instanceof PlayerEntity targetPlayer)
                    ? PredictUtil.getPos(targetPlayer, this.xinExtrapolation.getValueInt())
                    : this.target.getPos();
            double dx = targetPos.x - mc.player.getX();
            double dz = targetPos.z - mc.player.getZ();
            double lengthSq = dx * dx + dz * dz;
            if (lengthSq <= 1.0E-6) {
                return;
            }
            double length = Math.sqrt(lengthSq);
            double speed = this.xinAssistSpeed.getValue();
            event.setX(dx / length * speed);
            event.setZ(dz / length * speed);
        }
    }

    /**
     * Xin 模式：GroundSpoof 虚假坠落 + setback 后合法跳跃升空循环
     *
     * 流程：
     *   1. 从地面 spoof falling（发虚假坠落包，模拟 fallDistance 增长）
     *   2. fallDistance 达阈值 → 攻击（mace 享受坠落加成）
     *   3. 攻击后发 rubberband 包触发 NCP setback 回地面
     *   4. 收到 setback 后，NCP 认为玩家在地面（from.onGround=true）
     *   5. 从地面合法跳跃升空（每 tick 发物理正确的包，NCP 完全接受）
     *   6. 到达目标高度后继续 spoof falling → 循环
     *
     * 关键：NCP setback 后 sfJumpPhase=0，from.onGround=true，
     *       合法跳跃 yDistance=0.42 会被 isJumpMotion 接受
     */
    private void handleXinCycle() {
        if (this.target == null) {
            this.xinPhase = XinPhase.IDLE;
            return;
        }
        final boolean inRange = this.getDistanceScore(this.target) <= this.range.getValue() + 2.0;
        final boolean hasMace = mc.player.getMainHandStack().isOf(Items.MACE)
                || mc.player.getOffHandStack().isOf(Items.MACE);
        if (!inRange || !hasMace) {
            return;
        }
        final int currentTick = mc.player.age;
        switch (this.xinPhase) {
            case IDLE -> {
                if (!this.rotationReady) return;
                if (currentTick < this.xinCooldownUntilTick) return;
                this.xinOriginalPos = mc.player.getPos();
                this.xinSpoofTick = 0;
                mc.player.setOnGround(false);
                mc.player.fallDistance = 0.0f;
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
                this.xinPhase = XinPhase.SPOOF_FALLING;
            }
            case SPOOF_FALLING -> {
                this.xinSpoofTick++;
                final double yStep = this.xinSpoofYStep.getValue();
                final double spoofY = this.xinOriginalPos.y - yStep * this.xinSpoofTick;
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                        mc.player.getX(), spoofY, mc.player.getZ(), false));
                if (mc.player.fallDistance < this.xinSpoofFall.getValueFloat()) {
                    mc.player.fallDistance = this.xinSpoofFall.getValueFloat();
                }
                if (this.xinSpoofTick >= this.xinSpoofTicks.getValueInt()
                        || mc.player.fallDistance >= this.xinSpoofFall.getValueFloat()) {
                    this.fireXinAttack();
                }
            }
            case WAIT_SETBACK -> {
                this.xinSpoofTick++;
                if (this.xinSpoofTick > 40) {
                    this.xinAwaitingSetback = false;
                    this.xinPhase = XinPhase.IDLE;
                }
            }
            case ASCENDING -> {
                // 合法跳跃升空：每 tick 发物理正确的包
                // vanilla 跳跃物理：初速度 0.42，重力 0.08，摩擦 0.98
                this.xinJumpTick++;
                final double gravity = 0.08;
                final double friction = 0.98;
                if (this.xinJumpTick == 1) {
                    // 第一个 tick：跳跃初速度 0.42
                    this.xinCurrentY = mc.player.getY() + 0.42;
                    mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                            mc.player.getX(), this.xinCurrentY, mc.player.getZ(), false));
                } else {
                    // 后续 tick：应用重力和摩擦
                    double velY = 0.42;
                    for (int i = 1; i < this.xinJumpTick; i++) {
                        velY = (velY - gravity) * friction;
                        if (velY <= 0.0) break;
                    }
                    if (velY > 0.0) {
                        this.xinCurrentY += velY;
                        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                                mc.player.getX(), this.xinCurrentY, mc.player.getZ(), false));
                    }
                }
                // 检查是否到达目标高度或跳跃结束
                if (this.xinCurrentY >= this.xinTargetY || this.xinJumpTick >= 7) {
                    // 到达目标高度或单次跳跃结束，检查是否需要继续跳跃
                    if (this.xinCurrentY >= this.xinTargetY) {
                        // 到达目标高度，开始 spoof falling
                        this.xinOriginalPos = new Vec3d(mc.player.getX(), this.xinCurrentY, mc.player.getZ());
                        this.xinSpoofTick = 0;
                        mc.player.setOnGround(false);
                        mc.player.fallDistance = 0.0f;
                        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
                        this.xinPhase = XinPhase.SPOOF_FALLING;
                    } else {
                        // 单次跳跃结束（最高约1.25格），需要落地后再跳
                        // 发着地包，NCP 会认为 resetTo=true，更新 setBack
                        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                                mc.player.getX(), this.xinCurrentY, mc.player.getZ(), true));
                        // 下一 tick 从地面重新跳跃
                        this.xinJumpTick = 0;
                    }
                }
            }
            case COOLDOWN -> {
                if (currentTick >= this.xinCooldownUntilTick) {
                    // 冷却结束，开始合法跳跃升空
                    this.xinTargetY = mc.player.getY() + this.xinRubberbandY.getValue();
                    this.xinCurrentY = mc.player.getY();
                    this.xinJumpTick = 0;
                    this.xinPhase = XinPhase.ASCENDING;
                }
            }
        }
    }

    /**
     * Xin 攻击 + rubberband 触发 NCP setback
     *
     * 攻击后发 rubberband 包（AutoMace 式），触发 NCP violation → setback 回地面。
     * setback 后 NCP 认为玩家在地面，可以合法跳跃升空。
     */
    private void fireXinAttack() {
        if (this.target == null) {
            this.xinPhase = XinPhase.IDLE;
            return;
        }
        if (this.getDistanceScore(this.target) > this.range.getValue() + 1.0) {
            this.xinPhase = XinPhase.IDLE;
            return;
        }
        MaceSwapContext swapContext = this.prepareMaceSwap();
        if (swapContext == null) {
            this.xinPhase = XinPhase.IDLE;
            return;
        }
        final Vec3d original = this.xinOriginalPos != null ? this.xinOriginalPos : mc.player.getPos();
        this.attack();
        this.lastAttackTick = mc.player.age;
        this.restoreMaceSwap(swapContext);
        // AutoMace 式 rubberband：OnGroundOnly(false) → y+1.0 → 回原位
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(), false));
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                original.x, original.y, original.z, false));
        this.xinSpoofTick = 0;
        this.xinAwaitingSetback = true;
        this.xinPhase = XinPhase.WAIT_SETBACK;
        this.attackTimer.reset();
    }

    private void handleElytraAttack() {
        if (!this.isValidElytraTarget()) {
            this.resetElytraState();
            return;
        }
        if (this.waitingForFallAttack) {
            if (mc.player.isOnGround()) {
                this.resetElytraCycleState();
                return;
            }
            if (mc.player.getVelocity().y < 0.0 && this.isTargetInActualAttackRange()) {
                this.doElytraMaceAttack();
                this.attackTimer.reset();
                this.restartElytraCycleImmediately();
            }
            return;
        }
        if (!this.ensureElytraFlight()) {
            return;
        }
        if (!this.reachedElytraHeight) {
            this.handleElytraClimb();
            return;
        }
        if (!this.isTargetInFallRange()) {
            this.handleElytraAdjust();
            return;
        }
        this.beginElytraFall();
    }

    private boolean isUsingArmored() {
        return this.useArmored.getValue() && ElytraFly.INSTANCE != null
                && ElytraFly.INSTANCE.mode.is(ElytraFly.Mode.Armored);
    }

    private boolean ensureElytraFlight() {
        this.elytraAttacking = true;
        if (!this.hasUsableElytraEquipped() && !this.isUsingArmored()) {
            return false;
        }
        if (this.isUsingArmored()) {
            return this.ensureArmoredFlight();
        }
        if (mc.player.isOnGround()) {
            this.applyClimbLook();
            mc.player.jump();
            this.recastTimer.reset();
            return false;
        }
        if (!mc.player.isFallFlying()) {
            if (this.recastTimer.passedMs(250)) {
                this.applyClimbLook();
                mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
                mc.player.startFallFlying();
                this.recastTimer.reset();
            }
            return false;
        }
        return true;
    }

    private void applyClimbLook() {
        if (this.target == null) {
            return;
        }
        Vec3d eye = mc.player.getEyePos();
        Vec3d targetPos = this.target.getPos();
        double dx = targetPos.x - eye.x;
        double dz = targetPos.z - eye.z;
        if (dx * dx + dz * dz <= 1.0E-6) {
            return;
        }
        float yawToTarget = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYaw(yawToTarget);
        mc.player.setPitch(-55.0f);
    }

    private boolean ensureArmoredFlight() {
        if (ElytraFly.INSTANCE == null) {
            return false;
        }
        if (ElytraFly.INSTANCE.isOff()) {
            ElytraFly.INSTANCE.enable();
            this.enabledElytraFlyByAura = true;
            this.recastTimer.reset();
        }
        ElytraFly.INSTANCE.setExternalControl(true);
        return ElytraFly.INSTANCE.ensureArmoredFlight();
    }

    private void handleElytraClimb() {
        if (this.target == null) {
            return;
        }
        double goalY = this.target.getY() + this.moveYRange.getValue();
        if (mc.player.getY() >= goalY) {
            this.reachedElytraHeight = true;
            return;
        }
        Vec3d eye = mc.player.getEyePos();
        Vec3d targetPos = this.target.getPos();
        double dx = targetPos.x - eye.x;
        double dz = targetPos.z - eye.z;
        float yawToTarget = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYaw(yawToTarget);
        mc.player.setPitch(-55.0f);
        this.tryFireworkBoost(true);
        this.desiredLookVec = null;
    }

    private void handleElytraAdjust() {
        if (this.target == null) {
            return;
        }
        Vec3d eye = mc.player.getEyePos();
        Vec3d targetPos = this.target.getPos();
        double dx = targetPos.x - eye.x;
        double dz = targetPos.z - eye.z;
        if (dx * dx + dz * dz <= 1.0E-6) {
            return;
        }
        float yawToTarget = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYaw(yawToTarget);
        mc.player.setPitch(-5.0f);
        this.tryFireworkBoost(false);
        this.desiredLookVec = null;
    }

    private boolean hasUsableElytraEquipped() {
        ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        return chest.isOf(Items.ELYTRA) && ElytraItem.isUsable(chest);
    }

    private void tryFireworkBoost(boolean climb) {
        if (!mc.player.isFallFlying()) {
            return;
        }
        long delay = climb ? 700L : 1300L;
        if (!this.fireworkTimer.passedMs(delay)) {
            return;
        }
        if (this.useFireworkRocket()) {
            this.fireworkTimer.reset();
        }
    }

    private boolean useFireworkRocket() {
        if (this.hasOwnFireworkInAir()) {
            return false;
        }
        if (mc.player.getOffHandStack().isOf(Items.FIREWORK_ROCKET)) {
            this.sendFireworkInteract(Hand.OFF_HAND);
            return true;
        }
        if (mc.player.getMainHandStack().isOf(Items.FIREWORK_ROCKET)) {
            this.sendFireworkInteract(Hand.MAIN_HAND);
            return true;
        }
        int hotbarSlot = InventoryUtil.findItem(Items.FIREWORK_ROCKET);
        if (hotbarSlot != -1) {
            int previous = mc.player.getInventory().selectedSlot;
            InventoryUtil.switchToSlot(hotbarSlot);
            this.sendFireworkInteract(Hand.MAIN_HAND);
            InventoryUtil.switchToSlot(previous);
            return true;
        }
        int inventorySlot = InventoryUtil.findItemInventorySlot(Items.FIREWORK_ROCKET);
        if (inventorySlot != -1) {
            int selectedSlot = mc.player.getInventory().selectedSlot;
            InventoryUtil.inventorySwap(inventorySlot, selectedSlot);
            this.sendFireworkInteract(Hand.MAIN_HAND);
            InventoryUtil.inventorySwap(inventorySlot, selectedSlot);
            EntityUtil.syncInventory();
            return true;
        }
        return false;
    }

    private boolean hasOwnFireworkInAir() {
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof net.minecraft.entity.projectile.FireworkRocketEntity firework) {
                if (((dev.speedom.vermillion.asm.accessors.IFireworkRocketEntity) firework).getShooter() == mc.player) {
                    return true;
                }
            }
        }
        return false;
    }

    private void sendFireworkInteract(Hand hand) {
        sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(hand, id, mc.player.getYaw(), mc.player.getPitch()));
        mc.player.swingHand(hand);
    }

    private void beginElytraFall() {
        this.disableArmoredIfOwned();
        if (mc.player.isFallFlying()) {
            mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
            mc.player.stopFallFlying();
        }
        mc.player.fallDistance = 0.0f;
        mc.player.setPitch(89.0f);
        this.waitingForFallAttack = true;
    }

    private void disableArmoredIfOwned() {
        if (ElytraFly.INSTANCE != null) {
            ElytraFly.INSTANCE.setExternalControl(false);
        }
        if (this.enabledElytraFlyByAura && ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn()) {
            ElytraFly.INSTANCE.disable();
        }
        this.enabledElytraFlyByAura = false;
    }

    private boolean isValidElytraTarget() {
        return this.target != null && this.target.isAlive() && !this.target.isRemoved();
    }

    private boolean isTargetInFallRange() {
        return this.target != null && this.getHorizontalDistance(this.target) <= this.range.getValue();
    }

    private boolean isTargetInActualAttackRange() {
        return this.target != null && this.getDistanceScore(this.target) <= this.range.getValue();
    }

    private double getTargetAcquireRange() {
        if (this.mode.is(AttackMode.Elytra) || this.elytraAttacking) {
            return Math.max(this.range.getValue(), 32.0);
        }
        return this.range.getValue();
    }

    private MaceSwapContext prepareMaceSwap() {
        SwapMode swapMode = this.autoSwap.getValue();
        int currentSlot = mc.player.getInventory().selectedSlot;
        if (swapMode == SwapMode.None) {
            if (mc.player.getMainHandStack().isOf(Items.MACE) || mc.player.getOffHandStack().isOf(Items.MACE)) {
                return new MaceSwapContext(swapMode, currentSlot, currentSlot);
            }
            return null;
        }
        if (swapMode == SwapMode.Inventory) {
            int inventorySlot = InventoryUtil.findItemInventorySlot(Items.MACE);
            if (inventorySlot == -1) {
                return null;
            }
            InventoryUtil.inventorySwap(inventorySlot, currentSlot);
            return new MaceSwapContext(swapMode, inventorySlot, currentSlot);
        }
        int hotbarSlot = InventoryUtil.findItem(Items.MACE);
        if (hotbarSlot == -1) {
            return null;
        }
        if (hotbarSlot != currentSlot) {
            InventoryUtil.switchToSlot(hotbarSlot);
        }
        return new MaceSwapContext(swapMode, currentSlot, hotbarSlot);
    }

    private void restoreMaceSwap(MaceSwapContext context) {
        if (context == null) {
            return;
        }
        switch (context.mode) {
            case Silent -> {
                if (context.restoreSlot != context.selectedSlot) {
                    InventoryUtil.switchToSlot(context.restoreSlot);
                }
            }
            case Inventory -> {
                InventoryUtil.inventorySwap(context.restoreSlot, context.selectedSlot);
                EntityUtil.syncInventory();
            }
            default -> {
                // None / Normal：不切回
            }
        }
    }

    private double getHorizontalDistance(LivingEntity entity) {
        if (entity == null) {
            return Double.MAX_VALUE;
        }
        double dx = entity.getX() - mc.player.getX();
        double dz = entity.getZ() - mc.player.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void resetElytraCycleState() {
        this.elytraAttacking = false;
        this.reachedElytraHeight = false;
        this.waitingForFallAttack = false;
    }

    private void restartElytraCycleImmediately() {
        this.resetElytraCycleState();
        if (this.mode.is(AttackMode.Elytra) && this.isValidElytraTarget()) {
            this.ensureElytraFlight();
        }
    }

    private void resetElytraState() {
        this.disableArmoredIfOwned();
        this.resetElytraCycleState();
    }

    private void doTp(Vec3d from, Vec3d to, double maxDistance, boolean onGround, int maxPackets) {
        double dist = from.distanceTo(to);
        if (dist <= 0.0 || maxDistance <= 0.0) {
            this.sendMovePacket(to, onGround);
            return;
        }
        int steps = (int) Math.ceil(dist / maxDistance);
        if (maxPackets > 0 && steps > maxPackets) {
            steps = maxPackets;
        }
        Vec3d delta = to.subtract(from);
        for (int i = 1; i <= steps; ++i) {
            double t = (double) i / (double) steps;
            Vec3d stepPos = from.add(delta.x * t, delta.y * t, delta.z * t);
            this.sendMovePacket(stepPos, onGround);
        }
    }

    private void sendMovePacket(Vec3d pos, boolean onGround) {
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(pos.x, pos.y, pos.z, onGround));
    }

    private void sendMovePacket(double x, double y, double z, boolean onGround) {
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, onGround));
    }

    private double distanceToGround() {
        double startY = mc.player.getY();
        Vec3d start = new Vec3d(mc.player.getX(), startY, mc.player.getZ());
        Vec3d end = new Vec3d(mc.player.getX(), mc.world.getBottomY(), mc.player.getZ());
        BlockHitResult hit = mc.world.raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            return Double.MAX_VALUE;
        }
        return startY - hit.getPos().y;
    }

    private void attack() {
        if (this.target == null) {
            return;
        }
        mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(this.target, mc.player.isSneaking()));
        mc.player.resetLastAttackedTicks();
        if (this.swingHand.getValue()) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
    }
}
