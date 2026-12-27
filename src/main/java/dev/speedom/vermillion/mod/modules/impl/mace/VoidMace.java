package dev.speedom.vermillion.mod.modules.impl.mace;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.TimerEvent;
import dev.speedom.vermillion.api.utils.math.MathUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.core.impl.RotationManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.combat.Aura;
import dev.speedom.vermillion.mod.modules.settings.enums.SwingSide;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class VoidMace extends Module {
    public static VoidMace INSTANCE;

    public enum Mode { VoidTP, VClip, TimerFall }

    private enum Phase { INIT, VOID_TP, FALL, STRIKE_TP, ATTACK, COOLDOWN }

    private enum VcPhase { WAITING, FALLING }

    private enum TfPhase { IDLE, TELEPORT_VOID, WAITING_FALL, TELEPORT_BACK, ATTACKING, COOLDOWN }

    public final EnumSetting<Mode> mode = this.add(new EnumSetting<>("Mode", Mode.VoidTP));
    public final BooleanSetting requireMace = this.add(new BooleanSetting("RequireMace", true));
    public final BooleanSetting swing = this.add(new BooleanSetting("Swing", true));
    public final BooleanSetting rotate = this.add(new BooleanSetting("Rotate", false));
    public final BooleanSetting lockView = this.add(new BooleanSetting("LockView", true));
    public final SliderSetting voidY = this.add(new SliderSetting("VoidY", -70.0, -128.0, -1.0, 1.0, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting timerSpeed = this.add(new SliderSetting("TimerSpeed", 5.2, 1.0, 20.0, 0.1, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting fallTime = this.add(new SliderSetting("FallTime", 150.0, 50.0, 500.0, 1.0, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting attackPackets = this.add(new SliderSetting("AttackPackets", 3.0, 1.0, 10.0, 1.0, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting cycleDelay = this.add(new SliderSetting("CycleDelay", 0.0, 0.0, 20.0, 1.0, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting attackRange = this.add(new SliderSetting("AttackRange", 6.0, 3.0, 10.0, 0.1, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting targetRange = this.add(new SliderSetting("TargetRange", 10.0, 5.0, 30.0, 1.0, () -> this.mode.is(Mode.VoidTP)));
    public final BooleanSetting autoRestart = this.add(new BooleanSetting("AutoRestart", true, () -> this.mode.is(Mode.VoidTP)));
    public final SliderSetting vcHeight = this.add(new SliderSetting("Height", 8.0, 3.0, 15.0, 0.5, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting vcBase = this.add(new SliderSetting("Base", 2.36, 1.0, 5.0, 0.01, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting vcSteps = this.add(new SliderSetting("MaceSteps", 0.5, 0.1, 2.0, 0.01, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting vcAttackRange = this.add(new SliderSetting("AttackRange", 6.0, 1.0, 7.0, 0.1, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting vcMinFall = this.add(new SliderSetting("MinFall", 1.5, 0.0, 6.0, 0.1, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting vcAttackDelay = this.add(new SliderSetting("AttackDelay", 0.0, 0.0, 1000.0, 10.0, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting vcLoopDelay = this.add(new SliderSetting("LoopDelay", 0.0, 0.0, 1000.0, 10.0, () -> this.mode.is(Mode.VClip)));
    public final BooleanSetting vcAutoSwitch = this.add(new BooleanSetting("AutoSwitch", false, () -> this.mode.is(Mode.VClip)));
    public final BooleanSetting vcPlayerOnly = this.add(new BooleanSetting("PlayerOnly", true, () -> this.mode.is(Mode.VClip)));
    public final SliderSetting tfVoidY = this.add(new SliderSetting("VoidY", -70.0, -128.0, 0.0, 1.0, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfTimerSpeed = this.add(new SliderSetting("TimerSpeed", 5.2, 1.0, 10.0, 0.1, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfFallTime = this.add(new SliderSetting("FallTime", 150.0, 50.0, 500.0, 10.0, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfAttackPackets = this.add(new SliderSetting("AttackPackets", 3.0, 1.0, 10.0, 1.0, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfCycleDelay = this.add(new SliderSetting("CycleDelay", 0.0, 0.0, 500.0, 10.0, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfFallHeight = this.add(new SliderSetting("FallHeight", 120.0, 10.0, 300.0, 5.0, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfAttackRange = this.add(new SliderSetting("AttackRange", 6.0, 1.0, 10.0, 0.1, () -> this.mode.is(Mode.TimerFall)));
    public final SliderSetting tfWallRange = this.add(new SliderSetting("WallRange", 5.5, 0.0, 8.0, 0.1, () -> this.mode.is(Mode.TimerFall)));

    private Phase phase = Phase.INIT;
    private PlayerEntity target;
    private double originX;
    private double originY;
    private double originZ;
    private double groundY;
    private long phaseStartMs;
    private int packetsSent;
    private float savedYaw;
    private float savedPitch;
    private VcPhase vcPhase = VcPhase.WAITING;
    private Entity vcLockedTarget;
    private long vcLastAttack;
    private long vcLandedAt;
    private boolean vcSendingSelf;
    private TfPhase tfPhase = TfPhase.IDLE;
    private double tfOrigX;
    private double tfOrigY;
    private double tfOrigZ;
    private float tfOrigFallDist;
    private boolean tfTimerActive;
    private final Timer tfFallTimer = new Timer();
    private final Timer tfCooldownTimer = new Timer();

    public VoidMace() {
        super("VoidMace", Module.Category.Mace);
        this.setChinese("虚空锤");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.phase = Phase.INIT;
        this.packetsSent = 0;
        this.phaseStartMs = System.currentTimeMillis();
        this.target = null;
        this.vcPhase = VcPhase.WAITING;
        this.vcLockedTarget = null;
        this.vcLastAttack = 0L;
        this.vcLandedAt = 0L;
        this.vcSendingSelf = false;
        this.tfPhase = TfPhase.IDLE;
        this.tfTimerActive = false;
    }

    @Override
    public void onDisable() {
        if (!nullCheck()) {
            if (this.phase == Phase.FALL || this.phase == Phase.STRIKE_TP) {
                this.emergencyReturnVoid();
            }
            if (this.tfPhase == TfPhase.TELEPORT_VOID || this.tfPhase == TfPhase.WAITING_FALL || this.tfPhase == TfPhase.TELEPORT_BACK) {
                this.emergencyReturnTimerVoid();
            }
        }
        this.target = null;
        this.vcLockedTarget = null;
        if (this.tfTimerActive) {
            Vermillion.TIMER.reset();
            this.tfTimerActive = false;
        }
        Vermillion.TIMER.reset();
        RotationManager.fixYaw = 0.0F;
        RotationManager.fixPitch = 0.0F;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck()) return;
        if (!event.isPost()) {
            switch (this.mode.getValue()) {
                case VoidTP -> this.onTickVoidTP();
                case VClip -> this.onTickVClip();
                case TimerFall -> this.onTickTimerFall();
            }
        }
    }

    @EventListener
    public void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(mc.player.isOnGround()));
        }
        if (this.mode.is(Mode.VoidTP) && this.autoRestart.getValue()
                && event.getPacket() instanceof EntityDamageS2CPacket packet
                && mc.world.getEntityById(packet.entityId()) == this.target
                && (this.phase == Phase.ATTACK || this.phase == Phase.COOLDOWN)) {
            if (this.rotate.getValue()) Vermillion.ROTATION.snapBack();
            if (this.lockView.getValue()) {
                RotationManager.fixYaw = 0.0F;
                RotationManager.fixPitch = 0.0F;
            }
            this.phase = Phase.INIT;
            this.phaseStartMs = System.currentTimeMillis();
        }
    }

    @EventListener
    public void onTimer(TimerEvent event) {
        if (this.mode.is(Mode.TimerFall) && this.tfTimerActive) {
            event.set(this.tfTimerSpeed.getValueFloat());
        }
    }

    private void onTickVoidTP() {
        if (!this.checkVoidPrerequisites()) {
            if (this.phase != Phase.FALL && this.phase != Phase.STRIKE_TP) {
                this.phase = Phase.INIT;
            } else {
                this.emergencyReturnVoid();
            }
            return;
        }
        long elapsed = (System.currentTimeMillis() - this.phaseStartMs) / 50L;
        switch (this.phase) {
            case INIT -> {
                this.originX = mc.player.getX();
                this.originY = mc.player.getY();
                this.originZ = mc.player.getZ();
                this.groundY = this.findGroundY((int) this.originX, (int) this.originY, (int) this.originZ);
                this.target = this.findTargetVoid();
                if (this.target == null) {
                    this.phase = Phase.COOLDOWN;
                } else {
                    this.phase = Phase.VOID_TP;
                }
                this.phaseStartMs = System.currentTimeMillis();
            }
            case VOID_TP -> {
                if (this.lockView.getValue()) {
                    this.savedYaw = mc.player.getYaw();
                    this.savedPitch = mc.player.getPitch();
                    RotationManager.fixYaw = this.savedYaw;
                    RotationManager.fixPitch = this.savedPitch;
                }
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.originX, this.voidY.getValue(), this.originZ, false));
                Vermillion.TIMER.set(this.timerSpeed.getValueFloat());
                this.phase = Phase.FALL;
                this.phaseStartMs = System.currentTimeMillis();
            }
            case FALL -> {
                Vermillion.TIMER.reset();
                if (this.lockView.getValue()) {
                    RotationManager.fixYaw = 0.0F;
                    RotationManager.fixPitch = 0.0F;
                }
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.originX, this.groundY, this.originZ, true));
                if (this.rotate.getValue() && this.target != null && this.target.isAlive()) {
                    Vermillion.ROTATION.lookAt(MathUtil.getClosestPointToBox(mc.player.getEyePos(), this.target.getBoundingBox()));
                }
                this.phase = Phase.ATTACK;
                this.packetsSent = 0;
            }
            case STRIKE_TP -> {
                if (this.lockView.getValue()) {
                    RotationManager.fixYaw = 0.0F;
                    RotationManager.fixPitch = 0.0F;
                }
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.originX, this.groundY, this.originZ, true));
                if (this.rotate.getValue() && this.target != null && this.target.isAlive()) {
                    Vermillion.ROTATION.lookAt(MathUtil.getClosestPointToBox(mc.player.getEyePos(), this.target.getBoundingBox()));
                }
                this.phase = Phase.ATTACK;
                this.packetsSent = 0;
            }
            case ATTACK -> {
                if (this.target == null || !this.target.isAlive() || this.target.getHealth() <= 0.0F) {
                    this.finishVoid();
                    return;
                }
                if (this.packetsSent < (int) this.attackPackets.getValue()) {
                    int maceSlot = this.getMaceSlot();
                    if (maceSlot != -1 && this.requireMace.getValue()) {
                        int previous = mc.player.getInventory().selectedSlot;
                        mc.player.getInventory().selectedSlot = maceSlot;
                        mc.interactionManager.attackEntity(mc.player, this.target);
                        if (this.swing.getValue()) mc.player.swingHand(Hand.MAIN_HAND);
                        mc.player.getInventory().selectedSlot = previous;
                    } else {
                        mc.interactionManager.attackEntity(mc.player, this.target);
                        if (this.swing.getValue()) mc.player.swingHand(Hand.MAIN_HAND);
                    }
                    this.packetsSent++;
                }
                if (this.packetsSent >= (int) this.attackPackets.getValue()) {
                    this.finishVoid();
                }
            }
            case COOLDOWN -> {
                if (elapsed >= (long) this.cycleDelay.getValue()) {
                    this.phase = Phase.INIT;
                    this.phaseStartMs = System.currentTimeMillis();
                }
            }
        }
    }

    private void emergencyReturnVoid() {
        Vermillion.TIMER.reset();
        if (mc.player != null && mc.player.networkHandler != null) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.originX, this.groundY, this.originZ, true));
        }
        if (this.lockView.getValue()) {
            RotationManager.fixYaw = 0.0F;
            RotationManager.fixPitch = 0.0F;
        }
        this.phase = Phase.COOLDOWN;
        this.phaseStartMs = System.currentTimeMillis();
    }

    private void finishVoid() {
        if (this.rotate.getValue()) Vermillion.ROTATION.snapBack();
        if (this.lockView.getValue()) {
            RotationManager.fixYaw = 0.0F;
            RotationManager.fixPitch = 0.0F;
        }
        this.phase = Phase.COOLDOWN;
        this.phaseStartMs = System.currentTimeMillis();
    }

    private boolean checkVoidPrerequisites() {
        if (mc.player == null || mc.world == null) return false;
        if (Aura.INSTANCE != null && Aura.INSTANCE.isOn()) {
            return !this.requireMace.getValue() || this.getMaceSlot() != -1;
        }
        return false;
    }

    private PlayerEntity findTargetVoid() {
        Entity auraTarget;
        if (Aura.INSTANCE != null && Aura.INSTANCE.isOn()
                && (auraTarget = Aura.INSTANCE.getTarget(this.targetRange.getValueFloat())) instanceof PlayerEntity player) {
            return player;
        }
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (PlayerEntity candidate : mc.world.getPlayers()) {
            double dist;
            if (candidate != mc.player && candidate.isAlive() && !(candidate.getHealth() <= 0.0F)
                    && !((dist = mc.player.squaredDistanceTo(candidate)) > MathHelper.square(this.targetRange.getValue()))
                    && dist < bestDist) {
                bestDist = dist;
                best = candidate;
            }
        }
        return best;
    }

    private double findGroundY(int x, int y, int z) {
        BlockPos.Mutable pos = new BlockPos.Mutable(x, y, z);
        while (pos.getY() > -64) {
            if (mc.world.getBlockState(pos).isSolidBlock(mc.world, pos)) {
                return pos.getY() + 1.0;
            }
            pos.setY(pos.getY() - 1);
        }
        return this.originY + 1.0;
    }

    private void onTickVClip() {
        if (!this.canVcRun()) return;
        if (this.vcPhase == VcPhase.WAITING) {
            if (System.currentTimeMillis() - this.vcLandedAt >= (long) this.vcLoopDelay.getValue()) {
                this.vcLockedTarget = this.getVcAuraTarget();
                if (this.vcLockedTarget != null) {
                    this.vcPhase = VcPhase.FALLING;
                }
            }
        } else {
            this.tryVcAttack();
        }
    }

    private boolean canVcRun() {
        if (Aura.INSTANCE == null || !Aura.INSTANCE.isOn()) return false;
        boolean hasMace = !this.requireMace.getValue()
                || mc.player.getMainHandStack().getItem() == Items.MACE
                || (this.vcAutoSwitch.getValue() && this.findVcMaceSlot() != -1);
        return hasMace && this.getVcTarget() != null;
    }

    private void tryVcAttack() {
        Entity vcTarget = this.getVcTarget();
        if (vcTarget == null) return;
        if (mc.player.getEyePos().distanceTo(MathUtil.getClosestPointToBox(mc.player.getEyePos(), vcTarget.getBoundingBox())) > this.vcAttackRange.getValue()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - this.vcLastAttack < (long) this.vcAttackDelay.getValue()) return;
        if (this.rotate.getValue()) {
            Vermillion.ROTATION.lookAt(MathUtil.getClosestPointToBox(mc.player.getEyePos(), vcTarget.getBoundingBox()));
        }
        int previousSlot = mc.player.getInventory().selectedSlot;
        boolean switched = this.switchVcToMace();
        if (!this.requireMace.getValue() || mc.player.getMainHandStack().getItem() == Items.MACE) {
            if (this.lockView.getValue()) {
                RotationManager.fixYaw = mc.player.getYaw();
                RotationManager.fixPitch = mc.player.getPitch();
            }
            this.doVcSpoof();
            this.vcSendingSelf = true;
            try {
                mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(vcTarget, mc.player.isSneaking()));
                mc.player.resetLastAttackedTicks();
                if (this.swing.getValue()) {
                    EntityUtil.swingHand(Hand.MAIN_HAND, SwingSide.All);
                }
            } finally {
                this.vcSendingSelf = false;
            }
            if (switched) {
                mc.player.getInventory().selectedSlot = previousSlot;
            }
            if (this.rotate.getValue()) Vermillion.ROTATION.snapBack();
            if (this.lockView.getValue()) {
                RotationManager.fixYaw = 0.0F;
                RotationManager.fixPitch = 0.0F;
            }
            this.vcLastAttack = now;
            this.vcPhase = VcPhase.WAITING;
            this.vcLandedAt = now;
        }
    }

    private void doVcSpoof() {
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        double height = this.vcHeight.getValue();
        for (int i = 0; i < 4; i++) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false));
        }
        double base = Math.max(1.1, Math.min(1000.0, this.vcBase.getValue()));
        double step = Math.max(0.1, Math.min(5.0, this.vcSteps.getValue()));
        for (double exponent = 0.0; Math.pow(base, exponent) < height; exponent += step) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + Math.min(height, Math.pow(base, exponent)), z, false));
        }
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false));
        mc.player.fallDistance = (float) height;
        mc.player.setVelocity(0.0, -0.08, 0.0);
    }

    private Entity getVcTarget() {
        return this.isValidVcTarget(this.vcLockedTarget) ? this.vcLockedTarget : this.getVcAuraTarget();
    }

    private Entity getVcAuraTarget() {
        Entity auraTarget = Aura.INSTANCE != null ? Aura.target : null;
        return this.isValidVcTarget(auraTarget) ? auraTarget : null;
    }

    private boolean isValidVcTarget(Entity entity) {
        if (entity == null || entity == mc.player || !entity.isAlive()) return false;
        if (entity instanceof LivingEntity living && living.isDead()) return false;
        return !this.vcPlayerOnly.getValue() || entity instanceof PlayerEntity;
    }

    private boolean switchVcToMace() {
        if (this.vcAutoSwitch.getValue() && mc.player.getMainHandStack().getItem() != Items.MACE) {
            int slot = this.findVcMaceSlot();
            if (slot != -1 && slot != mc.player.getInventory().selectedSlot) {
                mc.player.getInventory().selectedSlot = slot;
                return true;
            }
        }
        return false;
    }

    private int findVcMaceSlot() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == Items.MACE) return i;
        }
        return -1;
    }

    private void onTickTimerFall() {
        if (this.requireMace.getValue() && mc.player.getMainHandStack().getItem() != Items.MACE) {
            if (this.tfTimerActive) {
                Vermillion.TIMER.reset();
                this.tfTimerActive = false;
            }
            this.tfPhase = TfPhase.IDLE;
            return;
        }
        switch (this.tfPhase) {
            case IDLE -> this.runTimerFallOneTick();
            case TELEPORT_VOID, WAITING_FALL, TELEPORT_BACK -> this.emergencyReturnTimerVoid();
            case ATTACKING -> {
                Entity tfTarget = this.getTfTarget();
                if (tfTarget == null) {
                    this.tfCooldownTimer.reset();
                    this.tfPhase = TfPhase.COOLDOWN;
                    return;
                }
                if (this.rotate.getValue()) {
                    Vermillion.ROTATION.lookAt(MathUtil.getClosestPointToBox(mc.player.getEyePos(), tfTarget.getBoundingBox()));
                }
                int packets = this.tfAttackPackets.getValueInt();
                for (int i = 0; i < packets; i++) {
                    mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(tfTarget, mc.player.isSneaking()));
                }
                if (this.swing.getValue()) {
                    EntityUtil.swingHand(Hand.MAIN_HAND, SwingSide.All);
                }
                if (this.rotate.getValue()) Vermillion.ROTATION.snapBack();
                this.tfCooldownTimer.reset();
                this.tfPhase = TfPhase.COOLDOWN;
            }
            case COOLDOWN -> {
                if (this.tfCooldownTimer.passedMs(this.tfCycleDelay.getValue())) {
                    this.tfPhase = TfPhase.IDLE;
                }
            }
        }
    }

    private void runTimerFallOneTick() {
        Entity tfTarget = this.getTfTarget();
        if (tfTarget == null) return;
        this.tfOrigX = mc.player.getX();
        this.tfOrigY = mc.player.getY();
        this.tfOrigZ = mc.player.getZ();
        this.tfOrigFallDist = mc.player.fallDistance;
        if (this.lockView.getValue()) {
            RotationManager.fixYaw = mc.player.getYaw();
            RotationManager.fixPitch = mc.player.getPitch();
        }
        boolean teleported = false;
        try {
            double voidYValue = this.tfVoidY.getValue();
            Vermillion.TIMER.set(this.tfTimerSpeed.getValueFloat());
            this.tfTimerActive = true;
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.tfOrigX, voidYValue, this.tfOrigZ, false));
            teleported = true;
            mc.player.setPosition(this.tfOrigX, voidYValue, this.tfOrigZ);
            mc.player.fallDistance = this.tfFallHeight.getValueFloat();
        } finally {
            if (teleported) {
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.tfOrigX, this.tfOrigY, this.tfOrigZ, false));
                mc.player.setPosition(this.tfOrigX, this.tfOrigY, this.tfOrigZ);
            }
            mc.player.fallDistance = this.tfOrigFallDist;
            if (this.tfTimerActive) {
                Vermillion.TIMER.reset();
                this.tfTimerActive = false;
            }
            if (this.lockView.getValue()) {
                RotationManager.fixYaw = 0.0F;
                RotationManager.fixPitch = 0.0F;
            }
        }
        this.tfPhase = TfPhase.ATTACKING;
    }

    private void emergencyReturnTimerVoid() {
        if (this.tfTimerActive) {
            Vermillion.TIMER.reset();
            this.tfTimerActive = false;
        }
        if (mc.player != null && mc.player.networkHandler != null) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(this.tfOrigX, this.tfOrigY, this.tfOrigZ, false));
            mc.player.setPosition(this.tfOrigX, this.tfOrigY, this.tfOrigZ);
            mc.player.fallDistance = this.tfOrigFallDist;
        }
        RotationManager.fixYaw = 0.0F;
        RotationManager.fixPitch = 0.0F;
        this.tfCooldownTimer.reset();
        this.tfPhase = TfPhase.COOLDOWN;
    }

    private Entity getTfTarget() {
        if (Aura.INSTANCE == null || !Aura.INSTANCE.isOn()) return null;
        Entity auraTarget = Aura.target;
        if (!this.isValidTfTarget(auraTarget)) return null;
        Vec3d closest = MathUtil.getClosestPointToBox(mc.player.getEyePos(), auraTarget.getBoundingBox());
        double dist = mc.player.getEyePos().distanceTo(closest);
        if (mc.player.canSee(auraTarget)) {
            return dist > this.tfAttackRange.getValue() ? null : auraTarget;
        }
        return dist > this.tfWallRange.getValue() ? null : auraTarget;
    }

    private boolean isValidTfTarget(Entity entity) {
        if (entity == null || entity == mc.player || !entity.isAlive()) return false;
        if (entity instanceof LivingEntity living && living.isDead()) return false;
        return !(entity instanceof PlayerEntity player) || !Vermillion.FRIEND.isFriend(player);
    }

    private int getMaceSlot() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == Items.MACE) return i;
        }
        return -1;
    }
}
