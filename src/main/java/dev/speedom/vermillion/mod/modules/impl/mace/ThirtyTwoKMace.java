package dev.speedom.vermillion.mod.modules.impl.mace;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.asm.accessors.IPlayerMoveC2SPacket;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.util.ArrayList;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * 移植自 Forever 的 32KMace：向下丢风弹起跳、滞后抬升位置，再用重锤打出坠落伤害。
 */
public class ThirtyTwoKMace extends Module {
    public static ThirtyTwoKMace INSTANCE;

    private final BooleanSetting groundSpoof = this.add(new BooleanSetting("GroundSpoof", true));
    private final EnumSetting<LagMode> lagMode = this.add(new EnumSetting<>("LagMode", LagMode.Fly));
    private final SliderSetting delay = this.add(new SliderSetting("Delay", 400.0, 100.0, 3000.0, 10.0).setSuffix("ms"));
    private final SliderSetting tickUntilFly = this.add(new SliderSetting("DelayUntilSwitch", 50.0, 0.0, 1000.0, 10.0).setSuffix("ms"));
    private final SliderSetting lagDelay = this.add(new SliderSetting("LagDelay", 80.0, 0.0, 1000.0, 10.0).setSuffix("ms"));
    private final SliderSetting delayUntilAttack = this.add(new SliderSetting("DelayUntilAttack", 80.0, 0.0, 1000.0, 10.0).setSuffix("ms"));
    private final SliderSetting attackRange = this.add(new SliderSetting("AttackRange", 5.0, 1.0, 10.0, 0.1));
    private final SliderSetting lagFly = this.add(new SliderSetting("LagFly", 4.0, 0.1, 10.0, 0.1, () -> this.lagMode.is(LagMode.Fly)));
    private final SliderSetting smartXZ = this.add(new SliderSetting("SmartXZ", 3.0, 0.0, 10.0, 0.1, () -> this.lagMode.is(LagMode.Smart)));
    private final SliderSetting smartUp = this.add(new SliderSetting("SmartUp", 3.0, 0.0, 10.0, 0.1, () -> this.lagMode.is(LagMode.Smart)));
    private final SliderSetting smartDown = this.add(new SliderSetting("SmartDown", 3.0, 0.0, 10.0, 0.1, () -> this.lagMode.is(LagMode.Smart)));
    private final SliderSetting smartDistance = this.add(new SliderSetting("SmartDist", 2.0, 0.0, 10.0, 0.1, () -> this.lagMode.is(LagMode.Smart)));

    private final Timer loopTimer = new Timer();
    private final Timer delayTimer = new Timer();
    private int stage = 0;
    private boolean hasFlown = false;
    private boolean hasLagged = false;
    private PlayerEntity currentTarget = null;

    public ThirtyTwoKMace() {
        super("32KMace", "Wind charge + lag position + mace strike", Module.Category.Mace);
        this.setChinese("核弹重锤");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.resetStates();
    }

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (nullCheck()) {
            this.resetStates();
            return;
        }
        PlayerEntity target = this.findTarget(this.attackRange.getValue());
        if (target == null) {
            this.resetStates();
            return;
        }
        if (this.stage == 0) {
            if (this.loopTimer.passedMs(this.delay.getValue())) {
                this.currentTarget = target;
                this.throwWindChargeDown();
                this.delayTimer.reset();
                this.hasFlown = false;
                this.hasLagged = false;
                this.stage = 1;
            }
        } else if (this.stage == 1) {
            if (!this.hasFlown && this.delayTimer.passedMs(this.tickUntilFly.getValue())) {
                int maceSlot = this.findMaceSlot();
                if (maceSlot != -1 && mc.player.getInventory().selectedSlot != maceSlot) {
                    mc.player.getInventory().selectedSlot = maceSlot;
                    mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(maceSlot));
                }
                this.hasFlown = true;
            }
            if (!this.hasLagged && this.delayTimer.passedMs(this.lagDelay.getValue())) {
                this.applyLagBoost();
                this.hasLagged = true;
            }
            if (this.delayTimer.passedMs(this.delayUntilAttack.getValue())) {
                if (this.currentTarget != null && this.currentTarget.isAlive()
                        && mc.player.distanceTo(this.currentTarget) <= this.attackRange.getValue()) {
                    mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(this.currentTarget, mc.player.isSneaking()));
                    mc.getNetworkHandler().sendPacket(new HandSwingC2SPacket(Hand.MAIN_HAND));
                }
                this.resetStates();
            }
        }
    }

    @EventListener
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || !this.groundSpoof.getValue()) return;
        Packet<?> packet = event.getPacket();
        if (packet instanceof PlayerMoveC2SPacket && ((PlayerMoveC2SPacket) packet).isOnGround()) {
            ((IPlayerMoveC2SPacket) packet).setOnGround(false);
        }
    }

    private void applyLagBoost() {
        switch (this.lagMode.getValue()) {
            case Smart -> {
                ArrayList<BlockPos> candidates = new ArrayList<>();
                for (double x = mc.player.getX() - this.smartXZ.getValue(); x < mc.player.getX() + this.smartXZ.getValue(); x += 1.0) {
                    for (double z = mc.player.getZ() - this.smartXZ.getValue(); z < mc.player.getZ() + this.smartXZ.getValue(); z += 1.0) {
                        for (double y = mc.player.getY() - this.smartDown.getValue(); y < mc.player.getY() + this.smartUp.getValue(); y += 1.0) {
                            candidates.add(new BlockPos(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z)));
                        }
                    }
                }
                double bestDist = Double.MAX_VALUE;
                BlockPos bestPos = null;
                for (BlockPos pos : candidates) {
                    if (!this.canMove(pos)) continue;
                    Vec3d check = new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    float dist = MathHelper.sqrt((float) mc.player.squaredDistanceTo(check));
                    if (dist < this.smartDistance.getValue()) continue;
                    double sq = mc.player.squaredDistanceTo(new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
                    if (sq >= bestDist) continue;
                    bestDist = sq;
                    bestPos = pos;
                }
                if (bestPos == null) break;
                this.sendPos(bestPos.getX() + 0.5, bestPos.getY(), bestPos.getZ() + 0.5, false);
            }
            case Invalid -> {
                for (int i = 0; i < 20; ++i) {
                    this.sendPos(mc.player.getX(), mc.player.getY() + 1337.0, mc.player.getZ(), false);
                }
            }
            case TrollHack -> this.sendPos(mc.player.getX(), mc.player.getY() + 2.3400880035762786, mc.player.getZ(), false);
            case ToVoid -> this.sendPos(mc.player.getX(), -70.0, mc.player.getZ(), false);
            case ToVoid2 -> this.sendPos(mc.player.getX(), -7.0, mc.player.getZ(), false);
            case Normal -> this.sendPos(mc.player.getX(), mc.player.getY() + 1.9, mc.player.getZ(), false);
            case Rotation -> {
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(-180.0f, -90.0f, false));
                mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(180.0f, 90.0f, false));
            }
            case Fly -> this.sendPos(mc.player.getX(), mc.player.getY() + this.lagFly.getValue(), mc.player.getZ(), false);
            case Glide -> {
                this.sendPos(mc.player.getX(), mc.player.getY() + 1.1001, mc.player.getZ(), false);
                this.sendPos(mc.player.getX(), mc.player.getY() + 1.0605, mc.player.getZ(), false);
                this.sendPos(mc.player.getX(), mc.player.getY() + 1.0802, mc.player.getZ(), false);
                this.sendPos(mc.player.getX(), mc.player.getY() + 1.1127, mc.player.getZ(), false);
            }
        }
    }

    private void throwWindChargeDown() {
        int windChargeSlot;
        boolean fromInventory = false;
        if (mc.player.getMainHandStack().getItem() == Items.WIND_CHARGE) {
            windChargeSlot = mc.player.getInventory().selectedSlot;
        } else {
            windChargeSlot = InventoryUtil.findItem(Items.WIND_CHARGE);
            if (windChargeSlot == -1) {
                windChargeSlot = InventoryUtil.findItemInventorySlotFromZero(Items.WIND_CHARGE);
                if (windChargeSlot != -1) fromInventory = true;
            }
        }
        if (windChargeSlot == -1) return;

        float yaw = mc.player.getYaw();
        float pitch = 90.0f;
        Vermillion.ROTATION.snapAt(yaw, pitch);
        if (mc.player.getMainHandStack().getItem() == Items.WIND_CHARGE) {
            mc.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, yaw, pitch));
            mc.player.swingHand(Hand.MAIN_HAND);
        } else if (fromInventory) {
            int selected = mc.player.getInventory().selectedSlot;
            InventoryUtil.inventorySwap(windChargeSlot, selected);
            mc.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, yaw, pitch));
            mc.player.swingHand(Hand.MAIN_HAND);
            InventoryUtil.inventorySwap(windChargeSlot, selected);
            EntityUtil.syncInventory();
        } else {
            int oldSlot = mc.player.getInventory().selectedSlot;
            InventoryUtil.switchToSlot(windChargeSlot);
            mc.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, yaw, pitch));
            mc.player.swingHand(Hand.MAIN_HAND);
            InventoryUtil.switchToSlot(oldSlot);
        }
        Vermillion.ROTATION.snapBack();
    }

    private int findMaceSlot() {
        for (int i = 0; i < 9; ++i) {
            if (mc.player.getInventory().getStack(i).getItem() == Items.MACE) return i;
        }
        return -1;
    }

    private boolean canMove(BlockPos pos) {
        return mc.world.isAir(pos) && mc.world.isAir(pos.up());
    }

    private void sendPos(double x, double y, double z, boolean onGround) {
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, onGround));
    }

    private void resetStates() {
        this.stage = 0;
        this.hasFlown = false;
        this.hasLagged = false;
        this.currentTarget = null;
        this.loopTimer.reset();
    }

    private PlayerEntity findTarget(double maxRange) {
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || Vermillion.FRIEND.isFriend(player)) continue;
            double dist = mc.player.distanceTo(player);
            if (dist > maxRange || dist >= bestDist) continue;
            bestDist = dist;
            best = player;
        }
        return best;
    }

    public enum LagMode {
        Smart,
        Invalid,
        TrollHack,
        ToVoid,
        ToVoid2,
        Normal,
        Rotation,
        Fly,
        Glide
    }
}
