package dev.speedom.vermillion.mod.modules.impl.render;

import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;

public class ModelModify extends Module {
   public static ModelModify INSTANCE;
   public final EnumSetting<ModelModify.Mode> mode = this.add(new EnumSetting<>("Mode", ModelModify.Mode.Sneak));

   public ModelModify() {
      super("ModelModify", "Modify player model pose", Module.Category.Render);
      this.setChinese("模型修改");
      INSTANCE = this;
   }

   public boolean isSneak() {
      return this.isOn() && this.mode.is(ModelModify.Mode.Sneak);
   }

   public boolean isSit() {
      return this.isOn() && this.mode.is(ModelModify.Mode.Sit);
   }

   public boolean isSwim() {
      return this.isOn() && this.mode.is(ModelModify.Mode.Swim);
   }

   public boolean isProne() {
      return this.isOn() && this.mode.is(ModelModify.Mode.Prone);
   }

   public static enum Mode {
      Sneak,
      Sit,
      Swim,
      Prone;

      private Mode() {
      }
   }
}
