package dev.speedom.vermillion.mod.modules.impl.player;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.asm.accessors.IPlayerMoveC2SPacket;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.nagisa.GroundMace;
import dev.speedom.vermillion.mod.modules.impl.nagisa.SkyMace;
import dev.speedom.vermillion.mod.modules.impl.nagisa.TPMace;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full;

public class NoFall extends Module {
    private final EnumSetting<NoFallMode> mode = this.add(new EnumSetting<>("Mode", NoFallMode.Packet));
    private final SliderSetting distance = this.add(new SliderSetting("Distance", 3.0, 0.0, 8.0, 0.1));

    // 独立追踪下落距离，避免客户端 fallDistance 在侧碰方块等情况下被重置导致 NoFall 失效
    private double trackedFallDistance = 0.0;
    private double lastTrackedY = 0.0;
    private boolean hasLastTrackedY = false;

    public NoFall() {
        super("NoFall", Module.Category.Player);
        this.setChinese("没有摔落伤害");
    }

    @Override
    public void onEnable() {
        if (mc.player != null) {
            this.trackedFallDistance = mc.player.fallDistance;
            this.lastTrackedY = mc.player.getY();
            this.hasLastTrackedY = true;
        } else {
            this.trackedFallDistance = 0.0;
            this.hasLastTrackedY = false;
        }
    }

    @Override
    public void onDisable() {
        this.trackedFallDistance = 0.0;
        this.hasLastTrackedY = false;
    }

    @Override
    public String getInfo() {
        return this.mode.getValue().name();
    }

    private void updateTrackedFallDistance() {
        double currentY = mc.player.getY();
        if (!this.hasLastTrackedY) {
            this.lastTrackedY = currentY;
            this.hasLastTrackedY = true;
        }
        double downward = this.lastTrackedY - currentY;
        boolean canAccumulate = !mc.player.isOnGround()
                && !mc.player.isTouchingWater()
                && !mc.player.isInLava()
                && !mc.player.isClimbing()
                && !mc.player.isFallFlying()
                && !mc.player.hasVehicle();
        if (canAccumulate) {
            if (downward > 0.0) {
                this.trackedFallDistance += downward;
            }
        } else {
            this.trackedFallDistance = 0.0;
        }
        this.lastTrackedY = currentY;
    }

    private float getFallDistance() {
        return Math.max(mc.player.fallDistance, (float) this.trackedFallDistance);
    }

    private boolean isHoldingMace() {
        return mc.player != null
                && (mc.player.getMainHandStack().isOf(Items.MACE) || mc.player.getOffHandStack().isOf(Items.MACE));
    }

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (nullCheck()) {
            return;
        }
        this.updateTrackedFallDistance();

        // 手持重锤时暂停 NoFall 效果（不关闭模块）
        if (this.isHoldingMace()) {
            return;
        }
        // 所有 Mace 模块都需要保持 onGround=false，因此禁用 NoFall
        if (TPMace.shouldDisableNoFall()
                || SkyMace.shouldDisableNoFall()
                || GroundMace.shouldDisableNoFall()) {
            return;
        }

        if (this.mode.is(NoFallMode.Grim) && this.checkFalling()) {
            mc.getNetworkHandler().sendPacket(
                    new Full(
                            mc.player.getX(),
                            mc.player.getY() + 1.0E-9,
                            mc.player.getZ(),
                            mc.player.getYaw(),
                            mc.player.getPitch(),
                            false
                    )
            );
            mc.player.onLanding();
            // 重置追踪距离，保持与原 Grim 模式触发节奏一致
            this.trackedFallDistance = 0.0;
            this.lastTrackedY = mc.player.getY();
        }
    }

    private boolean checkFalling() {
        return this.getFallDistance() > mc.player.getSafeFallDistance()
                && !mc.player.isOnGround()
                && !mc.player.isFallFlying();
    }

    @EventListener
    public void onPacketSend(PacketEvent.Send event) {
        // 手持重锤时暂停 NoFall 效果（不关闭模块）
        if (this.isHoldingMace()) {
            return;
        }
        // 所有 Mace 模块都需要保持 onGround=false，因此禁用 NoFall
        if (TPMace.shouldDisableNoFall()
                || SkyMace.shouldDisableNoFall()
                || GroundMace.shouldDisableNoFall()) {
            return;
        }

        if (!nullCheck()) {
            // 如果穿着鞘翅，忽略处理（与鞘翅飞行相关）
            for (ItemStack is : mc.player.getArmorItems()) {
                if (is.getItem() == Items.ELYTRA) {
                    return;
                }
            }

            if (this.mode.is(NoFallMode.Packet)) {
                if (event.getPacket() instanceof PlayerMoveC2SPacket packet
                        && this.getFallDistance() >= (float) this.distance.getValue()
                       ) {
                    ((IPlayerMoveC2SPacket) packet).setOnGround(true);
                }
            }
        }
    }

    public enum NoFallMode {
        Packet,
        Grim
    }
}