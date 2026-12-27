package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.ElytraAvoidRules;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.player.AutoArmor;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * ElytraFly Control 模式下的高速公路自动飞行助手。
 * 前进/升降通过意图直接交给 ElytraFly，避障与视角由本模块转向完成，不改玩家坐标。
 */
public class ElytraHelper extends Module {
    public static ElytraHelper INSTANCE;

    /** 高度保持的滞回容差（格）。 */
    private static final double HEIGHT_TOLERANCE = 1.5;
    /** 绕过障碍后保持偏航的 tick 数，避免刚转过弯就回正再次撞上。 */
    private static final int STEER_HOLD_TICKS = 12;
    /** 候选航向的角度步长。 */
    private static final int STEER_STEP = 15;

    private final BooleanSetting maintainY = this.add(new BooleanSetting("MaintainY", true));
    /** 关闭时维持“开启模块那一刻的高度”，避免默认的固定高度把飞机一直拉高。 */
    private final BooleanSetting useBaseY = this.add(new BooleanSetting("UseBaseY", false));
    private final SliderSetting baseY = this.add(new SliderSetting("BaseY", 120.0, -64.0, 320.0, 1.0).setSuffix("y"));
    private final BooleanSetting lockView = this.add(new BooleanSetting("LockView", true));
    private final SliderSetting turnSpeed = this.add(new SliderSetting("TurnSpeed", 12.0, 2.0, 40.0, 1.0,
            this.lockView::isOpen).setSuffix("°/t"));
    /** 相对开启时朝向的航向偏移，0 表示沿着开启时的方向飞。 */
    private final SliderSetting heading = this.add(new SliderSetting("Heading", 0.0, -180.0, 180.0, 1.0,
            this.lockView::isOpen).setSuffix("°"));
    private final SliderSetting scanRange = this.add(new SliderSetting("ScanRange", 8.0, 2.0, 24.0, 0.5).setSuffix("m"));
    private final SliderSetting sensitivity = this.add(new SliderSetting("Sensitivity", 5.0, 1.0, 10.0, 1.0));
    private final SliderSetting avoidTurn = this.add(new SliderSetting("AvoidTurn", 45.0, 15.0, 90.0, 15.0).setSuffix("°"));
    /** 视角未锁定时用左右横移代替转向。 */
    private final BooleanSetting avoidStrafe = this.add(new BooleanSetting("AvoidStrafe", true));
    /** 仅当 ElytraFly 处于 Control 模式时接管，避免与其他飞行模式冲突。 */
    private final BooleanSetting requireControl = this.add(new BooleanSetting("RequireControlMode", true));
    private final BooleanSetting autoReplace = this.add(new BooleanSetting("AutoReplaceElytra", true));
    /** 自动换鞘翅时短暂暂停 AutoArmor，避免两边同时操作胸甲互相覆盖。 */
    private final BooleanSetting pauseAutoArmor = this.add(new BooleanSetting("PauseAutoArmor", true,
            this.autoReplace::isOpen));
    private final SliderSetting minDurability = this.add(new SliderSetting("MinDurability", 10.0, 1.0, 100.0, 1.0,
            this.autoReplace::isOpen));
    private final BooleanSetting warnLowDurability = this.add(new BooleanSetting("DurabilityWarn", true));
    private final BooleanSetting debug = this.add(new BooleanSetting("Debug", false));

    private final Timer durabilityWarnTimer = new Timer();
    private final Timer replaceTimer = new Timer();
    private final Timer debugTimer = new Timer();

    private boolean keysCaptured;
    private boolean prevForward;
    private boolean prevLeft;
    private boolean prevRight;
    private boolean prevJump;
    private boolean prevSneak;
    private float appliedForward;
    private float appliedStrafe;
    private boolean appliedAscend;
    private boolean appliedDescend;
    /** 开启时记录的航向与高度，作为自动巡航的基准。 */
    private float baseYaw;
    private double startY;
    private boolean baseCaptured;
    private boolean flightCaptured;
    private int steerOffset;
    private int steerHoldTicks;
    private boolean ascendingHeld;
    private boolean descendingHeld;
    private int scanFailures;
    private boolean fallback;
    private boolean fallbackWarned;
    private boolean boxed;
    private long lastScanNanos;
    private long lastScanAge = -1L;
    private double lastProbe;
    private double lastCenter;
    private double lastChosen;
    private boolean overBudget;
    private boolean lowDurability;
    private String status = "IDLE";
    private boolean autoArmorPaused;
    private long resumeAutoArmorAt;

    public ElytraHelper() {
        super("ElytraHelper", "Highway elytra autopilot for ElytraFly control mode.", Module.Category.Movement);
        this.setChinese("鞘翅助手");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.resetState();
        if (nullCheck()) return;
        this.baseYaw = mc.player.getYaw();
        this.startY = mc.player.getY();
        this.baseCaptured = true;
        // 开启时立即回显前置条件，便于判断为什么没有接管
        boolean elytraOn = ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn();
        String mode = ElytraFly.INSTANCE != null ? String.valueOf(ElytraFly.INSTANCE.mode.getValue()) : "null";
        CommandManager.sendMessage("§b[ElytraHelper] §f已开启：需 ElytraFly=Control 且滑翔中才接管（当前 ElytraFly="
                + (elytraOn ? "开启" : "关闭") + ", 模式=" + mode
                + ", 滑翔=" + (mc.player.isFallFlying() ? "是" : "否")
                + ", 基准高度=" + ((int) this.startY) + "）");
    }

    @Override
    public void onDisable() {
        this.releaseKeys();
        this.resumeAutoArmor();
        this.resetState();
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost() || nullCheck()) return;
        this.resumeAutoArmorIfNeeded();
        if (this.debug.getValue() && this.debugTimer.passed(1_000L)) {
            this.debugTimer.reset();
            double speedKmh = Math.hypot(mc.player.getX() - mc.player.prevX,
                    mc.player.getZ() - mc.player.prevZ) * 72.0;
            CommandManager.sendMessage("§7[ElytraHelper] flying=" + this.isFlying()
                    + " control=" + this.isControlMode() + " status=" + this.getStatus()
                    + " steer=" + this.steerOffset
                    + " yaw=" + String.format("%.0f", mc.player.getYaw()) + "->"
                    + String.format("%.0f", this.desiredYaw()) + " alt=" + String.format("%.1f", mc.player.getY())
                    + "/" + String.format("%.1f", this.targetY())
                    + " clear(center=" + String.format("%.1f", this.lastCenter)
                    + ",chosen=" + String.format("%.1f", this.lastChosen)
                    + ",probe=" + String.format("%.1f", this.lastProbe) + ")"
                    + " move(asc=" + this.appliedAscend + ",desc=" + this.appliedDescend + ")"
                    + " spd=" + String.format("%.1f", speedKmh) + "km/h");
        }
        // 耐久检查在飞行/地面都执行，低耐久时空中也会立即更换
        this.checkDurability();
        if (!this.isFlying()) {
            this.flightCaptured = false;
            this.steerOffset = 0;
            this.steerHoldTicks = 0;
            if (this.keysCaptured) {
                this.releaseKeys();
            }
            this.status = mc.player.isFallFlying() ? "WAIT-CONTROL" : "IDLE";
            return;
        }
        // 起飞后按当前高度作为巡航基准，避免在地面开启模块时把高度锁在地面
        if (!this.flightCaptured) {
            this.flightCaptured = true;
            this.startY = mc.player.getY();
        }
        if (!this.isControlMode()) {
            if (this.keysCaptured) {
                this.releaseKeys();
            }
            this.status = "WAIT-CONTROL";
            return;
        }
        // 每 tick 最多执行一次检测
        if (mc.player.age == this.lastScanAge) return;
        this.lastScanAge = mc.player.age;

        long start = System.nanoTime();
        try {
            this.controlStep();
            this.scanFailures = 0;
            this.fallback = false;
        } catch (Throwable throwable) {
            ++this.scanFailures;
            this.fallback = ElytraAvoidRules.shouldFallback(this.scanFailures);
            if (this.fallback && !this.fallbackWarned) {
                this.fallbackWarned = true;
                CommandManager.sendMessage("§e[ElytraHelper] 障碍检测异常，已进入保守上升兜底");
            }
        }
        this.lastScanNanos = System.nanoTime() - start;
        this.overBudget = this.lastScanNanos > 1_000_000L;
    }

    private void resetState() {
        this.keysCaptured = false;
        this.appliedForward = 0.0f;
        this.appliedStrafe = 0.0f;
        this.appliedAscend = false;
        this.appliedDescend = false;
        this.steerOffset = 0;
        this.steerHoldTicks = 0;
        this.baseCaptured = false;
        this.flightCaptured = false;
        this.ascendingHeld = false;
        this.descendingHeld = false;
        this.scanFailures = 0;
        this.fallback = false;
        this.fallbackWarned = false;
        this.boxed = false;
        this.lastScanNanos = 0L;
        this.lastScanAge = -1L;
        this.lastProbe = 0.0;
        this.lastCenter = 0.0;
        this.lastChosen = 0.0;
        this.overBudget = false;
        this.lowDurability = false;
        this.status = "IDLE";
    }

    /** 供外部查询：当前是否正在自动驾驶。 */
    public boolean isActive() {
        return this.isOn() && this.isFlying() && this.isControlMode();
    }

    /** 供 ElytraFly 读取：本模块是否要上升（等价于按住空格）。 */
    public boolean wantAscend() {
        return this.appliedAscend;
    }

    /** 供 ElytraFly 读取：本模块是否要下降（等价于按住 Shift）。 */
    public boolean wantDescend() {
        return this.appliedDescend;
    }

    /** 供 ElytraFly 读取：前进输入（0 或 1）。 */
    public float forwardInput() {
        return this.appliedForward;
    }

    /** 供 ElytraFly 读取：横移输入（左 -1，右 +1）。 */
    public float strafeInput() {
        return this.appliedStrafe;
    }

    /** ElytraFly 的 Packet/模拟飞行不一定改变客户端滑翔状态，统一用它的判定。 */
    private boolean isFlying() {
        if (mc.player == null) return false;
        if (ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn()) {
            return ElytraFly.INSTANCE.isFallFlying();
        }
        return mc.player.isFallFlying();
    }

    /** 供外部查询：当前状态文本。 */
    public String getStatus() {
        if (!this.isOn() || mc.player == null) return "IDLE";
        if (!this.isFlying()) return "IDLE";
        if (!this.isControlMode()) return "WAIT-CONTROL";
        String base = this.fallback ? "FALLBACK" : this.status;
        if (this.lowDurability) base += "|LOW-DURA";
        if (this.overBudget) base += "|SLOW";
        return base;
    }

    /** 最近一次障碍扫描耗时（毫秒）。 */
    public double getLastScanMillis() {
        return this.lastScanNanos / 1_000_000.0;
    }

    @Override
    public String getInfo() {
        return this.getStatus();
    }

    private boolean isControlMode() {
        if (!this.requireControl.getValue()) return true;
        return ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn()
                && ElytraFly.INSTANCE.mode.is(ElytraFly.Mode.Control);
    }

    /** 目标巡航高度：UseBaseY 用固定高度，否则维持开启时的高度。 */
    private double targetY() {
        return this.useBaseY.getValue() ? this.baseY.getValue() : this.startY;
    }

    private float desiredYaw() {
        return MathHelper.wrapDegrees(this.baseYaw + this.heading.getValueFloat() + this.steerOffset);
    }

    /**
     * 一次完整的控制循环：多航向探测 -> 选绕障方向 -> 视角/高度/前进输出。
     */
    private void controlStep() {
        // 若开启时不在世界里，进入飞行后补抓一次基准航向/高度
        if (!this.baseCaptured) {
            this.baseYaw = mc.player.getYaw();
            this.startY = mc.player.getY();
            this.baseCaptured = true;
        }
        double range = this.scanRange.getValue();
        // 速度越快探测越远，给转向留出反应时间
        double probe = Math.max(range, Math.min(mc.player.getVelocity().horizontalLength() * 6.0, 32.0));
        double threshold = range * (0.65 + this.sensitivity.getValue() * 0.035);
        Vec3d eye = mc.player.getEyePos();
        float base = MathHelper.wrapDegrees(this.baseYaw + this.heading.getValueFloat());

        int[] offsets = this.buildOffsets();
        double[] clearances = new double[offsets.length];
        for (int i = 0; i < offsets.length; ++i) {
            clearances[i] = this.clearance(eye, base + offsets[i], probe);
        }
        this.lastProbe = probe;
        this.lastCenter = clearances[0];

        // 已经在绕障时，只要基准方向仍被堵且当前偏航通畅就继续，避免转过去又立刻回正撞墙
        boolean keepSteer = false;
        if (this.steerOffset != 0 && this.lastCenter < threshold) {
            for (int i = 0; i < offsets.length; ++i) {
                if (offsets[i] == this.steerOffset && clearances[i] >= threshold) {
                    keepSteer = true;
                    break;
                }
            }
        }
        if (!keepSteer) {
            int steer = ElytraAvoidRules.chooseSteer(offsets, clearances, threshold);
            if (steer != 0) {
                this.steerOffset = steer;
                this.steerHoldTicks = STEER_HOLD_TICKS;
            } else if (this.steerHoldTicks > 0) {
                --this.steerHoldTicks;
            } else {
                this.steerOffset = 0;
            }
        }
        this.lastChosen = this.clearance(eye, base + this.steerOffset, probe);

        // 贴地保护：脚下很近且正在下坠
        double below = this.ray(eye, new Vec3d(0.0, -1.0, 0.0), 4.0);
        boolean pullUp = below < 1.2 && mc.player.getVelocity().y < -0.05;

        boolean ascend = false;
        boolean descend = false;
        if (this.fallback || pullUp) {
            ascend = true;
        } else if (this.maintainY.getValue()) {
            double target = this.targetY();
            double y = mc.player.getY();
            this.ascendingHeld = ElytraAvoidRules.shouldAscend(y, target, HEIGHT_TOLERANCE, this.ascendingHeld);
            this.descendingHeld = !this.ascendingHeld
                    && ElytraAvoidRules.shouldDescend(y, target, HEIGHT_TOLERANCE, this.descendingHeld);
            ascend = this.ascendingHeld;
            descend = this.descendingHeld;
        }

        // 绕障方向上仍然没有通路：尝试越过或钻过障碍
        this.boxed = this.lastChosen < threshold;
        if (this.boxed && !this.fallback) {
            float dir = base + this.steerOffset;
            double above = this.ray(eye, Vec3d.fromPolar(-45.0f, dir), probe * 0.6);
            double under = this.ray(eye, Vec3d.fromPolar(45.0f, dir), probe * 0.6);
            if (above >= 2.0) {
                ascend = true;
                descend = false;
            } else if (under >= 2.0 && !pullUp) {
                descend = true;
                ascend = false;
            } else {
                // 上下都堵：仍然向上抬，至少避免直接撞在障碍正面
                ascend = true;
            }
        }

        this.applyView(base + this.steerOffset, ascend, descend);

        boolean strafeLeft = false;
        boolean strafeRight = false;
        if (!this.lockView.getValue() && this.avoidStrafe.getValue() && this.steerOffset != 0) {
            strafeLeft = this.steerOffset < 0;
            strafeRight = this.steerOffset > 0;
        }

        if (this.fallback) {
            this.status = "FALLBACK";
        } else if (pullUp) {
            this.status = "PULL-UP";
        } else if (this.steerOffset != 0) {
            this.status = this.steerOffset < 0 ? "TURN-L" : "TURN-R";
        } else if (this.boxed) {
            this.status = ascend ? "CLIMB" : (descend ? "DIVE" : "BLOCKED");
        } else if (ascend) {
            this.status = "ASCEND";
        } else if (descend) {
            this.status = "DESCEND";
        } else {
            this.status = "CRUISE";
        }

        this.applyKeys(true, strafeLeft, strafeRight, ascend, descend);
    }

    /** 候选航向：0 在首位，之后按角度从小到大交替左右展开。 */
    private int[] buildOffsets() {
        int steps = Math.max(1, (int) Math.round(this.avoidTurn.getValueFloat() / STEER_STEP));
        int[] offsets = new int[1 + steps * 2];
        offsets[0] = 0;
        for (int i = 1; i <= steps; ++i) {
            offsets[1 + (i - 1) * 2] = -i * STEER_STEP;
            offsets[2 + (i - 1) * 2] = i * STEER_STEP;
        }
        return offsets;
    }

    /** 某个航向上的可通行距离：同时探测视平线与下移一格的射线，防止漏掉矮障碍。 */
    private double clearance(Vec3d eye, float yaw, double probe) {
        Vec3d dir = Vec3d.fromPolar(0.0f, yaw);
        double high = this.ray(eye, dir, probe);
        double low = this.ray(eye.add(0.0, -1.0, 0.0), dir, probe);
        return Math.min(high, low);
    }

    private double ray(Vec3d from, Vec3d direction, double range) {
        Vec3d to = from.add(direction.multiply(range));
        BlockHitResult result = mc.world.raycast(new RaycastContext(from, to,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return result.getType() == HitResult.Type.MISS ? range : from.distanceTo(result.getPos());
    }

    /** 视角锁定：平滑转向目标航向，并按升降给出俯仰，让画面跟随飞行。 */
    private void applyView(float targetYaw, boolean ascend, boolean descend) {
        if (!this.lockView.getValue()) return;
        float turn = this.turnSpeed.getValueFloat();
        float currentYaw = mc.player.getYaw();
        float delta = MathHelper.wrapDegrees(targetYaw - currentYaw);
        float nextYaw = Math.abs(delta) <= turn ? targetYaw : currentYaw + Math.signum(delta) * turn;
        mc.player.setYaw(MathHelper.wrapDegrees(nextYaw));

        float targetPitch = ascend ? -8.0f : (descend ? 8.0f : 0.0f);
        float currentPitch = mc.player.getPitch();
        float pitchDelta = targetPitch - currentPitch;
        float pitchStep = 6.0f;
        float nextPitch = Math.abs(pitchDelta) <= pitchStep ? targetPitch : currentPitch + Math.signum(pitchDelta) * pitchStep;
        mc.player.setPitch(nextPitch);
    }

    private void applyKeys(boolean forward, boolean left, boolean right, boolean jump, boolean sneak) {
        this.appliedForward = forward ? 1.0f : 0.0f;
        // 与原版 Input 一致：左为 +1，右为 -1
        this.appliedStrafe = left ? 1.0f : (right ? -1.0f : 0.0f);
        this.appliedAscend = jump;
        this.appliedDescend = sneak;
        if (!this.keysCaptured) {
            this.prevForward = mc.options.forwardKey.isPressed();
            this.prevLeft = mc.options.leftKey.isPressed();
            this.prevRight = mc.options.rightKey.isPressed();
            this.prevJump = mc.options.jumpKey.isPressed();
            this.prevSneak = mc.options.sneakKey.isPressed();
            this.keysCaptured = true;
        }
        mc.options.forwardKey.setPressed(forward);
        mc.options.leftKey.setPressed(left);
        mc.options.rightKey.setPressed(right);
        mc.options.jumpKey.setPressed(jump);
        mc.options.sneakKey.setPressed(sneak);
    }

    private void releaseKeys() {
        this.appliedForward = 0.0f;
        this.appliedStrafe = 0.0f;
        this.appliedAscend = false;
        this.appliedDescend = false;
        if (!this.keysCaptured) return;
        mc.options.forwardKey.setPressed(this.prevForward);
        mc.options.leftKey.setPressed(this.prevLeft);
        mc.options.rightKey.setPressed(this.prevRight);
        mc.options.jumpKey.setPressed(this.prevJump);
        mc.options.sneakKey.setPressed(this.prevSneak);
        this.keysCaptured = false;
    }

    private void checkDurability() {
        ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof ElytraItem)) {
            this.lowDurability = false;
            return;
        }
        int remaining = chest.getMaxDamage() - chest.getDamage();
        this.lowDurability = remaining <= this.minDurability.getValueInt();
        if (!this.lowDurability) return;
        if (this.warnLowDurability.getValue() && this.durabilityWarnTimer.passed(10_000L)) {
            this.durabilityWarnTimer.reset();
            CommandManager.sendMessage("§e[ElytraHelper] 鞘翅耐久不足（剩余 " + remaining + "），自动更换");
        }
        this.tryReplaceElytra(chest, remaining);
    }

    /**
     * 低耐久立即更换，空中也执行；优先使用快捷栏 SWAP（原子交换），否则用三次 PICKUP。
     * AutoArmor 若同时操作胸甲，会在下一轮检测中重试，直到换上耐久更高的鞘翅。
     */
    private void tryReplaceElytra(ItemStack current, int currentRemaining) {
        if (!this.autoReplace.getValue()) return;
        if (mc.currentScreen != null || mc.player.currentScreenHandler == null) return;
        if (!this.replaceTimer.passed(500L)) return;

        int[] spare = this.findBestSpareElytra(currentRemaining);
        int hotbar = spare[0];
        int inventory = spare[1];
        if (hotbar == -1 && inventory == -1) return;
        this.replaceTimer.reset();
        this.pauseAutoArmorForSwap();
        if (hotbar != -1) {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, 6, hotbar, SlotActionType.SWAP, mc.player);
        } else {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, inventory, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, 6, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, inventory, 0, SlotActionType.PICKUP, mc.player);
        }
        EntityUtil.syncInventory();
    }

    /** 换鞘翅前短暂关闭 AutoArmor，避免它同时操作胸甲导致覆盖。 */
    private void pauseAutoArmorForSwap() {
        if (!this.pauseAutoArmor.getValue()) return;
        if (AutoArmor.INSTANCE == null || !AutoArmor.INSTANCE.isOn()) return;
        AutoArmor.INSTANCE.setState(false);
        this.autoArmorPaused = true;
        this.resumeAutoArmorAt = System.currentTimeMillis() + 300L;
    }

    private void resumeAutoArmorIfNeeded() {
        if (this.autoArmorPaused && System.currentTimeMillis() >= this.resumeAutoArmorAt) {
            this.resumeAutoArmor();
        }
    }

    private void resumeAutoArmor() {
        if (!this.autoArmorPaused) return;
        this.autoArmorPaused = false;
        if (AutoArmor.INSTANCE != null) {
            AutoArmor.INSTANCE.setState(true);
        }
    }

    /**
     * 返回 {快捷栏槽位, 背包槽位}；只接受剩余耐久高于当前鞘翅的备用鞘翅。
     */
    private int[] findBestSpareElytra(int currentRemaining) {
        int bestHotbar = -1;
        int bestHotbarRemaining = currentRemaining;
        int bestInventory = -1;
        int bestInventoryRemaining = currentRemaining;
        for (int i = 0; i < 36; ++i) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!(stack.getItem() instanceof ElytraItem) || !ElytraItem.isUsable(stack)) continue;
            int remaining = stack.getMaxDamage() - stack.getDamage();
            if (i < 9) {
                if (remaining > bestHotbarRemaining) {
                    bestHotbarRemaining = remaining;
                    bestHotbar = i;
                }
            } else if (remaining > bestInventoryRemaining) {
                bestInventoryRemaining = remaining;
                bestInventory = i;
            }
        }
        return new int[]{bestHotbar, bestInventory};
    }
}
