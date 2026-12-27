package dev.speedom.vermillion.mod.modules.impl.render;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.Render3DEvent;
import dev.speedom.vermillion.api.utils.math.Animation;
import dev.speedom.vermillion.api.utils.math.Easing;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.Module.Category;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;

public class Zoom extends Module {
   public static Zoom INSTANCE;
   public static boolean on = false;
   public final EnumSetting<Easing> ease = this.add(new EnumSetting("Ease", Easing.CubicInOut));
   final SliderSetting fov = this.add(new SliderSetting("ZoomFov", 60.0, 0.0, 130.0, 1.0));
   final Animation animation = new Animation();
   private final SliderSetting animTime = this.add(new SliderSetting("AnimTime", 300, 0, 1000));
   public double currentFov;

   public Zoom() {
      super("Zoom", Module.Category.Render);
      this.setChinese("放大");
      INSTANCE = this;
      Vermillion.EVENT_BUS.subscribe(new Zoom.ZoomAnim());
   }

   @Override
   public void onEnable() {
      if (nullCheck()) {
         this.disable();
      }
   }

   public class ZoomAnim {
      @EventListener
      public void onRender3D(Render3DEvent event) {
         if (Zoom.this.isOn()) {
            Zoom.this.currentFov = Zoom.this.animation.get(Zoom.this.fov.getValue(), Zoom.this.animTime.getValueInt(), (Easing)Zoom.this.ease.getValue());
            Zoom.on = true;
         } else if (Zoom.on) {
            Zoom.this.currentFov = Zoom.this.animation.get(0.0, Zoom.this.animTime.getValueInt(), (Easing)Zoom.this.ease.getValue());
            if ((int)Zoom.this.currentFov == 0) {
               Zoom.on = false;
            }
         }
      }
   }
}
