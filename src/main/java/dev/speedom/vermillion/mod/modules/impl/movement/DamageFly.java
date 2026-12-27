package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.eventbus.EventPriority;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.TickEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.asm.accessors.IEntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;


public class DamageFly extends Module {
    private final SliderSetting boostTicks =
            add(new SliderSetting("boostTicks", 8.0, 0.0, 1000.0).setChinese("加速时间"));
    private final SliderSetting hurtTime =
            add(new SliderSetting("hurtTime", 9.0, 1.0, 10.0).setChinese("受击时间"));
    private final SliderSetting speed =
            add(new SliderSetting("Speed", 1.0, 0.1, 5.0, 0.01).setChinese("飞行速度"));
    private boolean canBoost, damage, isVelocity;
    private int ticks;
    private double motion;

    public DamageFly() {
        super("DamageFly", "受击飞行", Category.Movement);
        setChinese("受击飞行");
    }

    @EventListener(priority = EventPriority.HIGH)
    public void onPacketReceive(PacketEvent.Receive e) {
        if (e.getPacket() instanceof EntityVelocityUpdateS2CPacket velPacket) {
            if (velPacket.getEntityId() != mc.player.getId()) return;
            int velocityY = ((IEntityVelocityUpdateS2CPacket) velPacket).getY();
            if (velocityY > 0)
                isVelocity = true;

            if (velocityY / 8000.0 > 0.2) {
                motion = velocityY / 8000.0;
                canBoost = true;
            }
        }
    }

    @EventListener
    public void onUpdate(TickEvent event) {
        if (event.isPost()) return;
        if (nullCheck()) return;

        if (mc.player.hurtTime == hurtTime.getValueInt())
            damage = true;

        if (damage && isVelocity) {
            if (canBoost) {
                mc.player.setVelocity(mc.player.getVelocity().x, motion * speed.getValue(), mc.player.getVelocity().z);
                ++ticks;
            }
            if (ticks >= boostTicks.getValueInt()) {
                isVelocity = false;
                canBoost = false;
                damage = false;
                ticks = 0;
            }
        }
    }

    @Override
    public void onEnable() {
        damage = false;
        canBoost = false;
        ticks = 0;
    }
}
