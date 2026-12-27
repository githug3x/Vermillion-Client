package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.DeathMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;

/**
 * 死亡坐标重生欺骗（移植自 Lalahack RespawnSpoofModule）。
 */
public class RespawnSpoof extends Module {
    public static RespawnSpoof INSTANCE;

    private final BooleanSetting autoRespawn = this.add(new BooleanSetting("AutoRespawn", false));
    private final SliderSetting respawnDelay = this.add(new SliderSetting("RespawnDelay", 5, 1, 20, this.autoRespawn::getValue));
    private final SliderSetting sendExtraPos = this.add(new SliderSetting("SendExtraPos", 10, 5, 20));
    private final SliderSetting sendTick = this.add(new SliderSetting("SendTick", 18, 1, 100));

    private volatile double deathX;
    private volatile double deathY;
    private volatile double deathZ;
    private volatile float deathYaw;
    private volatile float deathPitch;
    private volatile boolean deathOnGround;
    private volatile boolean deathRecorded;
    private volatile boolean autoRespawnPending;
    private volatile boolean respawnRequested;
    private volatile int count;
    private volatile int extraPositionTicks;

    public RespawnSpoof() {
        super("RespawnSpoof", Module.Category.Misc);
        this.setChinese("死亡点重生");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.reset();
    }

    @Override
    public void onDisable() {
        this.reset();
    }

    @EventListener
    public void onReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof GameJoinS2CPacket) {
            this.reset();
        } else if (event.getPacket() instanceof DeathMessageS2CPacket packet) {
            ClientPlayerEntity player = mc.player;
            if (player != null && packet.playerId() == player.getId()) {
                this.deathX = player.getX();
                this.deathY = player.getY();
                this.deathZ = player.getZ();
                this.deathYaw = player.getYaw();
                this.deathPitch = player.getPitch();
                this.deathOnGround = player.isOnGround();
                this.deathRecorded = true;
                this.autoRespawnPending = this.autoRespawn.getValue();
                this.respawnRequested = false;
                this.count = 0;
                this.extraPositionTicks = 0;
            }
        } else if (event.getPacket() instanceof PlayerRespawnS2CPacket && !this.deathRecorded && !this.respawnRequested && this.extraPositionTicks <= 0) {
            this.reset();
        }
    }

    @EventListener
    public void onSend(PacketEvent.Send event) {
        if (event.getPacket() instanceof ClientStatusC2SPacket packet
                && packet.getMode() == ClientStatusC2SPacket.Mode.PERFORM_RESPAWN
                && this.deathRecorded) {
            this.autoRespawnPending = false;
            this.respawnRequested = true;
            this.extraPositionTicks = this.sendTick.getValueInt();
        }
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || !event.isPost()) {
            return;
        }
        if (this.autoRespawnPending && this.deathRecorded && !this.respawnRequested) {
            if (++this.count >= this.respawnDelay.getValue()) {
                this.count = 0;
                this.sendStatus();
            }
        } else if (this.respawnRequested && this.extraPositionTicks > 0) {
            this.sendExtraPositionPackets();
            this.extraPositionTicks--;
            if (this.extraPositionTicks <= 0) {
                this.resetState();
            }
        }
    }

    private void sendExtraPositionPackets() {
        if (mc.getNetworkHandler() == null) {
            return;
        }
        for (int i = 0; i < this.sendExtraPos.getValue(); i++) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.Full(
                    this.deathX, this.deathY, this.deathZ, this.deathYaw, this.deathPitch, this.deathOnGround
            ));
        }
    }

    private void sendStatus() {
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new ClientStatusC2SPacket(ClientStatusC2SPacket.Mode.PERFORM_RESPAWN));
        }
    }

    private void resetState() {
        this.deathRecorded = false;
        this.autoRespawnPending = false;
        this.respawnRequested = false;
        this.count = 0;
        this.extraPositionTicks = 0;
    }

    private void reset() {
        this.resetState();
    }
}
