package dev.speedom.vermillion.mod.modules.settings;

import java.util.function.BooleanSupplier;

public abstract class Setting {
   private final BooleanSupplier visibility;
   private final String name;

   public Setting(String name) {
      this.name = name;
      this.visibility = null;
   }

   public Setting(String name, BooleanSupplier visibilityIn) {
      this.name = name;
      this.visibility = visibilityIn;
   }

   public boolean isVisible() {
      return this.visibility == null || this.visibility.getAsBoolean();
   }

   public String getName() {
      return this.name;
   }

   /**
    * 兼容桩方法：用于 AstronautReborn/Fentanyl 移植模块的中文翻译设置。
    * 原版 Setting 无此方法，AstronautReborn/Fentanyl 给所有 Setting 子类加了这个链式调用。
    * 这里做空实现返回 this，不影响运行时行为。
    */
   public Setting setChinese(String chinese) {
      return this;
   }

   private boolean hidden = false;

   public Setting setHidden() {
      this.hidden = true;
      return this;
   }

   public boolean isHidden() {
      return this.hidden;
   }
}
