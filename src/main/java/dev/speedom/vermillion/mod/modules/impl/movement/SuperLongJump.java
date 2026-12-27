package dev.speedom.vermillion.mod.modules.impl.movement;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BindSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;

public class SuperLongJump extends Module {
   public static SuperLongJump INSTANCE;
   private final BindSetting burstKey = this.add(new BindSetting("BurstKey", -1));
   private final SliderSetting doubleTapWindow = this.add(new SliderSetting("DoubleTap", 0.3, 0.1, 1.0, 0.05).setSuffix("s"));
   private final SliderSetting airSpeed = this.add(new SliderSetting("Speed", 0.6, 0.1, 2.0, 0.01));
   private final SliderSetting duration = this.add(new SliderSetting("Duration", 2.0, 0.1, 10.0, 0.1).setSuffix("s"));
   private final SliderSetting cooldown = this.add(new SliderSetting("Cooldown", 3.0, 0.0, 30.0, 0.5).setSuffix("s"));
   private final BooleanSetting slowFall = this.add(new BooleanSetting("SlowFall", true));
   private final SliderSetting fallSpeed = this.add(new SliderSetting("FallSpeed", 0.05, 0.01, 0.5, 0.01, this.slowFall::getValue).setSuffix("b/t"));
   private final BooleanSetting disableStrafeSpeed = this.add(new BooleanSetting("DisableStrafeSpeed", true));
   private final Timer doubleTapTimer = new Timer();
   private final Timer durationTimer = new Timer();
   private final Timer cooldownTimer = new Timer();
   private boolean wasKeyPressed = false;
   private boolean waitingForSecondTap = false;
   private boolean burstActive = false;
   private boolean savedStrafeSpeed = false;

   public SuperLongJump() {
      super("SuperLongJump", "Double-tap key to activate super long jump", Category.Movement);
      this.setChinese("超级远跳");
      INSTANCE = this;
   }

   @Override
   public void onEnable() {
      this.burstActive = false;
      this.waitingForSecondTap = false;
      this.wasKeyPressed = false;
      this.savedStrafeSpeed = false;
   }

   @Override
   public void onDisable() {
      this.burstActive = false;
      this.waitingForSecondTap = false;
      this.wasKeyPressed = false;
      this.restoreStrafe();
   }

   private void restoreStrafe() {
      if (this.savedStrafeSpeed && Strafe.INSTANCE != null && !Strafe.INSTANCE.isOn()) {
         Strafe.INSTANCE.enable();
      }
      this.savedStrafeSpeed = false;
   }

   @EventListener
   public void onUpdate(UpdateEvent event) {
      if (nullCheck()) return;
      boolean pressed = this.burstKey.isPressed();
      if (pressed && !this.wasKeyPressed) {
         if (!this.waitingForSecondTap || this.doubleTapTimer.passedMs((long)(this.doubleTapWindow.getValue() * 1000.0))) {
            this.waitingForSecondTap = true;
            this.doubleTapTimer.reset();
         } else if (this.cooldown.getValue() <= 0.0 || this.cooldownTimer.passedMs((long)(this.cooldown.getValue() * 1000.0))) {
            if (this.disableStrafeSpeed.getValue() && Strafe.INSTANCE != null && Strafe.INSTANCE.isOn()) {
               Strafe.INSTANCE.disable();
               this.savedStrafeSpeed = true;
            }
            this.burstActive = true;
            this.durationTimer.reset();
            this.waitingForSecondTap = false;
         }
      }

      this.wasKeyPressed = pressed;
      if (this.burstActive && this.durationTimer.passedMs((long)(this.duration.getValue() * 1000.0))) {
         this.burstActive = false;
         this.cooldownTimer.reset();
         this.restoreStrafe();
      }
   }

   @EventListener
   public void onMove(MoveEvent event) {
      if (nullCheck()) return;
      if (this.burstActive && this.durationTimer.passedMs((long)(this.duration.getValue() * 1000.0))) {
         this.burstActive = false;
         this.cooldownTimer.reset();
         this.restoreStrafe();
      } else if (this.burstActive && !mc.player.isOnGround() && MovementUtil.isMoving()) {
         if (this.slowFall.getValue()) {
            double motionY = MovementUtil.getMotionY();
            if (motionY < 0.0) {
               MovementUtil.setMotionY(Math.max(motionY, -this.fallSpeed.getValue()));
            }
         }
         double[] dir = MovementUtil.directionSpeed(this.airSpeed.getValue());
         event.setX(dir[0]);
         event.setZ(dir[1]);
      }
   }

   @Override
   public String getInfo() {
      if (this.burstActive) {
         long remain = (long)(this.duration.getValue() * 1000.0) - this.durationTimer.getMs();
         return String.format("%.1fs", Math.max(0.0, remain / 1000.0));
      }
      return null;
   }
}
