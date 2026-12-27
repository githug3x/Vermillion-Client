package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.JumpEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.TimerEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.api.utils.world.BlockPosX;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.enums.SwingSide;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class HighJump extends Module {
    public static HighJump INSTANCE;

    // 模式选择
    private final EnumSetting<Mode> mode = this.add(new EnumSetting<>("Mode", Mode.Strafe));

    // ========== Strafe 模式设置 ==========
    private final SliderSetting multiplier = this.add(new SliderSetting("Multiplier", 1.0, 0.0, 5.0, 0.1,
            () -> mode.getValue() == Mode.Strafe));

    // ========== WindCharge 模式设置 ==========
    private final SliderSetting height = this.add(new SliderSetting("Height", 1.5, 0.5, 10.0, 0.1,
            () -> mode.getValue() == Mode.WindCharge));
    private final BooleanSetting onlyGround = this.add(new BooleanSetting("OnlyGround", true,
            () -> mode.getValue() == Mode.WindCharge));
    private final BooleanSetting addVelocity = this.add(new BooleanSetting("AddVelocity", true,
            () -> mode.getValue() == Mode.WindCharge));
    private final SliderSetting delay = this.add(new SliderSetting("Delay", 300, 0, 1000, 1,
            () -> mode.getValue() == Mode.WindCharge));
    private final BooleanSetting autoThrow = this.add(new BooleanSetting("AutoThrow", true,
            () -> mode.getValue() == Mode.WindCharge));
    private final BooleanSetting rotation = this.add(new BooleanSetting("Rotation", true,
            () -> mode.getValue() == Mode.WindCharge));
    private final BooleanSetting inventory = this.add(new BooleanSetting("InventorySwap", false,
            () -> mode.getValue() == Mode.WindCharge));
    private final EnumSetting<SwingSide> swing = this.add(new EnumSetting<>("Swing", SwingSide.All,
            () -> mode.getValue() == Mode.WindCharge));
    private final BooleanSetting autoDisable = this.add(new BooleanSetting("AutoDisable", true,
            () -> mode.getValue() == Mode.WindCharge));

    // ========== Timer 相关设置（WindCharge 模式） ==========
    private final BooleanSetting useTimer = this.add(new BooleanSetting("UseTimer", false,
            () -> mode.getValue() == Mode.WindCharge));
    private final SliderSetting timerSpeed = this.add(new SliderSetting("Timer", 1.5, 1.0, 8.0, 0.1,
            () -> mode.getValue() == Mode.WindCharge && useTimer.getValue()));
    private final EnumSetting<TimerMode> timerMode = this.add(new EnumSetting<>("TimerMode", TimerMode.Down,
            () -> mode.getValue() == Mode.WindCharge && useTimer.getValue()));

    // ========== WindLongJump 模式设置 ==========
    private final SliderSetting throwDelay = this.add(new SliderSetting("ThrowDelay", 70.0, 0.0, 1000.0, 10.0,
            () -> mode.getValue() == Mode.WindLongJump).setSuffix("ms"));
    private final SliderSetting upSpeed = this.add(new SliderSetting("UpSpeed", 5.0, 0.1, 10.0, 0.1,
            () -> mode.getValue() == Mode.WindLongJump));
    private final SliderSetting forwardSpeed = this.add(new SliderSetting("ForwardSpeed", 3.0, 0.5, 20.0, 0.1,
            () -> mode.getValue() == Mode.WindLongJump));
    private final SliderSetting maintainTime = this.add(new SliderSetting("MaintainTime", 50.0, 10.0, 500.0, 10.0,
            () -> mode.getValue() == Mode.WindLongJump).setSuffix("ms"));
    private final BooleanSetting antiKick = this.add(new BooleanSetting("AntiKick", true,
            () -> mode.getValue() == Mode.WindLongJump));

    // WindLongJump 内部状态
    private final Timer stopTimer = new Timer();
    private long boostStartTime;
    private boolean thrown;
    private boolean jumped;
    private boolean stopping;

    // WindCharge 内部状态
    private final Timer jumpTimer = new Timer();
    private boolean shouldJump = false;
    private boolean isThrowing = false;
    private int throwCheckTick = -1;
    private int preThrowCount = -1;
    private boolean timerActive = false; // 控制 Timer 加速是否启用

    public HighJump() {
        super("HighJump", Category.Movement);
        this.setChinese("高跳");
        INSTANCE = this;
    }

    @Override
    public String getInfo() {
        if (mode.getValue() == Mode.WindCharge) {
            return "Wind " + height.getValue();
        }
        if (mode.getValue() == Mode.WindLongJump) {
            return "Boost";
        }
        return mode.getValue().name();
    }

    @Override
    public void onEnable() {
        shouldJump = false;
        isThrowing = false;
        throwCheckTick = -1;
        preThrowCount = -1;
        timerActive = false;
        if (mode.getValue() == Mode.WindLongJump && !nullCheck()) {
            this.thrown = false;
            this.jumped = false;
            this.boostStartTime = 0L;
            this.stopping = false;
            if (!this.throwCharge()) {
                this.disable();
            } else {
                this.thrown = true;
                this.boostStartTime = System.currentTimeMillis();
            }
        }
    }

    @Override
    public void onDisable() {
        timerActive = false; // 关闭时确保 Timer 恢复
        this.thrown = false;
        this.boostStartTime = 0L;
        this.stopping = false;
        if (mode.getValue() == Mode.WindLongJump && mc.player != null) {
            MovementUtil.setMotionX(0.0);
            MovementUtil.setMotionZ(0.0);
        }
    }

    // ========== WindLongJump 模式：主循环 ==========
    @EventListener
    public void onUpdate(UpdateEvent updateEvent) {
        if (nullCheck() || mode.getValue() != Mode.WindLongJump) return;
        if (this.stopping) {
            if (this.antiKick.getValue() && this.stopTimer.passed(500L)) {
                BlockUtil.clickBlock(mc.player.getBlockPos().down(), Direction.DOWN, false, Hand.MAIN_HAND);
                this.disable();
            } else if (!this.antiKick.getValue()) {
                this.disable();
            }
        } else if (this.thrown && this.boostStartTime != 0L) {
            long elapsed = System.currentTimeMillis() - this.boostStartTime;
            long delayMs = (long) this.throwDelay.getValue();
            long endMs = delayMs + (long) this.maintainTime.getValue();
            if (elapsed >= delayMs && elapsed < endMs) {
                if (!this.jumped) {
                    if (mc.player.isOnGround()) {
                        mc.player.jump();
                    }
                    MovementUtil.setMotionY(this.upSpeed.getValue());
                    this.jumped = true;
                }
                double radians = Math.toRadians(Vermillion.ROTATION.rotationYaw);
                double value = this.forwardSpeed.getValue();
                MovementUtil.setMotionX(-Math.sin(radians) * value);
                MovementUtil.setMotionZ(Math.cos(radians) * value);
            } else if (elapsed >= endMs) {
                MovementUtil.setMotionX(0.0);
                MovementUtil.setMotionZ(0.0);
                this.stopping = true;
                this.stopTimer.reset();
            }
        }
    }

    private boolean throwCharge() {
        boolean inventory = false;
        ClientPlayerEntity player = mc.player;
        int slot;
        if (player.getMainHandStack().getItem() == Items.WIND_CHARGE) {
            slot = player.getInventory().selectedSlot;
        } else {
            slot = InventoryUtil.findItem(Items.WIND_CHARGE);
            if (slot == -1 && (slot = InventoryUtil.findItemInventorySlotFromZero(Items.WIND_CHARGE)) != -1) {
                inventory = true;
            }
        }
        if (slot == -1) {
            return false;
        }
        float rotationYaw = Vermillion.ROTATION.rotationYaw;
        Vermillion.ROTATION.snapBack();
        Vermillion.ROTATION.snapAt(rotationYaw, 90.0F);
        if (player.getMainHandStack().getItem() == Items.WIND_CHARGE) {
            Module.sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, rotationYaw, 90.0F));
            player.swingHand(Hand.MAIN_HAND);
        } else if (inventory) {
            InventoryUtil.inventorySwap(slot, player.getInventory().selectedSlot);
            Module.sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, rotationYaw, 90.0F));
            player.swingHand(Hand.MAIN_HAND);
            InventoryUtil.inventorySwap(slot, player.getInventory().selectedSlot);
            EntityUtil.syncInventory();
        } else {
            int oldSlot = player.getInventory().selectedSlot;
            InventoryUtil.switchToSlot(slot);
            Module.sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, rotationYaw, 90.0F));
            player.swingHand(Hand.MAIN_HAND);
            InventoryUtil.switchToSlot(oldSlot);
        }
        Vermillion.ROTATION.snapBack();
        return true;
    }

    // ========== Strafe 模式：跳跃倍率 ==========
    @EventListener
    public void onJump(JumpEvent event) {
        if (nullCheck() || mode.getValue() != Mode.Strafe || !event.isPost()) return;

        mc.player.setVelocity(
                mc.player.getVelocity().x,
                mc.player.getVelocity().y * multiplier.getValue(),
                mc.player.getVelocity().z
        );
    }

    // ========== WindCharge 模式：手动触发监听 ==========
    @EventListener(priority = 100)
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || mode.getValue() != Mode.WindCharge) return;
        if (autoThrow.getValue()) return;

        if (event.getPacket() instanceof PlayerInteractItemC2SPacket) {
            if (!isHoldingWindCharge()) return;
            if (!checkGroundCondition()) {
                if (autoDisable.getValue()) this.disable();
                return;
            }
            shouldJump = true;
            jumpTimer.reset();
        }
    }

    // ========== WindCharge 模式：主循环 ==========
    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || mode.getValue() != Mode.WindCharge) return;

        // 若 OnlyGround + AutoDisable 开启且不满足地面条件，立刻关闭模块
        if (onlyGround.getValue() && autoDisable.getValue() && !checkGroundCondition()) {
            this.disable();
            return;
        }

        if (autoThrow.getValue()) {
            // 投掷成功检测
            if (isThrowing && throwCheckTick > 0) {
                throwCheckTick--;
                if (throwCheckTick == 0) {
                    if (checkThrowSuccess()) {
                        shouldJump = true;
                        jumpTimer.reset();
                    }
                    isThrowing = false;
                }
            }

            // 尝试自动投掷
            if (!isThrowing && !shouldJump) {
                if (!checkGroundCondition()) {
                    if (autoDisable.getValue()) this.disable();
                    return;
                }
                tryThrowWindCharge();
            }
        }

        // 执行跳跃
        if (shouldJump && jumpTimer.passed((long) delay.getValue())) {
            if (addVelocity.getValue()) {
                mc.player.addVelocity(0, height.getValue(), 0);
            } else {
                mc.player.setVelocity(mc.player.getVelocity().x, height.getValue(), mc.player.getVelocity().z);
            }
            shouldJump = false;

            // 激活 Timer 加速（如果开启）
            if (useTimer.getValue()) {
                timerActive = true;
            }

            if (autoDisable.getValue()) {
                // 如果自动关闭，timerActive 会在 onDisable 中重置，此处直接关闭
                this.disable();
            }
        }

        // 若 Timer 处于激活状态，一旦落地就关闭（因为跳跃已完成）
        if (timerActive && mc.player.isOnGround()) {
            timerActive = false;
        }
    }

    // ========== Timer 加速控制 ==========
    @EventListener
    public void onTimer(TimerEvent event) {
        if (nullCheck() || mode.getValue() != Mode.WindCharge || !timerActive || !useTimer.getValue()) return;

        // 根据 TimerMode 和当前垂直速度方向决定是否加速
        double motionY = mc.player.getVelocity().y;
        boolean shouldSpeed = false;

        switch (timerMode.getValue()) {
            case Up -> shouldSpeed = motionY > 0;
            case Down -> shouldSpeed = motionY < 0;
            case Both -> shouldSpeed = motionY != 0; // 只要在空中就加速（垂直速度不为0）
        }

        if (shouldSpeed) {
            event.set(timerSpeed.getValueFloat());
        }
    }

    // ==================== 地面条件判断（内置 StrictGround 逻辑） ====================
    private boolean checkGroundCondition() {
        if (!onlyGround.getValue()) {
            return true;
        }
        if ((mc.player.isOnGround() || Vermillion.PLAYER.isInWeb(mc.player))) {
            BlockPos downPos = new BlockPosX(mc.player.getPos()).down();
            if (!mc.world.isAir(downPos)) {
                return true;
            }
        }
        return false;
    }

    // ==================== WindCharge 工具方法 ====================
    private void tryThrowWindCharge() {
        if (!hasWindCharge()) {
            if (autoDisable.getValue()) {
                CommandManager.sendMessageId("§4No Wind Charge found.", this.hashCode() - 1);
                this.disable();
            }
            return;
        }

        if (mc.player.getItemCooldownManager().isCoolingDown(Items.WIND_CHARGE)) {
            if (autoDisable.getValue()) {
                this.disable();
            }
            return;
        }

        int originalSlot = mc.player.getInventory().selectedSlot;
        int targetSlot = -1;
        boolean needSwitch = false;

        if (mc.player.getMainHandStack().getItem() != Items.WIND_CHARGE) {
            if (inventory.getValue()) {
                targetSlot = InventoryUtil.findItemInventorySlotFromZero(Items.WIND_CHARGE);
                if (targetSlot == -1) return;
                needSwitch = true;
            } else {
                targetSlot = InventoryUtil.findItem(Items.WIND_CHARGE);
                if (targetSlot == -1) return;
                needSwitch = true;
            }
        }

        if (needSwitch) {
            if (inventory.getValue()) {
                InventoryUtil.inventorySwap(targetSlot, originalSlot);
            } else {
                InventoryUtil.switchToSlot(targetSlot);
            }
        }

        ItemStack mainStack = mc.player.getMainHandStack();
        if (mainStack.getItem() != Items.WIND_CHARGE) {
            if (needSwitch) restoreSlot(originalSlot, targetSlot);
            return;
        }
        preThrowCount = mainStack.getCount();

        float yaw = mc.player.getYaw();
        float pitch = 90f;
        if (rotation.getValue()) {
            Vermillion.ROTATION.snapAt(yaw, pitch);
        }

        sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, yaw, pitch));
        EntityUtil.swingHand(Hand.MAIN_HAND, swing.getValue());

        if (rotation.getValue()) {
            Vermillion.ROTATION.snapBack();
        }

        if (needSwitch) {
            restoreSlot(originalSlot, targetSlot);
        }

        isThrowing = true;
        throwCheckTick = 2;
    }

    private boolean checkThrowSuccess() {
        ItemStack mainStack = mc.player.getMainHandStack();
        if (mainStack.getItem() == Items.WIND_CHARGE) {
            return mainStack.getCount() < preThrowCount;
        }
        return true;
    }

    private void restoreSlot(int originalSlot, int targetSlot) {
        if (inventory.getValue()) {
            InventoryUtil.inventorySwap(targetSlot, originalSlot);
        } else {
            InventoryUtil.switchToSlot(originalSlot);
        }
    }

    private boolean isHoldingWindCharge() {
        return mc.player.getMainHandStack().getItem() == Items.WIND_CHARGE
                || mc.player.getOffHandStack().getItem() == Items.WIND_CHARGE;
    }

    private boolean hasWindCharge() {
        if (isHoldingWindCharge()) return true;
        if (inventory.getValue()) {
            return InventoryUtil.findItemInventorySlotFromZero(Items.WIND_CHARGE) != -1;
        } else {
            return InventoryUtil.findItem(Items.WIND_CHARGE) != -1;
        }
    }

    // ==================== 模式枚举 ====================
    public enum Mode {
        Strafe,
        WindCharge,
        WindLongJump
    }

    public enum TimerMode {
        Up,
        Down,
        Both
    }
}