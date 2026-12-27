package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.c2s.play.VehicleMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * 弓箭秒杀（移植自 Lalahack BowKillerModule）。
 */
public class BowKiller extends Module {
    public static BowKiller INSTANCE;

    private final EnumSetting<GroundMode> mode = this.add(new EnumSetting<>("Mode", GroundMode.Default));
    private final SliderSetting runs = this.add(new SliderSetting("Runs", 10.0, 0.0, 200.0, 1.0));
    private final SliderSetting buffer = this.add(new SliderSetting("Buffer", 70.0, 0.0, 200.0, 1.0));
    private final SliderSetting teleports = this.add(new SliderSetting("Teleports", 0, 0, 100));
    private final SliderSetting interval = this.add(new SliderSetting("Interval", 25, 0, 100));
    private final BooleanSetting always = this.add(new BooleanSetting("Always", false));
    private final BooleanSetting rotate = this.add(new BooleanSetting("Rotate", false));
    private final BooleanSetting predict = this.add(new BooleanSetting("Predict", false, this::rotateVisible));
    private final SliderSetting ticks = this.add(new SliderSetting("Ticks", 1, 0, 5, this::rotateVisible));
    private final SliderSetting height = this.add(new SliderSetting("Height", 10, 0, 170, this::heightVisible));

    private int count;
    private boolean flag;
    private int lastTeleportId;

    public BowKiller() {
        super("BowKiller", Module.Category.Misc);
        this.setChinese("弓箭秒杀");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.count = 0;
        this.flag = false;
        this.lastTeleportId = 0;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost()) {
            return;
        }
        if (!this.isHoldingBow()) {
            this.flag = false;
            this.count = 0;
        } else if (mc.player.isUsingItem()) {
            if (this.flag) {
                this.count++;
            }
        } else {
            this.count = 0;
        }
    }

    @EventListener
    public void onReceive(PacketEvent.Receive event) {
        if (nullCheck()) {
            return;
        }
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket packet) {
            this.lastTeleportId = packet.getTeleportId();
        }
    }

    @EventListener
    public void onSend(PacketEvent.Send event) {
        if (nullCheck()) {
            return;
        }
        if (event.getPacket() instanceof PlayerInteractItemC2SPacket && mc.player.isOnGround() && this.isHoldingBow()) {
            this.flag = true;
        }

        if (event.getPacket() instanceof PlayerActionC2SPacket packet
                && packet.getAction() == PlayerActionC2SPacket.Action.RELEASE_USE_ITEM
                && this.isHoldingBow()) {
            this.flag = false;
            this.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_SPRINTING));
            if (this.count < this.runs.getValue() * 2.0 && !this.always.getValue()) {
                return;
            }

            boolean horizontalCollision = mc.player.horizontalCollision;
            int total = (int) (this.runs.getValue() + this.buffer.getValue());
            for (int i = 0; i < total; i++) {
                if (this.interval.getValue() != 0 && i != 0 && i % (int) this.interval.getValue() == 0) {
                    for (int j = 0; j < this.teleports.getValue(); j++) {
                        this.sendPacket(new TeleportConfirmC2SPacket(this.lastTeleportId));
                    }
                }

                float[] targetRotation = this.calcTargetRotation();
                float yaw = targetRotation != null ? targetRotation[0] : mc.player.getYaw();
                float pitch = targetRotation != null ? targetRotation[1] : mc.player.getPitch();
                if (this.mode.getValue() == GroundMode.Default) {
                    this.sendPacket(new PlayerMoveC2SPacket.Full(mc.player.getX(), mc.player.getY() + 1.3E-13, mc.player.getZ(), yaw, pitch, true));
                    this.sendPacket(new PlayerMoveC2SPacket.Full(mc.player.getX(), mc.player.getY() + 2.7E-13, mc.player.getZ(), yaw, pitch, false));
                } else if (this.mode.getValue() == GroundMode.Height) {
                    this.shootVerticalBow((int) this.height.getValue());
                    mc.player.setOnGround(true);
                }
            }
            this.count = 0;
        }
    }

    private void shootVerticalBow(int maxHeight) {
        int clearance = this.findVerticalClearance(maxHeight);
        int steps = (int) Math.abs((double) clearance / 10.0);
        steps = steps > 20 ? 1 : steps;
        BlockPos pos = mc.player.getBlockPos();
        BlockPos top1 = pos.add(0, clearance, 0);
        BlockPos top2 = pos.add(0, clearance + 1, 0);
        Vec3d origin = mc.player.getPos();
        if (!this.areBothReplaceable(top1, top2)) {
            return;
        }
        Entity vehicle = mc.player.getVehicle();
        if (vehicle != null) {
            for (int i = 0; i < steps - 1; i++) {
                this.sendPacket(new VehicleMoveC2SPacket(vehicle));
            }
            double x = vehicle.getX();
            double y = vehicle.getY();
            double z = vehicle.getZ();
            vehicle.setPosition(x, y + clearance, z);
            this.sendPacket(new VehicleMoveC2SPacket(vehicle));
            for (int i = 0; i < 2; i++) {
                vehicle.setPosition(origin);
                this.sendPacket(new VehicleMoveC2SPacket(vehicle));
            }
        } else {
            for (int i = 0; i < steps - 1; i++) {
                this.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(false));
            }
            this.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), mc.player.getY() + clearance, mc.player.getZ(), false));
            for (int i = 0; i < 2; i++) {
                this.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(origin.x, origin.y, origin.z, false));
            }
        }
    }

    private int findVerticalClearance(int maxHeight) {
        BlockPos pos = mc.player.getBlockPos();
        for (int y = pos.getY() + maxHeight; y > pos.getY(); y--) {
            BlockPos check = new BlockPos(pos.getX(), y, pos.getZ());
            if (this.areBothReplaceable(check, check.up())) {
                return y - pos.getY();
            }
        }
        return 0;
    }

    private boolean areBothReplaceable(BlockPos pos, BlockPos other) {
        return this.isReplaceableBlock(pos) && this.isReplaceableBlock(other);
    }

    private boolean isReplaceableBlock(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isReplaceable() && mc.world.getFluidState(pos).isEmpty() && !state.isOf(Blocks.POWDER_SNOW);
    }

    private float[] calcTargetRotation() {
        if (!this.rotate.getValue()) {
            return null;
        }
        PlayerEntity target = this.findNearestTarget();
        if (target == null) {
            return null;
        }
        Vec3d vec = target.getPos().add(0.0, target.getStandingEyeHeight() / 2.0, 0.0);
        if (this.predict.getValue()) {
            vec = vec.add(target.getVelocity().multiply(this.ticks.getValue()));
        }
        return this.calcAnglesTo(mc.player.getEyePos(), vec);
    }

    private PlayerEntity findNearestTarget() {
        double best = Double.MAX_VALUE;
        PlayerEntity target = null;
        for (PlayerEntity player : Vermillion.THREAD.getPlayers()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator() || Vermillion.FRIEND.isFriend(player)) {
                continue;
            }
            double dist = mc.player.squaredDistanceTo(player);
            if (dist < best) {
                best = dist;
                target = player;
            }
        }
        return target;
    }

    private float[] calcAnglesTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));
        return new float[]{
                mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()),
                mc.player.getPitch() + MathHelper.wrapDegrees(pitch - mc.player.getPitch())
        };
    }

    private boolean isHoldingBow() {
        return mc.player.getStackInHand(Hand.MAIN_HAND).isOf(Items.BOW)
                || mc.player.getStackInHand(Hand.OFF_HAND).isOf(Items.BOW);
    }

    private void sendPacket(Packet<?> packet) {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(packet);
        }
    }

    private boolean rotateVisible() {
        return this.rotate.getValue();
    }

    private boolean heightVisible() {
        return this.mode.getValue() == GroundMode.Height;
    }

    public enum GroundMode {
        Default,
        Height
    }
}
