package dev.speedom.vermillion.mod.modules.impl.player;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.ClickBlockEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.utils.math.Easing;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.asm.accessors.IPlayerMoveC2SPacket;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.enums.SwingSide;
import dev.speedom.vermillion.mod.modules.settings.impl.BindSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.text.DecimalFormat;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * 发包挖掘 / 双倍挖掘（移植自 Lalahack SpeedMineModule）。
 */
public class SpeedMine extends Module {
    public static SpeedMine INSTANCE;
    public static BlockPos blockPos;
    public static double ratio;
    public static boolean flagValue;
    public static boolean blockBreakable;
    public static volatile BlockPos noCollidePos;

    private final EnumSetting<Page> page = this.add(new EnumSetting<>("Page", Page.GENERAL));
    private final BooleanSetting deferBreakActions = this.add(new BooleanSetting("1.21", false, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting noCollide = this.add(new BooleanSetting("NoCollide", false, () -> this.page.getValue() == Page.GENERAL));
    private final SliderSetting range = this.add(new SliderSetting("Range", 6.0, 3.0, 10.0, 0.1, () -> this.page.getValue() == Page.GENERAL));
    private final SliderSetting stopDelay = this.add(new SliderSetting("StopDelay", 0.0, 0.0, 500.0, 1.0, () -> this.page.getValue() == Page.GENERAL));
    private final SliderSetting startDelay = this.add(new SliderSetting("StartDelay", 0.0, 0.0, 500.0, 1.0, () -> this.page.getValue() == Page.GENERAL));
    private final SliderSetting damage = this.add(new SliderSetting("Damage", 0.64, 0.0, 2.0, 0.01, () -> this.page.getValue() == Page.GENERAL));
    private final SliderSetting maxBreak = this.add(new SliderSetting("MaxBreak", 20, 0, 20, () -> this.page.getValue() == Page.GENERAL));
    private final EnumSetting<Timing> timing = this.add(new EnumSetting<>("Timing", Timing.ALL, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting grimDisabler = this.add(new BooleanSetting("GrimDisabler", false, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting instant = this.add(new BooleanSetting("Instant", true, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting wait = this.add(new BooleanSetting("Wait", true,
            () -> this.page.getValue() == Page.GENERAL && !this.instant.getValue()));
    private final BooleanSetting mineAir = this.add(new BooleanSetting("MineAir", true,
            () -> this.page.getValue() == Page.GENERAL && this.wait.getValue() && !this.instant.getValue()));
    private final BooleanSetting doubleBreak = this.add(new BooleanSetting("DoubleBreak", true, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting doubleMineSwitcher = this.add(new BooleanSetting("DoubleMineSwitcher", true,
            () -> this.page.getValue() == Page.GENERAL && this.doubleBreak.getValue()));
    private final SliderSetting keepTime = this.add(new SliderSetting("KeepTime", 600.0, 0.0, 2000.0, 1.0,
            () -> this.page.getValue() == Page.GENERAL && this.doubleMineSwitcher.getValue()));
    private final EnumSetting<SwitchMode> switchMode = this.add(new EnumSetting<>("SwitchMode", SwitchMode.INVENTORY, () -> this.page.getValue() == Page.GENERAL));
    private final SliderSetting doubleDelay = this.add(new SliderSetting("DoubleDelay", 50.0, 0.0, 500.0, 1.0,
            () -> this.page.getValue() == Page.GENERAL && this.doubleBreak.getValue()));
    private final SliderSetting start = this.add(new SliderSetting("Start", 0.9, 0.0, 2.0, 0.01,
            () -> this.page.getValue() == Page.GENERAL && this.doubleBreak.getValue()));
    private final SliderSetting timeOut = this.add(new SliderSetting("TimeOut", 1.52, 0.0, 2.0, 0.01,
            () -> this.page.getValue() == Page.GENERAL && this.doubleBreak.getValue()));
    private final BooleanSetting setAir = this.add(new BooleanSetting("SetAir", false, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting swing = this.add(new BooleanSetting("Swing", false, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting endSwing = this.add(new BooleanSetting("EndSwing", false, () -> this.page.getValue() == Page.GENERAL));
    private final EnumSetting<SwingSide> swingSide = this.add(new EnumSetting<>("SwingSide", SwingSide.Server, () -> this.page.getValue() == Page.GENERAL));

    private final BooleanSetting unbreakableCancel = this.add(new BooleanSetting("UnbreakableCancel", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting switchReset = this.add(new BooleanSetting("SwitchReset", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting preferWeb = this.add(new BooleanSetting("PreferWeb", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting preferHead = this.add(new BooleanSetting("PreferHead", true, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting farCancel = this.add(new BooleanSetting("FarCancel", true, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting onlyGround = this.add(new BooleanSetting("OnlyGround", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting webBypass = this.add(new BooleanSetting("WebBypass", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting noWeb = this.add(new BooleanSetting("NoWeb", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting checkWeb = this.add(new BooleanSetting("CheckWeb", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting checkGround = this.add(new BooleanSetting("CheckGround", false, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting smart = this.add(new BooleanSetting("Smart", true, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting usingPause = this.add(new BooleanSetting("UsingPause", true, () -> this.page.getValue() == Page.CHECK));
    private final BooleanSetting allowOffhand = this.add(new BooleanSetting("AllowOffhand", true,
            () -> this.page.getValue() == Page.CHECK && this.usingPause.getValue()));
    private final BooleanSetting bypassGround = this.add(new BooleanSetting("BypassGround", true, () -> this.page.getValue() == Page.CHECK));
    private final SliderSetting bypassTime = this.add(new SliderSetting("BypassTime", 800.0, 0.0, 2000.0, 1.0,
            () -> this.page.getValue() == Page.CHECK && this.bypassGround.getValue()));
    private final BindSetting pause = this.add(new BindSetting("Pause", -1, () -> this.page.getValue() == Page.CHECK));

    private final BooleanSetting startRotate = this.add(new BooleanSetting("StartRotate", true, () -> this.page.getValue() == Page.ROTATION));
    private final BooleanSetting endRotate = this.add(new BooleanSetting("EndRotate", true, () -> this.page.getValue() == Page.ROTATION));
    private final BooleanSetting doubleEndRotate = this.add(new BooleanSetting("DoubleEndRotate", true,
            () -> this.page.getValue() == Page.ROTATION && this.doubleBreak.getValue()));
    private final BooleanSetting doubleStartRotate = this.add(new BooleanSetting("DoubleStartRotate", false,
            () -> this.page.getValue() == Page.ROTATION && this.doubleBreak.getValue()));
    private final SliderSetting sync = this.add(new SliderSetting("Sync", 300.0, 0.0, 1000.0, 1.0, () -> this.page.getValue() == Page.ROTATION));
    private final BooleanSetting yawStep = this.add(new BooleanSetting("YawStep", true, () -> this.page.getValue() == Page.ROTATION));
    private final BooleanSetting fallFlying = this.add(new BooleanSetting("FallFlying", true,
            () -> this.page.getValue() == Page.ROTATION && this.yawStep.getValue()));
    private final SliderSetting steps = this.add(new SliderSetting("Steps", 1.0, 0.0, 1.0, 0.01,
            () -> this.page.getValue() == Page.ROTATION && this.yawStep.getValue()));
    private final BooleanSetting onlyLooking = this.add(new BooleanSetting("OnlyLooking", false,
            () -> this.page.getValue() == Page.ROTATION && this.yawStep.getValue()));
    private final SliderSetting fov = this.add(new SliderSetting("Fov", 360.0, 0.0, 360.0, 0.1,
            () -> this.page.getValue() == Page.ROTATION && this.yawStep.getValue() && this.onlyLooking.getValue()));
    private final SliderSetting priority = this.add(new SliderSetting("Priority", 100.0, 0.0, 1000000.0, 1.0, () -> this.page.getValue() == Page.ROTATION));
    private final EnumSetting<RotateMode> rotateMode = this.add(new EnumSetting<>("RotateMode", RotateMode.NONE, () -> this.page.getValue() == Page.ROTATION));

    private final BooleanSetting crystal = this.add(new BooleanSetting("Crystal", true, () -> this.page.getValue() == Page.PLACE));
    private final BooleanSetting onlyCev = this.add(new BooleanSetting("OnlyCev", false,
            () -> this.page.getValue() == Page.PLACE && this.crystal.getValue()));
    private final BooleanSetting waitPlace = this.add(new BooleanSetting("WaitPlace", true,
            () -> this.page.getValue() == Page.PLACE && this.crystal.getValue()));
    private final BooleanSetting spamPlace = this.add(new BooleanSetting("SpamPlace", false,
            () -> this.page.getValue() == Page.PLACE && this.crystal.getValue()));
    private final BooleanSetting afterBreak = this.add(new BooleanSetting("AfterBreak", true,
            () -> this.page.getValue() == Page.PLACE && this.crystal.getValue()));
    private final BooleanSetting detectProgress = this.add(new BooleanSetting("DetectProgress", true,
            () -> this.page.getValue() == Page.PLACE && this.crystal.getValue()));
    private final SliderSetting progress = this.add(new SliderSetting("Progress", 0.9, 0.0, 1.0, 0.01,
            () -> this.page.getValue() == Page.PLACE && this.crystal.getValue() && this.detectProgress.getValue()));
    private final BindSetting obsidian = this.add(new BindSetting("Obsidian", -1, () -> this.page.getValue() == Page.PLACE));
    private final BindSetting enderChest = this.add(new BindSetting("EnderChest", -1, () -> this.page.getValue() == Page.PLACE));
    private final BooleanSetting placeRotate = this.add(new BooleanSetting("PlaceRotate", true, () -> this.page.getValue() == Page.PLACE));
    private final SliderSetting placeDelay = this.add(new SliderSetting("PlaceDelay", 100.0, 0.0, 1000.0, 1.0, () -> this.page.getValue() == Page.PLACE));

    private final BooleanSetting checkDouble = this.add(new BooleanSetting("CheckDouble", true, () -> this.page.getValue() == Page.RENDER));
    private final EnumSetting<HaloAnimation> animation = this.add(new EnumSetting<>("Animation", HaloAnimation.UP, () -> this.page.getValue() == Page.RENDER));
    private final EnumSetting<Easing> ease = this.add(new EnumSetting<>("Ease", Easing.CubicOut, () -> this.page.getValue() == Page.RENDER));
    private final EnumSetting<Easing> fadeEase = this.add(new EnumSetting<>("FadeEase", Easing.CubicInOut, () -> this.page.getValue() == Page.RENDER));
    private final SliderSetting expandLine = this.add(new SliderSetting("ExpandLine", 0.0, 0.0, 1.0, 0.01, () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting startFill = this.add(new ColorSetting("StartFill", new Color(98, 207, 216, 21), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting startOutline = this.add(new ColorSetting("StartOutline", new Color(105, 216, 216, 255), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting endFill = this.add(new ColorSetting("EndFill", new Color(98, 207, 216, 21), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting endOutline = this.add(new ColorSetting("EndOutline", new Color(105, 216, 216, 255), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting doubleStartFill = this.add(new ColorSetting("DoubleStartFill", new Color(98, 207, 216, 21), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting doubleStartOutline = this.add(new ColorSetting("DoubleStartOutline", new Color(105, 216, 216, 255), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting doubleEndFill = this.add(new ColorSetting("DoubleEndFill", new Color(98, 207, 216, 21), () -> this.page.getValue() == Page.RENDER));
    private final ColorSetting doubleEndOutline = this.add(new ColorSetting("DoubleEndOutline", new Color(105, 216, 216, 255), () -> this.page.getValue() == Page.RENDER));
    private final BooleanSetting text = this.add(new BooleanSetting("Text", true, () -> this.page.getValue() == Page.RENDER));
    private final SliderSetting textScale = this.add(new SliderSetting("TextScale", 1.0, 0.1, 5.0, 0.1,
            () -> this.page.getValue() == Page.RENDER && this.text.getValue()));
    private final BooleanSetting box = this.add(new BooleanSetting("Box", true, () -> this.page.getValue() == Page.RENDER));
    private final BooleanSetting outlineSetting = this.add(new BooleanSetting("Outline", true, () -> this.page.getValue() == Page.RENDER));

    private final Timer stopwatch = new Timer();
    private final Timer secondaryStopwatch = new Timer();
    private final Timer stopDelayStopwatch = new Timer();
    private final Timer startDelayStopwatch = new Timer();
    private final Timer placeDelayStopwatch = new Timer();
    private final DecimalFormat decimalFormat = new DecimalFormat("0.0");

    private BlockPos targetPos;
    private Direction direction;
    private Direction secondDirection;
    private boolean mainStarted;
    private boolean secondaryStartSent;
    private boolean secondaryPairSent;
    private boolean secondaryStopped;
    public boolean secondaryBreakActive;
    private boolean secondBreakQueued;
    private boolean secondaryStopQueued;
    private boolean supportPlaced;
    private boolean bypassActive;
    private boolean grimDisabling;
    private int countValue;
    private double mainBreakTime = Double.MAX_VALUE;
    private double secondaryBreakTime = Double.MAX_VALUE;
    private long timeValue;
    private long mainBreakSeq;
    private long secondaryBreakSeq;
    private Runnable runnable;
    private Runnable deferredSecondaryAction;
    private int previousSlot = -1;
    private long toolRestoreDeadline = -1L;

    public SpeedMine() {
        super("SpeedMine", Module.Category.Player);
        this.setChinese("极速挖掘");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.clearTargets();
    }

    @Override
    public void onDisable() {
        this.sendStopPacket();
        Vermillion.ROTATION.snapBack();
        this.clearTargets();
    }

    private void clearTargets() {
        this.sendStopPacket();
        this.targetPos = null;
        noCollidePos = null;
        this.direction = null;
        blockPos = null;
        this.secondDirection = null;
        this.mainStarted = false;
        this.secondaryStartSent = false;
        this.secondaryPairSent = false;
        this.secondaryStopped = false;
        this.secondaryBreakActive = false;
        this.secondBreakQueued = false;
        this.secondaryStopQueued = false;
        this.runnable = null;
        this.deferredSecondaryAction = null;
        this.supportPlaced = false;
        this.bypassActive = false;
        flagValue = false;
        blockBreakable = false;
        ratio = 0.0;
        this.countValue = 0;
        this.mainBreakTime = Double.MAX_VALUE;
        this.secondaryBreakTime = Double.MAX_VALUE;
        this.mainBreakSeq++;
        this.secondaryBreakSeq++;
    }

    public static BlockPos getTargetBlockPos() {
        return INSTANCE != null && INSTANCE.isOn() ? INSTANCE.targetPos : null;
    }

    /** 供 MixinAbstractBlock 使用：NoCollide 生效时移除该方块碰撞箱。 */
    public static boolean isNoCollidePos(BlockPos pos) {
        return INSTANCE != null && INSTANCE.isOn() && INSTANCE.noCollide.getValue()
                && pos != null && pos.equals(noCollidePos);
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    public BlockPos getBlockPos3() {
        return this.targetPos;
    }

    @EventListener
    public void onClickBlock(ClickBlockEvent event) {
        if (nullCheck() || mc.player.isCreative()) {
            return;
        }
        if (tryMine(event.getPos(), event.getDirection())) {
            event.cancel();
        }
    }

    public void tickRetarget() {
        if (this.targetPos != null && !this.isBreakableAt(this.targetPos)) {
            this.startSecondBreak();
        }
    }

    public static boolean isTargetPos(BlockPos pos) {
        if (INSTANCE == null || !INSTANCE.isOn() || pos == null) {
            return false;
        }
        if (pos.equals(INSTANCE.targetPos)) {
            if (flagValue || blockBreakable || ratio >= 1.0) {
                return true;
            }
            if (INSTANCE.mainBreakTime != Double.MAX_VALUE && INSTANCE.stopwatch.passed((long) INSTANCE.mainBreakTime)) {
                return true;
            }
        }
        if (INSTANCE.doubleBreak.getValue() && pos.equals(blockPos)) {
            if (INSTANCE.secondaryStopped) {
                return true;
            }
            if (INSTANCE.secondaryBreakTime != Double.MAX_VALUE && INSTANCE.secondaryStopwatch.passed((long) INSTANCE.secondaryBreakTime)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isDoubleTargetPos(BlockPos pos) {
        return INSTANCE != null && INSTANCE.isOn() && pos != null
                && (pos.equals(INSTANCE.targetPos) || INSTANCE.doubleBreak.getValue() && pos.equals(blockPos));
    }

    public static void startBreak(BlockPos pos) {
        if (INSTANCE != null) {
            INSTANCE.resetTarget(pos);
        }
    }

    private void resetTarget(BlockPos pos) {
        blockPos = pos == null ? null : pos.toImmutable();
        this.secondDirection = null;
        this.secondaryStartSent = false;
        this.secondaryPairSent = false;
        this.secondaryStopped = false;
        this.secondaryStopQueued = false;
        this.deferredSecondaryAction = null;
        this.secondaryStopwatch.reset();
        this.secondaryBreakSeq++;
    }

    public static boolean tryMine(BlockPos pos, Direction dir) {
        SpeedMine module = INSTANCE;
        if (module == null || !module.isOn() || nullCheck() || mc.player.isCreative() || module.isUsingPaused()) {
            return false;
        }
        boolean started = module.canStartMine(pos, dir, true, true);
        if (started) {
            module.secondaryBreakActive = true;
        }
        return started;
    }

    public void damageBlock(BlockPos pos) {
        if (nullCheck() || pos == null || !this.isOn()) {
            return;
        }
        if (mc.player.isCreative()) {
            mc.interactionManager.attackBlock(pos, this.findBestDirection(pos));
        } else if (!this.secondaryBreakActive || !this.isDoubleBreakActive()) {
            if (!pos.equals(this.targetPos)) {
                this.canStartMine(pos, null, false, true);
            }
        }
    }

    private boolean canStartMine(BlockPos pos, Direction dir, boolean flag, boolean flag2) {
        if (pos == null || pos.equals(this.targetPos) || this.isBreakableAt(pos) || isUnbreakable(pos) || !this.inBreakRange(pos)) {
            return false;
        }
        if (this.noWeb.getValue() && this.isCobweb(pos)) {
            return false;
        }
        if (this.preferWeb.getValue() && this.isCobweb(this.targetPos)) {
            return false;
        }
        if (this.preferHead.getValue() && this.isInsideBlock(this.targetPos)) {
            return false;
        }
        Direction resolved = dir == null ? this.resolveDirection(pos) : dir;
        if (resolved == null) {
            return false;
        }
        this.targetPos = pos.toImmutable();
        this.direction = resolved;
        this.secondaryBreakActive = flag;
        this.mainStarted = false;
        this.secondBreakQueued = false;
        this.runnable = null;
        this.supportPlaced = false;
        this.countValue = 0;
        flagValue = false;
        blockBreakable = false;
        ratio = 0.0;
        noCollidePos = null;
        this.stopwatch.reset();
        this.startDelayStopwatch.reset();
        this.mainBreakSeq++;
        if (flag2 && this.startDelayStopwatch.passed((long) this.startDelay.getValue())) {
            this.startMainBreak();
        }
        return true;
    }

    public boolean isDoubleBreakActive() {
        if (!this.secondaryBreakActive) {
            return false;
        }
        if (this.targetPos != null && !this.isBreakableAt(this.targetPos) && !isUnbreakable(this.targetPos) && this.inBreakRange(this.targetPos)) {
            return true;
        }
        this.secondaryBreakActive = false;
        return false;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost()) {
            return;
        }
        this.sendPackets();
        this.runPending();
        if (this.timing.getValue() != Timing.POST) {
            this.tickMain();
        }
        this.updateNoCollidePos();
    }

    @EventListener
    public void onTickPost(ClientTickEvent event) {
        if (nullCheck() || !event.isPost()) {
            return;
        }
        this.sendPackets();
        if (this.timing.getValue() != Timing.PRE) {
            this.tickMain();
        }
        this.updateNoCollidePos();
    }

    private void updateNoCollidePos() {
        noCollidePos = this.noCollide.getValue() && ratio >= 1.0 && this.targetPos != null ? this.targetPos : null;
    }

    private void runPending() {
        if (this.runnable != null) {
            Runnable action = this.runnable;
            this.runnable = null;
            action.run();
        }
        if (this.deferredSecondaryAction != null) {
            Runnable action = this.deferredSecondaryAction;
            this.deferredSecondaryAction = null;
            action.run();
        }
    }

    private void sendPackets() {
        if (this.previousSlot != -1 && System.currentTimeMillis() >= this.toolRestoreDeadline) {
            if (mc.player != null && mc.getNetworkHandler() != null) {
                mc.player.getInventory().selectedSlot = this.previousSlot;
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(this.previousSlot));
            }
            this.previousSlot = -1;
            this.toolRestoreDeadline = -1L;
        }
    }

    private void sendStopPacket() {
        if (this.previousSlot != -1 && mc.player != null && mc.getNetworkHandler() != null) {
            mc.player.getInventory().selectedSlot = this.previousSlot;
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(this.previousSlot));
        }
        this.previousSlot = -1;
        this.toolRestoreDeadline = -1L;
    }

    private void tickMain() {
        if (mc.player.isCreative()) {
            this.clearTargets();
            return;
        }
        if (this.noWeb.getValue() && this.isCobweb(this.targetPos)) {
            this.updateTarget();
        }
        if (this.noWeb.getValue() && this.isCobweb(blockPos)) {
            this.resetTarget(null);
        }
        this.clearDoubleTarget();

        if (this.targetPos == null) {
            this.countValue = 0;
            ratio = 0.0;
            return;
        }
        if (isUnbreakable(this.targetPos)) {
            if (this.unbreakableCancel.getValue()) {
                this.updateTarget();
            }
            return;
        }
        if (!this.inBreakRange(this.targetPos)) {
            if (this.farCancel.getValue()) {
                this.updateTarget();
            }
            return;
        }
        if (this.isUsingPaused() || this.pause.isPressed()) {
            return;
        }

        boolean breakable = this.isBreakableAt(this.targetPos);
        if (breakable) {
            blockBreakable = true;
            this.countValue = 0;
            this.tickPlaceCheck();
            if (!this.wait.getValue() && !this.instant.getValue()) {
                this.updateTarget();
            }
            return;
        }

        blockBreakable = false;
        int toolSlot = this.findToolSlot(this.targetPos);
        this.mainBreakTime = this.estimateBreakTime(this.targetPos, toolSlot, this.damage.getValue());
        ratio = this.mainBreakTime == Double.MAX_VALUE ? 0.0 : Math.min(1.0, this.stopwatch.getMs() / this.mainBreakTime);
        if (!this.mainStarted) {
            if (this.maxBreak.getValue() <= 0 || this.countValue < this.maxBreak.getValue()) {
                if (this.startDelayStopwatch.passed((long) this.startDelay.getValue())) {
                    this.startMainBreak();
                }
            }
            return;
        }

        if (this.supportPlaced && this.waitPlace.getValue()) {
            if (this.hasCrystalAbove(this.targetPos)) {
                this.supportPlaced = false;
            } else {
                if (!this.placeDelayStopwatch.passed((long) this.placeDelay.getValue())) {
                    return;
                }
                this.supportPlaced = false;
            }
        }

        if (this.crystal.getValue() && this.hasCrystalSupport(this.targetPos.up())
                && this.placeDelayStopwatch.passed((long) this.placeDelay.getValue())) {
            boolean ready = !this.detectProgress.getValue() || ratio >= this.progress.getValue();
            if (ready && this.tryPlaceSupport()) {
                return;
            }
        }

        if (this.onlyGround.getValue() && !mc.player.isOnGround()) {
            return;
        }
        // Vermillion 没有 AutoCevModule / BlockOuterModule 的等价物，保留原逻辑的“无冲突”分支。
        if (this.stopDelayStopwatch.passed((long) this.stopDelay.getValue())
                && this.stopwatch.passed((long) this.mainBreakTime)
                && !((double) (System.currentTimeMillis() - this.timeValue) < this.doubleDelay.getValue())) {
            this.startSecondBreak();
        }
    }

    private void tickPlaceCheck() {
        if (this.targetPos != null && this.placeDelayStopwatch.passed((long) this.placeDelay.getValue())) {
            if (this.enderChest.isPressed()) {
                this.tryPlaceBlock(Blocks.ENDER_CHEST);
            } else if (this.obsidian.isPressed()) {
                this.tryPlaceBlock(Blocks.OBSIDIAN);
            }
        }
    }

    private void clearDoubleTarget() {
        if (!this.doubleBreak.getValue()) {
            if (blockPos != null) {
                this.resetTarget(null);
            }
            return;
        }
        if (blockPos == null) {
            return;
        }
        if (this.isBreakableAt(blockPos) || isUnbreakable(blockPos) || !this.inBreakRange(blockPos)) {
            this.resetTarget(null);
            return;
        }
        int toolSlot = this.findOffhandToolSlot(blockPos);
        this.secondaryBreakTime = this.estimateBreakTime(blockPos, toolSlot, 1.0);
        if (this.secondaryStopwatch.passed((long) (this.secondaryBreakTime * this.timeOut.getValue()))) {
            this.resetTarget(null);
            return;
        }
        if (this.targetPos != null && !this.mainStarted && !this.secondBreakQueued) {
            return;
        }
        if (!this.secondaryStartSent) {
            BlockPos pos = blockPos;
            Direction dir = this.getSecondDirection();
            long token = this.secondaryBreakSeq;
            if (dir == null) {
                this.resetTarget(null);
            } else {
                this.startBreakWithRotation(pos, dir, this.doubleStartRotate.getValue(), () -> this.startSecondaryBlock(pos, token, dir));
            }
            return;
        }
        if (!blockPos.equals(this.targetPos) && !this.secondaryStopped && !this.secondaryStopQueued
                && !mc.player.isUsingItem()
                && this.secondaryStopwatch.passed((long) (this.secondaryBreakTime * this.start.getValue()))
                && !((double) (System.currentTimeMillis() - this.timeValue) < this.doubleDelay.getValue())) {
            BlockPos pos = blockPos;
            Direction dir = this.getSecondDirection();
            long token = this.secondaryBreakSeq;
            if (dir == null) {
                this.resetTarget(null);
            } else {
                this.secondaryStopQueued = true;
                Runnable action = () -> this.stopSecondaryWithToolSwitch(pos, token, dir);
                this.startBreakWithRotation(pos, dir, this.doubleEndRotate.getValue(), () -> this.runOrDeferSecondary(action));
            }
        }
    }

    private void startMainBreak() {
        BlockPos pos = this.targetPos;
        Direction dir = this.getTargetDirection();
        long token = this.mainBreakSeq;
        if (pos != null && dir != null && !this.mainStarted) {
            this.startBreakWithRotation(pos, dir, this.startRotate.getValue(), () -> this.startMainBlock(pos, token, dir));
        }
    }

    private void startSecondBreak() {
        if (this.secondBreakQueued) {
            return;
        }
        BlockPos pos = this.targetPos;
        Direction dir = this.getTargetDirection();
        long token = this.mainBreakSeq;
        if (pos != null && dir != null) {
            this.secondBreakQueued = true;
            Runnable action = () -> this.stopMainWithToolSwitch(pos, token, dir);
            this.startBreakWithRotation(pos, dir, this.endRotate.getValue(), () -> this.runOrDefer(action));
        }
    }

    private void runOrDefer(Runnable action) {
        if (this.deferBreakActions.getValue()) {
            this.runnable = action;
        } else {
            action.run();
        }
    }

    private void runOrDeferSecondary(Runnable action) {
        if (this.deferBreakActions.getValue()) {
            this.deferredSecondaryAction = action;
        } else {
            action.run();
        }
    }

    private void startBreakWithRotation(BlockPos pos, Direction dir, boolean rotate, Runnable action) {
        if (rotate && this.getRotateMode() != RotateMode.NONE) {
            Vec3d vec = centerOffset(pos, dir);
            Vermillion.ROTATION.lookAt(vec);
            action.run();
            Vermillion.ROTATION.snapBack();
        } else {
            action.run();
        }
    }

    private RotateMode getRotateMode() {
        return this.rotateMode.getValue();
    }

    private SwitchMode getSwitchMode() {
        return this.switchMode.getValue();
    }

    private void withTool(BlockPos pos, Runnable action) {
        int slot = this.findToolSlot(pos);
        int previous = mc.player.getInventory().selectedSlot;
        SwitchMode mode = this.getSwitchMode();
        if (slot == -1 || slot == previous || mode == SwitchMode.NONE) {
            action.run();
            return;
        }
        boolean inventory = slot >= 9;
        if (inventory) {
            InventoryUtil.inventorySwap(slot, previous);
            try {
                action.run();
            } finally {
                InventoryUtil.inventorySwap(slot, previous);
            }
        } else {
            InventoryUtil.switchToSlot(slot);
            try {
                action.run();
            } finally {
                InventoryUtil.switchToSlot(previous);
            }
        }
    }

    private void withDoubleMineTool(BlockPos pos, Runnable action) {
        if (this.doubleMineSwitcher.getValue() && mc.player != null && mc.getNetworkHandler() != null) {
            int previous = mc.player.getInventory().selectedSlot;
            int slot = this.findOffhandToolSlot(pos);
            if (slot != previous) {
                mc.player.getInventory().selectedSlot = slot;
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
                this.previousSlot = previous;
                this.toolRestoreDeadline = System.currentTimeMillis() + (long) this.keepTime.getValue();
            }
            action.run();
            if (this.keepTime.getValue() <= 0.0 && this.previousSlot != -1) {
                mc.player.getInventory().selectedSlot = this.previousSlot;
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(this.previousSlot));
                this.previousSlot = -1;
                this.toolRestoreDeadline = -1L;
            }
        } else {
            action.run();
        }
    }

    private void sendBlockAction(PlayerActionC2SPacket.Action action, BlockPos pos, Direction dir) {
        if (mc.player == null || mc.getNetworkHandler() == null || pos == null || dir == null) {
            return;
        }
        sendSequencedPacket(id -> new PlayerActionC2SPacket(action, pos, dir, id));
    }

    @EventListener(priority = -200)
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()) {
            return;
        }
        if (event.getPacket() instanceof UpdateSelectedSlotC2SPacket && this.switchReset.getValue()) {
            this.mainStarted = false;
            flagValue = false;
            blockBreakable = false;
            this.stopwatch.reset();
        } else if (event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            this.bypassActive = this.shouldBypass();
            if (this.bypassActive) {
                ((IPlayerMoveC2SPacket) packet).setOnGround(true);
            }
        } else if (event.getPacket() instanceof PlayerActionC2SPacket packet) {
            if (packet.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
                if (packet.getPos().equals(this.targetPos)) {
                    this.mainStarted = true;
                    if (this.grimDisabler.getValue() && !this.grimDisabling) {
                        this.grimDisabling = true;
                        try {
                            this.sendBlockAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, packet.getPos(), packet.getDirection());
                        } finally {
                            this.grimDisabling = false;
                        }
                        this.mainStarted = true;
                    }
                }
                if (packet.getPos().equals(blockPos) && !packet.getPos().equals(this.targetPos)) {
                    this.secondaryStartSent = true;
                }
            } else if (packet.getAction() == PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK
                    && packet.getPos().equals(this.targetPos)
                    && !this.instant.getValue() && !this.grimDisabling) {
                this.mainStarted = false;
                flagValue = false;
                blockBreakable = false;
            }
        }
    }

    private boolean shouldBypass() {
        if (!this.bypassGround.getValue() && !this.webBypass.getValue()) {
            return false;
        }
        if (this.webBypass.getValue() && this.isSelfTrapped() && (this.isNewTarget(this.targetPos) || this.isNewTarget(blockPos))) {
            return true;
        }
        if (!this.bypassGround.getValue()) {
            return false;
        }
        if (this.isNewTarget(this.targetPos)) {
            int slot = this.findToolSlot(this.targetPos);
            if (this.stopwatch.passed((long) Math.max(0.0, this.estimateBreakTime(this.targetPos, slot, this.damage.getValue()) - this.bypassTime.getValue()))) {
                return true;
            }
        }
        if (this.isNewTarget(blockPos)) {
            int slot = this.findOffhandToolSlot(blockPos);
            return this.secondaryStopwatch.passed((long) Math.max(0.0, this.estimateBreakTime(blockPos, slot, 1.0) - this.bypassTime.getValue()));
        }
        return false;
    }

    private boolean isNewTarget(BlockPos pos) {
        return pos != null && !this.isBreakableAt(pos);
    }

    private boolean isUsingPaused() {
        return this.usingPause.getValue() && mc.player.isUsingItem()
                && (!this.allowOffhand.getValue() || mc.player.getActiveHand() == Hand.MAIN_HAND);
    }

    private void updateTarget() {
        boolean sameAsDouble = this.targetPos != null && this.targetPos.equals(blockPos);
        this.targetPos = null;
        noCollidePos = null;
        this.direction = null;
        this.mainStarted = false;
        this.secondBreakQueued = false;
        this.runnable = null;
        this.secondaryBreakActive = false;
        flagValue = false;
        blockBreakable = false;
        ratio = 0.0;
        this.mainBreakSeq++;
        if (sameAsDouble) {
            this.resetTarget(null);
        }
    }

    private Direction getTargetDirection() {
        if (this.targetPos == null) {
            return null;
        }
        if (this.direction == null) {
            this.direction = this.findBestDirection(this.targetPos);
        }
        return this.direction;
    }

    private Direction getSecondDirection() {
        if (blockPos == null) {
            return null;
        }
        if (this.secondDirection == null) {
            this.secondDirection = this.findBestDirection(blockPos);
        }
        return this.secondDirection;
    }

    public Direction resolveDirection(BlockPos pos) {
        return this.inBreakRange(pos) ? this.findBestDirection(pos) : null;
    }

    private Direction findBestDirection(BlockPos pos) {
        if (pos == null) {
            return null;
        }
        Direction best = Direction.UP;
        double bestDist = Double.MAX_VALUE;
        for (Direction dir : Direction.values()) {
            Vec3d vec = Vec3d.ofCenter(pos).add(dir.getOffsetX() * 0.5, dir.getOffsetY() * 0.5, dir.getOffsetZ() * 0.5);
            double dist = mc.player.getEyePos().squaredDistanceTo(vec);
            if (dist <= bestDist) {
                best = dir;
                bestDist = dist;
            }
        }
        return best;
    }

    private static Vec3d centerOffset(BlockPos pos, Direction dir) {
        return Vec3d.ofCenter(pos).add(dir.getOffsetX() * 0.5, dir.getOffsetY() * 0.5, dir.getOffsetZ() * 0.5);
    }

    private int findToolSlot(BlockPos pos) {
        if (pos == null) {
            return mc.player.getInventory().selectedSlot;
        }
        BlockState state = mc.world.getBlockState(pos);
        boolean cobweb = this.isCobweb(pos);
        int best = mc.player.getInventory().selectedSlot;
        float bestSpeed = 1.0F;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) {
                continue;
            }
            float speed;
            if (cobweb && stack.isIn(ItemTags.SWORDS)) {
                speed = stack.getMiningSpeedMultiplier(Blocks.COBWEB.getDefaultState()) + this.efficiencyLevel(stack);
            } else {
                speed = stack.getMiningSpeedMultiplier(state) + this.efficiencyLevel(stack);
            }
            if (speed > bestSpeed) {
                best = i;
            }
        }
        return best;
    }

    private int findOffhandToolSlot(BlockPos pos) {
        if (pos == null) {
            return mc.player.getInventory().selectedSlot;
        }
        boolean cobweb = this.isCobweb(pos);
        int best = mc.player.getInventory().selectedSlot;
        float bestSpeed = 1.0F;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) {
                continue;
            }
            float speed;
            if (cobweb && stack.isIn(ItemTags.SWORDS)) {
                speed = stack.getMiningSpeedMultiplier(Blocks.COBWEB.getDefaultState()) + this.efficiencyLevel(stack);
            } else {
                speed = stack.isIn(ItemTags.PICKAXES) ? 100.0F : 1.0F;
            }
            if (speed > bestSpeed) {
                best = i;
            }
        }
        return best;
    }

    private int efficiencyLevel(ItemStack stack) {
        RegistryEntry<Enchantment> efficiency = mc.world.getRegistryManager()
                .getWrapperOrThrow(Enchantments.EFFICIENCY.getRegistryRef())
                .getOptional(Enchantments.EFFICIENCY).orElse(null);
        return efficiency == null ? 0 : EnchantmentHelper.getLevel(efficiency, stack);
    }

    private boolean hasAquaAffinity() {
        RegistryEntry<Enchantment> aquaAffinity = mc.world.getRegistryManager()
                .getWrapperOrThrow(Enchantments.AQUA_AFFINITY.getRegistryRef())
                .getOptional(Enchantments.AQUA_AFFINITY).orElse(null);
        return aquaAffinity != null && EnchantmentHelper.getLevel(aquaAffinity, mc.player.getEquippedStack(EquipmentSlot.HEAD)) > 0;
    }

    private double estimateBreakTime(BlockPos pos, int slot, double modifier) {
        int clamped = Math.max(0, Math.min(35, slot));
        float progress = this.calcBreakProgress(pos, mc.player.getInventory().getStack(clamped));
        return progress <= 0.0F ? Double.MAX_VALUE : 1.0 / (double) progress / 20.0 * 1000.0 * modifier;
    }

    private float calcBreakProgress(BlockPos pos, ItemStack stack) {
        BlockState state = mc.world.getBlockState(pos);
        float hardness = state.getHardness(mc.world, pos);
        if (hardness < 0.0F) {
            return 0.0F;
        }
        float divider = state.isToolRequired() && !stack.isSuitableFor(state) ? 100.0F : 30.0F;
        return this.calcRelativeHardness(pos, state, stack) / hardness / divider;
    }

    private float calcRelativeHardness(BlockPos pos, BlockState state, ItemStack stack) {
        float speed = stack.isEmpty() ? 1.0F : stack.getMiningSpeedMultiplier(state);
        if (speed > 1.0F && !stack.isEmpty()) {
            int efficiency = this.efficiencyLevel(stack);
            if (efficiency > 0) {
                speed += (float) (efficiency * efficiency) + 1.0F;
            }
        }
        if (mc.player.hasStatusEffect(StatusEffects.HASTE)) {
            speed *= 1.0F + (mc.player.getStatusEffect(StatusEffects.HASTE).getAmplifier() + 1) * 0.2F;
        }
        if (mc.player.hasStatusEffect(StatusEffects.MINING_FATIGUE)) {
            speed *= switch (mc.player.getStatusEffect(StatusEffects.MINING_FATIGUE).getAmplifier()) {
                case 0 -> 0.3F;
                case 1 -> 0.09F;
                case 2 -> 0.0027F;
                default -> 8.1E-4F;
            };
        }
        if (mc.player.isSubmergedIn(FluidTags.WATER) && !this.hasAquaAffinity()) {
            speed /= 5.0F;
        }
        boolean bypassing = this.bypassActive || this.webBypass.getValue() && this.isSelfTrapped();
        boolean webPenalty = this.checkWeb.getValue() && !bypassing && this.isSelfTrapped() && this.isCobweb(pos);
        if (this.checkGround.getValue() && (!mc.player.isOnGround() || webPenalty)
                && (!this.smart.getValue() || webPenalty || mc.player.isFallFlying())) {
            speed /= 5.0F;
        }
        return Math.max(0.0F, speed);
    }

    public static boolean isUnbreakable(BlockPos pos) {
        if (INSTANCE == null || nullCheck() || pos == null) {
            return false;
        }
        float hardness = mc.world.getBlockState(pos).getHardness(mc.world, pos);
        return hardness < 0.0F || hardness == 100.0F;
    }

    private boolean inBreakRange(BlockPos pos) {
        return pos != null && mc.player.getEyePos().distanceTo(Vec3d.ofCenter(pos)) <= this.range.getValue();
    }

    private boolean isBreakableAt(BlockPos pos) {
        if (pos == null) {
            return true;
        }
        BlockState state = mc.world.getBlockState(pos);
        return state.isAir() || state.isOf(Blocks.FIRE) && this.hasCrystalAbove(pos);
    }

    private boolean isCobweb(BlockPos pos) {
        return pos != null && mc.world.getBlockState(pos).isOf(Blocks.COBWEB);
    }

    private boolean isInsideBlock(BlockPos pos) {
        return pos != null && mc.player.isInSneakingPose() && pos.equals(mc.player.getBlockPos().up());
    }

    private boolean isSelfTrapped() {
        Box box = mc.player.getBoundingBox();
        BlockPos min = BlockPos.ofFloored(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasCrystalSupport(BlockPos pos) {
        if (!this.crystal.getValue() || this.onlyCev.getValue() && !this.obsidian.isPressed()) {
            return false;
        }
        BlockPos below = pos.down();
        Block block = mc.world.getBlockState(below).getBlock();
        return (block == Blocks.OBSIDIAN || block == Blocks.BEDROCK)
                && mc.world.getBlockState(pos).isAir()
                && mc.world.getBlockState(pos.up()).isAir()
                && this.hasEntityAt(pos)
                && this.hasEntityAt(pos.up());
    }

    private boolean hasEntityAt(BlockPos pos) {
        for (Entity entity : BlockUtil.getEntities(new Box(pos))) {
            if (!(entity instanceof ItemEntity) && !(entity instanceof ArmorStandEntity)) {
                return false;
            }
        }
        return true;
    }

    private boolean tryPlaceSupport() {
        if (this.targetPos == null || !this.hasCrystalSupport(this.targetPos.up())) {
            return false;
        }
        boolean placed = this.switchItemThen(stack -> stack.isOf(Items.END_CRYSTAL), this::placeEndCrystal);
        if (placed) {
            this.supportPlaced = true;
            this.placeDelayStopwatch.reset();
        }
        return placed && this.waitPlace.getValue();
    }

    private void tryPlaceBlock(Block block) {
        if (this.targetPos != null && mc.world.getBlockState(this.targetPos).isReplaceable()) {
            if (this.switchItemThen(stack -> this.isMatchingBlockItem(block, stack), () -> BlockUtil.placeBlock(this.targetPos, false, true))) {
                this.placeDelayStopwatch.reset();
            }
        }
    }

    private boolean switchItemThen(Predicate<ItemStack> predicate, Runnable action) {
        int slot = this.findItemSlot(predicate);
        int previous = mc.player.getInventory().selectedSlot;
        if (slot == -1) {
            return false;
        }
        boolean switched = slot != previous;
        boolean inventory = slot >= 9;
        if (switched) {
            if (inventory) {
                InventoryUtil.inventorySwap(slot, previous);
            } else {
                InventoryUtil.switchToSlot(slot);
            }
        }
        try {
            action.run();
        } finally {
            if (switched) {
                if (inventory) {
                    InventoryUtil.inventorySwap(slot, previous);
                } else {
                    InventoryUtil.switchToSlot(previous);
                }
            }
        }
        return true;
    }

    private int findItemSlot(Predicate<ItemStack> predicate) {
        for (int i = 0; i < 9; i++) {
            if (predicate.test(mc.player.getInventory().getStack(i))) {
                return i;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (predicate.test(mc.player.getInventory().getStack(i))) {
                return i;
            }
        }
        return -1;
    }

    private boolean hasCrystalAbove(BlockPos pos) {
        return !BlockUtil.getEndCrystals(new Box(pos.up())).isEmpty();
    }

    private void placeAround(BlockPos pos) {
        for (Direction dir : Direction.values()) {
            for (EndCrystalEntity crystal : BlockUtil.getEndCrystals(new Box(pos.offset(dir)))) {
                if (mc.player.squaredDistanceTo(crystal) <= 36.0) {
                    mc.interactionManager.attackEntity(mc.player, crystal);
                    this.swingIfClient();
                }
            }
        }
    }

    private void swingIfClient() {
        if (this.swingSide.getValue() != SwingSide.Client) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
    }

    @Override
    public void onRender3D(MatrixStack matrixStack) {
        if (nullCheck() || mc.player.isCreative()) {
            return;
        }
        if (this.targetPos != null) {
            double value = this.mainBreakTime == Double.MAX_VALUE ? 0.0 : Math.min(1.0, this.stopwatch.getMs() / this.mainBreakTime);
            ratio = value;
            this.renderProgress(matrixStack, this.targetPos, value,
                    this.startFill.getValue(), this.startOutline.getValue(), this.endFill.getValue(), this.endOutline.getValue());
        }
        if (blockPos != null && (!this.checkDouble.getValue() || !blockPos.equals(this.targetPos))) {
            double value = this.secondaryBreakTime == Double.MAX_VALUE ? 0.0 : Math.min(1.0, this.secondaryStopwatch.getMs() / this.secondaryBreakTime);
            this.renderProgress(matrixStack, blockPos, value,
                    this.doubleStartFill.getValue(), this.doubleStartOutline.getValue(), this.doubleEndFill.getValue(), this.doubleEndOutline.getValue());
        }
    }

    private void renderProgress(MatrixStack matrixStack, BlockPos pos, double value, Color startFill, Color startOutline, Color endFill, Color endOutline) {
        double eased = this.ease.getValue().ease(value);
        double fade = this.fadeEase.getValue().ease(value);
        Box fillBox = this.buildProgressBox(pos, eased, false);
        Box outlineBox = this.buildProgressBox(pos, Math.min(1.0, eased + this.expandLine.getValue()), true);
        if (this.box.getValue()) {
            Render3DUtil.drawFill(matrixStack, fillBox, createColor(startFill, endFill, fade));
        }
        if (this.outlineSetting.getValue()) {
            Render3DUtil.drawBox(matrixStack, outlineBox, createColor(startOutline, endOutline, fade), 1.0F);
        }
    }

    private Box buildProgressBox(BlockPos pos, double progress, boolean outline) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        double inset = (1.0 - progress) * 0.5;
        return switch (this.animation.getValue()) {
            case CENTER, OSCILLATION -> new Box(x + inset, y + inset, z + inset, x + 1.0 - inset, y + 1.0 - inset, z + 1.0 - inset);
            case GROW -> new Box(x + inset, y, z + inset, x + 1.0 - inset, y + progress, z + 1.0 - inset);
            case UP -> new Box(x, y + 1.0 - progress, z, x + 1.0, y + 1.0, z + 1.0);
            case DOWN -> new Box(x, y, z, x + 1.0, y + progress, z + 1.0);
            case NONE -> new Box(pos);
        };
    }

    private static Color createColor(Color start, Color end, double value) {
        return new Color(
                (int) Math.round(start.getRed() + (end.getRed() - start.getRed()) * value),
                (int) Math.round(start.getGreen() + (end.getGreen() - start.getGreen()) * value),
                (int) Math.round(start.getBlue() + (end.getBlue() - start.getBlue()) * value),
                (int) Math.round(start.getAlpha() + (end.getAlpha() - start.getAlpha()) * value)
        );
    }

    @Override
    public String getInfo() {
        return this.targetPos == null ? null : (ratio >= 1.0 ? "Done" : this.decimalFormat.format(ratio * 100.0) + "%");
    }

    private void placeEndCrystal() {
        BlockPos pos = this.targetPos;
        if (pos == null) {
            return;
        }
        BlockHitResult hit = new BlockHitResult(centerOffset(pos, Direction.UP), Direction.UP, pos, false);
        sendSequencedPacket(id -> new PlayerInteractBlockC2SPacket(Hand.MAIN_HAND, hit, id));
        this.swingIfClient();
    }

    private boolean isMatchingBlockItem(Block block, ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() == block;
    }

    private void stopMainWithToolSwitch(BlockPos pos, long token, Direction dir) {
        try {
            if (this.isMainTarget(pos, token) && this.mainStarted && !this.isBreakableAt(pos)) {
                this.withTool(pos, () -> this.stopMainBlock(pos, this.mainBreakSeq, this.getTargetDirection()));
            }
        } finally {
            this.secondBreakQueued = false;
        }
    }

    private void stopMainBlock(BlockPos pos, long token, Direction dir) {
        if (this.isMainTarget(pos, token) && this.mainStarted && !this.isBreakableAt(pos)) {
            this.sendBlockAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir);
            if (this.endSwing.getValue()) {
                this.swingIfClient();
            }
            this.timeValue = System.currentTimeMillis();
            this.countValue++;
            this.stopDelayStopwatch.reset();
            this.startDelayStopwatch.reset();
            if (this.setAir.getValue()) {
                mc.world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
            }
            if (this.afterBreak.getValue() && this.crystal.getValue()) {
                this.placeAround(pos);
            }
            flagValue = true;
        }
    }

    private void startMainBlock(BlockPos pos, long token, Direction dir) {
        if (!this.isMainTarget(pos, token) || this.mainStarted || this.isBreakableAt(pos)) {
            return;
        }
        this.stopwatch.reset();
        this.stopDelayStopwatch.reset();
        this.supportPlaced = false;
        if (this.swing.getValue()) {
            this.swingIfClient();
        }
        if (this.doubleBreak.getValue()) {
            if (blockPos == null || this.isBreakableAt(blockPos)) {
                this.resetTarget(pos);
                this.secondaryBreakTime = this.estimateBreakTime(pos, this.findToolSlot(pos), 1.0);
            }
            if (pos.equals(blockPos) && !this.secondaryPairSent) {
                this.sendBlockAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir);
                this.sendBlockAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir);
                this.secondaryPairSent = true;
                this.secondaryStartSent = true;
                this.secondaryStopwatch.reset();
            } else if (!pos.equals(blockPos)) {
                this.sendBlockAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir);
                this.sendBlockAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir);
            }
        }
        this.sendBlockAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir);
        this.mainStarted = true;
        this.startDelayStopwatch.reset();
    }

    private void stopSecondaryWithToolSwitch(BlockPos pos, long token, Direction dir) {
        try {
            if (this.isSecondTarget(pos, token) && !this.secondaryStopped) {
                this.withDoubleMineTool(pos, () -> this.stopSecondaryBlock(pos, this.secondaryBreakSeq, this.getSecondDirection()));
            }
        } finally {
            this.secondaryStopQueued = false;
        }
    }

    private void stopSecondaryBlock(BlockPos pos, long token, Direction dir) {
        if (this.isSecondTarget(pos, token) && !this.secondaryStopped) {
            this.sendBlockAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir);
            if (this.endSwing.getValue()) {
                this.swingIfClient();
            }
            this.secondaryStopped = true;
            this.timeValue = System.currentTimeMillis();
        }
    }

    private void startSecondaryBlock(BlockPos pos, long token, Direction dir) {
        if (!this.isSecondTarget(pos, token) || this.secondaryStartSent) {
            return;
        }
        this.secondaryStopwatch.reset();
        if (!this.secondaryPairSent) {
            this.sendBlockAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir);
            this.sendBlockAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir);
            this.sendBlockAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir);
            this.secondaryPairSent = true;
        } else if (!pos.equals(this.targetPos)) {
            this.sendBlockAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir);
        }
        this.secondaryStartSent = true;
    }

    private boolean isMainTarget(BlockPos pos, long token) {
        return this.targetPos != null && this.targetPos.equals(pos) && this.mainBreakSeq == token;
    }

    private boolean isSecondTarget(BlockPos pos, long token) {
        return blockPos != null && blockPos.equals(pos) && this.secondaryBreakSeq == token;
    }

    public enum Page {
        GENERAL,
        CHECK,
        PLACE,
        ROTATION,
        RENDER
    }

    public enum Timing {
        PRE,
        POST,
        ALL
    }

    public enum SwitchMode {
        NONE,
        NORMAL,
        SILENT,
        INVENTORY
    }

    public enum RotateMode {
        NONE,
        SMOOTH,
        ONTICK,
        C06
    }

    public enum HaloAnimation {
        CENTER,
        OSCILLATION,
        GROW,
        UP,
        DOWN,
        NONE
    }
}
