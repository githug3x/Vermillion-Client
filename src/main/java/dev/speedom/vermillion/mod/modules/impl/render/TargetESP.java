package dev.speedom.vermillion.mod.modules.impl.render;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.utils.render.CaptureMark;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

public class TargetESP extends Module {
    public static TargetESP INSTANCE;
    public final BooleanSetting nurikZapen = this.add(new BooleanSetting("NurikZapen", true));
    public final BooleanSetting players = this.add(new BooleanSetting("Players", true));
    public final BooleanSetting skipFriends = this.add(new BooleanSetting("SkipFriends", true));
    public final BooleanSetting skipDead = this.add(new BooleanSetting("SkipDead", true));
    public final BooleanSetting skipLogged = this.add(new BooleanSetting("SkipLogged", true));
    public final BooleanSetting autoTarget = this.add(new BooleanSetting("AutoTarget", true));
    public final SliderSetting range = this.add(new SliderSetting("Range", 20.0, 0.0, 50.0, 0.1));
    public final SliderSetting targetCount = this.add(new SliderSetting("TargetCount", 1.0, 1.0, 10.0, 1.0));
    public final BooleanSetting rainbow = this.add(new BooleanSetting("Rainbow", false));
    public final ColorSetting color = this.add(new ColorSetting("Color", new Color(155, 123, 255, 255)));
    public static Entity autoTargetEntity;
    public static List<Entity> autoTargetEntities = new ArrayList<>();

    public TargetESP() {
        super("TargetESP", Module.Category.Render);
        this.setChinese("目标ESP");
        INSTANCE = this;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck()) {
            return;
        }
        CaptureMark.tick();
        if (this.autoTarget.getValue()) {
            autoTargetEntities.clear();
            ArrayList<Entity> validEntities = new ArrayList<>();
            for (Entity entity : Vermillion.THREAD.getEntities()) {
                if (!(entity instanceof PlayerEntity) || entity == mc.player || !this.players.getValue()) continue;
                if (this.skipFriends.getValue() && Vermillion.FRIEND.isFriend((PlayerEntity) entity)) continue;
                double distance = entity.squaredDistanceTo(mc.player);
                if (!(this.range.getValue() <= 0.0) && !(distance <= this.range.getValue())) continue;
                validEntities.add(entity);
            }
            validEntities.sort((e1, e2) -> Double.compare(e1.squaredDistanceTo(mc.player), e2.squaredDistanceTo(mc.player)));
            int count = Math.min(this.targetCount.getValueInt(), validEntities.size());
            for (int i = 0; i < count; ++i) {
                autoTargetEntities.add(validEntities.get(i));
            }
            autoTargetEntity = autoTargetEntities.isEmpty() ? null : autoTargetEntities.get(0);
        }
    }

    @Override
    public void onRender3D(MatrixStack matrixStack) {
        if (nullCheck() || !this.nurikZapen.getValue()) {
            return;
        }
        if (this.autoTarget.getValue() && !autoTargetEntities.isEmpty()) {
            for (Entity entity : autoTargetEntities) {
                if (!this.players.getValue() || !(entity instanceof PlayerEntity) || this.skipDead.getValue() && !entity.isAlive() || this.skipFriends.getValue() && Vermillion.FRIEND.isFriend((PlayerEntity) entity) || !(this.range.getValue() <= 0.0) && !((double) entity.squaredDistanceTo(mc.player) <= this.range.getValue())) continue;
                CaptureMark.render(entity, this.color.getValue(), this.rainbow.getValue());
            }
        }
    }
}
