package dev.speedom.vermillion.mod.modules.impl.movement;


import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.entity.effect.StatusEffects;

public class NewBlockStrafe extends Module {
    public static NewBlockStrafe INSTANCE;
    private final SliderSetting speed = this.add(new SliderSetting("Speed", 10.0, 0.0, 20.0, 1.0).setChinese("基础速度"));
    private final SliderSetting wSpeed = this.add(new SliderSetting("WebSpeed", 10.0, 0.0, 130.0, 2.5).setChinese("蛛网速度"));
    private final SliderSetting eSpeed = this.add(new SliderSetting("EffectSpeed", 10.0, 0.0, 50.0, 2.5).setChinese("药水速度"));

    public NewBlockStrafe() {
        super("NewBlockStrafe", "新方块灵活移动", Category.Movement);
        setChinese("新方块灵活移动");
        INSTANCE = this;
    }

    @EventListener
    public void onMove(MoveEvent event) {
        if (mc.player.isSpectator()) {
            return;
        }
        if (!EntityUtil.isInsideBlock()) return;
        double speed = this.speed.getValue();
        if (Vermillion.PLAYER.isInWeb(mc.player)) speed = wSpeed.getValue();
        else if (mc.player.hasStatusEffect(StatusEffects.SPEED)) speed = eSpeed.getValue();
        double moveSpeed = 0.2873 / 100 * speed;
        double n = mc.player.input.movementForward;
        double n2 = mc.player.input.movementSideways;
        double n3 = mc.player.getYaw();
        if (n == 0.0 && n2 == 0.0) {
            event.setX(0.0);
            event.setZ(0.0);
            return;
        } else if (n != 0.0 && n2 != 0.0) {
            n *= Math.sin(0.7853981633974483);
            n2 *= Math.cos(0.7853981633974483);
        }
        event.setX((n * moveSpeed * -Math.sin(Math.toRadians(n3)) + n2 * moveSpeed * Math.cos(Math.toRadians(n3))));
        event.setZ((n * moveSpeed * Math.cos(Math.toRadians(n3)) - n2 * moveSpeed * -Math.sin(Math.toRadians(n3))));
    }
}
