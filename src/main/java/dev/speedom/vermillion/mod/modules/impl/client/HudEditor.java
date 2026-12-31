package dev.speedom.vermillion.mod.modules.impl.client;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.TickEvent;
import dev.speedom.vermillion.mod.gui.ClickGuiScreen;
import dev.speedom.vermillion.mod.modules.Module;

public class HudEditor extends Module {
   public static HudEditor INSTANCE;

   public HudEditor() {
      super("HudEditor", "HudEditor", Module.Category.Client);
      this.setChinese("HUD编辑器");
      INSTANCE = this;
   }

   @Override
   public void onEnable() {
      super.onEnable();
      if (mc.player != null) {
         mc.execute(() -> mc.setScreen(ClickGuiScreen.getInstance()));
      }
   }

   @Override
   public void onDisable() {
      super.onDisable();
      if (mc.currentScreen instanceof ClickGuiScreen) {
         mc.execute(() -> mc.setScreen(null));
      }
   }

   @EventListener
   public void onTick(TickEvent event) {
      if (!(mc.currentScreen instanceof ClickGuiScreen)) {
         this.disable();
      }
   }
}
