package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.interfaces.SpearStabMarker;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.core.impl.RotationManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.movement.ElytraFly;
import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import dev.speedom.vermillion.mod.modules.settings.enums.SwingSide;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class SpearAuraPlus extends Module {
   private static final int FALLBACK_DELAY_TICKS = 13;
   private static final int FALLBACK_MAX_TICKS = 250;
   private static final float FALLBACK_MIN_REL = 4.6F;
   private static final float FALLBACK_MIN_REACH = 2.0F;
   private static final float FALLBACK_MAX_REACH = 4.5F;
   private static final float AIM_TOLERANCE = 2.0F;
   private static final int MIN_LEG_TICKS = 4;
   private static final float[] AVOID_STEPS = new float[]{12.0F, 24.0F, 36.0F, 48.0F, 60.0F, 75.0F, 90.0F};
   private static final double AVOID_SPEED_LOOKAHEAD = 6.0;
   private static final double AVOID_HALF_WIDTH = 0.45;
   public static SpearAuraPlus INSTANCE;
   public static Entity target;

   public final EnumSetting<Page> page = this.add(new EnumSetting("Page", Page.General));
   public final SliderSetting range = this.add(new SliderSetting("Range", 4.0, 0.1, 7.0, 0.1, () -> this.page.getValue() == Page.General));
   public final SliderSetting targetRange = this.add(
      new SliderSetting("TargetRange", 6.0, 0.1, 14.0, 0.1, () -> this.page.getValue() == Page.General)
   );
   public final EnumSetting<AttackMode> attackMode = this.add(
      new EnumSetting("AttackMode", AttackMode.Charged, () -> this.page.getValue() == Page.General)
   );
   public final BooleanSetting holdCharge = this.add(
      new BooleanSetting("HoldCharge", true, () -> this.page.getValue() == Page.General && this.attackMode.getValue() == AttackMode.Charged)
   );
   public final SliderSetting extraCharge = this.add(
      new SliderSetting(
         "ExtraCharge", 2.0, 0.0, 20.0, 1.0, () -> this.page.getValue() == Page.General && this.attackMode.getValue() == AttackMode.Charged
      )
   );
   public final BooleanSetting maceSwap = this.add(
      new BooleanSetting("MaceSwap", false, () -> this.page.getValue() == Page.General && this.attackMode.getValue() == AttackMode.Normal)
   );
   public final BooleanSetting maceInventory = this.add(
      new BooleanSetting(
         "MaceInventory",
         false,
         () -> this.page.getValue() == Page.General && this.attackMode.getValue() == AttackMode.Normal && this.maceSwap.getValue()
      )
   );
   public final SliderSetting hurtTime = this.add(new SliderSetting("HurtTime", 10.0, 0.0, 10.0, 1.0, () -> this.page.getValue() == Page.General));
   public final BooleanSetting whileEating = this.add(new BooleanSetting("WhileUsing", false, () -> this.page.getValue() == Page.General));
   public final BooleanSetting playersOnly = this.add(new BooleanSetting("PlayersOnly", true, () -> this.page.getValue() == Page.General));
   public final EnumSetting<TargetMode> targetFilter = this.add(
      new EnumSetting("TargetFilter", TargetMode.DISTANCE, () -> this.page.getValue() == Page.General)
   );
   public final SliderSetting chargeDistance = this.add(
      new SliderSetting("ChargeDistance", 6.0, 1.0, 15.0, 0.5, () -> this.page.getValue() == Page.Movement)
   );
   public final BooleanSetting straightLine = this.add(new BooleanSetting("StraightLine", true, () -> this.page.getValue() == Page.Movement));
   public final SliderSetting lineDot = this.add(
      new SliderSetting("LineDot", 0.65, 0.0, 1.0, 0.05, () -> this.page.getValue() == Page.Movement && this.straightLine.getValue())
   );
   public final BooleanSetting autoAlign = this.add(
      new BooleanSetting("AutoAlign", true, () -> this.page.getValue() == Page.Movement && this.straightLine.getValue())
   );
   public final BooleanSetting returnAfter = this.add(new BooleanSetting("ReturnAfter", true, () -> this.page.getValue() == Page.Movement));
   public final SliderSetting moveSpeed = this.add(new SliderSetting("MoveSpeed", 0.28, 0.05, 1.5, 0.01, () -> this.page.getValue() == Page.Movement));
   public final SliderSetting chargeSpeed = this.add(
      new SliderSetting("ChargeSpeed", 0.55, 0.1, 2.0, 0.01, () -> this.page.getValue() == Page.Movement)
   );
   public final SliderSetting reachMargin = this.add(
      new SliderSetting("ReachMargin", 0.35, 0.0, 2.0, 0.05, () -> this.page.getValue() == Page.Movement)
   );
   public final BooleanSetting elytra = this.add(new BooleanSetting("ElytraFly", true, () -> this.page.getValue() == Page.Movement));
   public final SliderSetting climbSpeed = this.add(
      new SliderSetting("ClimbSpeed", 0.35, 0.05, 1.5, 0.05, () -> this.page.getValue() == Page.Movement && this.elytra.getValue())
   );
   public final SliderSetting diveHeight = this.add(
      new SliderSetting("DiveHeight", 1.5, 0.0, 8.0, 0.5, () -> this.page.getValue() == Page.Movement && this.elytra.getValue())
   );
   public final SliderSetting maxYGap = this.add(
      new SliderSetting("MaxYGap", 12.0, 1.0, 32.0, 1.0, () -> this.page.getValue() == Page.Movement)
   );
   public final EnumSetting<FlyMode> flyMode = this.add(
      new EnumSetting("FlyMode", FlyMode.Pass, () -> this.page.getValue() == Page.Movement && this.elytra.getValue())
   );
   public final SliderSetting launchDistance = this.add(
      new SliderSetting(
         "LaunchDistance",
         8.0,
         3.0,
         40.0,
         0.5,
         () -> this.page.getValue() == Page.Movement && this.elytra.getValue() && this.flyMode.getValue() == FlyMode.Shuttle
      )
   );
   public final SliderSetting launchRadius = this.add(
      new SliderSetting(
         "LaunchRadius",
         1.5,
         0.5,
         6.0,
         0.5,
         () -> this.page.getValue() == Page.Movement && this.elytra.getValue() && this.flyMode.getValue() == FlyMode.Shuttle
      )
   );
   public final BooleanSetting followTarget = this.add(
      new BooleanSetting(
         "FollowTarget",
         true,
         () -> this.page.getValue() == Page.Movement && this.elytra.getValue() && this.flyMode.getValue() == FlyMode.Shuttle
      )
   );
   public final BooleanSetting alignSpeed = this.add(new BooleanSetting("AlignSpeed", true, () -> this.page.getValue() == Page.Movement));
   public final SliderSetting speedMargin = this.add(
      new SliderSetting("SpeedMargin", 1.35, 1.0, 3.0, 0.05, () -> this.page.getValue() == Page.Movement && this.alignSpeed.getValue())
   );
   public final BooleanSetting avoidBlocks = this.add(new BooleanSetting("AvoidBlocks", true, () -> this.page.getValue() == Page.Movement));
   public final SliderSetting avoidDistance = this.add(
      new SliderSetting("AvoidDistance", 4.0, 1.0, 12.0, 0.5, () -> this.page.getValue() == Page.Movement && this.avoidBlocks.getValue())
   );
   public final SliderSetting avoidAngle = this.add(
      new SliderSetting("AvoidAngle", 60.0, 15.0, 90.0, 5.0, () -> this.page.getValue() == Page.Movement && this.avoidBlocks.getValue())
   );
   public final BooleanSetting rotate = this.add(new BooleanSetting("Rotate", true, () -> this.page.getValue() == Page.Rotate));
   public final EnumSetting<RotateMode> rotateMode = this.add(
      new EnumSetting("RotateMode", RotateMode.Silent, () -> this.page.getValue() == Page.Rotate && this.rotate.getValue())
   );
   public final BooleanSetting rotateMoveTarget = this.add(
      new BooleanSetting("RotateMovement", true, () -> this.page.getValue() == Page.Rotate && this.rotate.getValue())
   );
   public final BooleanSetting aimTarget = this.add(
      new BooleanSetting("AimTarget", true, () -> this.page.getValue() == Page.Rotate && this.rotate.getValue())
   );
   public final SliderSetting priority = this.add(
      new SliderSetting("Priority", 50.0, 0.0, 100.0, 1.0, () -> this.page.getValue() == Page.Rotate && this.rotate.getValue())
   );
   public final BooleanSetting targetEsp = this.add(new BooleanSetting("TargetESP", true, () -> this.page.getValue() == Page.Render));
   public final ColorSetting espFill = this.add(
      new ColorSetting("ESPFill", new Color(80, 160, 255, 50), () -> this.page.getValue() == Page.Render && this.targetEsp.getValue())
   );
   public final ColorSetting espOutline = this.add(
      new ColorSetting("ESPOutline", new Color(80, 160, 255, 200), () -> this.page.getValue() == Page.Render && this.targetEsp.getValue())
   );

   private State state = State.IDLE;
   private Vec3d moveAwayGoal = null;
   private Vec3d returnGoal = null;
   private Vec3d chargeAxis = null;
   private Vec3d passDirection = null;
   private int chargeTick = -1;
   private int chargeSlot = -1;
   private int chargeHeldSlot = -1;
   private boolean elytraControl = false;
   private Vec3d shuttleAxis = null;
   private Vec3d shuttleGoal = null;
   private Side shuttleSide = Side.In;
   private int legStartTick = -1;
   private boolean crossed = false;
   private boolean forwardHeld = false;
   private float aimYaw = 0.0F;
   private boolean aimYawSet = false;
   private Vec3d aimTargetVec = null;
   private boolean selfCharging = false;

   public SpearAuraPlus() {
      super("SpearAura+", "Charges enemies with a spear, holding the charge through the pass", Category.Spear);
      this.setChinese("长矛光环+");
      INSTANCE = this;
   }

   @Override
   public void onEnable() {
      this.resetState();
   }

   @Override
   public void onDisable() {
      this.resetState();
   }

   @EventListener
   public void onTick(ClientTickEvent event) {
      if (event.isPost()) return;
      if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
         this.resetState();
         return;
      }
      if (!this.whileEating.getValue() && this.isUsingForeignItem()) {
         if (this.state != State.IDLE) {
            this.resetState();
         }
         return;
      }
      if (!this.hasSpear()) {
         this.resetState();
         return;
      }

      this.updateElytraControl();
      switch (this.state) {
         case IDLE:
            this.tickIdle();
            break;
         case MOVING_AWAY:
            this.tickMovingAway();
            break;
         case CHARGING:
            this.tickCharging();
            break;
         case ATTACKING:
            this.tickAttacking();
            break;
         case RETURNING:
            this.tickReturning();
            break;
         case SHUTTLE:
            this.tickShuttle();
      }
   }

   @EventListener
   public void onRotation(RotationEvent event) {
      if (!this.rotate.getValue() || this.rotateMode.getValue() != RotateMode.Silent) return;
      if (this.aimTargetVec == null) return;
      event.setTarget(this.aimTargetVec, 1.0F, this.priority.getValueFloat());
   }

   private void updateElytraControl() {
      ElytraFly elytraFly = ElytraFly.INSTANCE;
      boolean should = this.elytra.getValue()
         && elytraFly != null
         && elytraFly.isOn()
         && elytraFly.isFallFlying()
         && this.attackMode.getValue() == AttackMode.Charged
         && (this.state == State.MOVING_AWAY
            || this.state == State.CHARGING
            || this.state == State.RETURNING
            || this.state == State.SHUTTLE);
      if (should != this.elytraControl) {
         if (should) {
            this.elytraControl = true;
            elytraFly.externalControl = true;
         } else {
            this.releaseElytraControl();
         }
      }
   }

   private void releaseElytraControl() {
      if (this.elytraControl && ElytraFly.INSTANCE != null) {
         ElytraFly.INSTANCE.externalControl = false;
      }
      this.elytraControl = false;
   }

   private void tickIdle() {
      target = this.findTarget(this.targetRange.getValue());
      if (target == null) return;

      if (this.attackMode.getValue() == AttackMode.Normal) {
         if (this.rotate.getValue() && this.aimTarget.getValue() && this.isInAimRange(target)) {
            this.aimAt(this.getAttackVec(target));
         }
         if (this.canAttack(target) && this.cooldownReady()) {
            this.state = State.ATTACKING;
         }
      } else {
         this.returnGoal = mc.player.getPos();
         if (this.shuttleMode()) {
            this.beginShuttle();
         } else {
            Vec3d axis = this.horizontalDir(mc.player.getPos(), target.getPos());
            if (axis.lengthSquared() < 1.0E-6) {
               axis = this.playerFacingHorizontal();
            }
            this.chargeAxis = axis;
            this.moveAwayGoal = this.retreatGoal(axis);
            this.state = State.MOVING_AWAY;
         }
      }
   }

   private void tickMovingAway() {
      if (!this.isTargetValid(target)) {
         this.finishOrReturn();
      } else if (this.moveAwayGoal == null) {
         this.resetState();
      } else {
         this.beginCharge();
         if (this.straightLine.getValue() && this.autoAlign.getValue() && this.chargeAxis != null) {
            this.moveAwayGoal = this.retreatGoal(this.chargeAxis);
         }
         boolean verticalClose = !this.flying() || Math.abs(mc.player.getPos().y - this.moveAwayGoal.y) < 1.0;
         if (this.hDist(mc.player.getPos(), this.moveAwayGoal) < 0.5 && verticalClose && this.chargeArmed()) {
            this.passDirection = this.horizontalDir(mc.player.getPos(), target.getPos());
            if (this.passDirection.lengthSquared() < 1.0E-6) {
               this.passDirection = this.playerFacingHorizontal();
            }
            this.state = State.CHARGING;
         } else {
            this.applyHorizontalVelocity(this.moveAwayGoal, this.moveSpeed.getValue());
            if (this.rotate.getValue()) {
               this.aimAt(this.getAttackVec(target));
            }
         }
      }
   }

   private void tickCharging() {
      if (!this.isTargetValid(target)) {
         this.finishOrReturn();
      } else if (!this.selfCharging) {
         this.state = State.MOVING_AWAY;
      } else if (this.chargeExpired()) {
         this.startNextPass();
      } else {
         this.beginCharge();
         Vec3d attackVec = this.getAttackVec(target);
         if (this.rotate.getValue()) {
            this.aimAt(attackVec);
         }

         double eyeDist = this.eyeDist(target);
         double nearLimit = this.minReach() + this.reachMargin.getValue();
         if (eyeDist <= nearLimit) {
            Vec3d direction = this.passDirection != null ? this.passDirection : this.playerFacingHorizontal();
            if (this.alignSpeed.getValue() && this.flying()) {
               Vec3d velocity = mc.player.getVelocity();
               if (Math.abs(velocity.y) > 0.1) {
                  direction = new Vec3d(direction.x, velocity.y / this.chargeSpeed.getValue(), direction.z);
               }
            }
            Vec3d goal = mc.player.getPos().add(direction);
            this.applyHorizontalVelocity(goal, this.chargeSpeed.getValue());
            mc.player.setSneaking(true);
            if (eyeDist > nearLimit * 0.5 && !this.isInFront()) {
               this.startNextPass();
            }
         } else if (eyeDist > this.maxReach()) {
            if (!this.chargeApproach()) {
               this.applyHorizontalVelocity(this.chargeGoal(), this.chargeSpeed.getValue());
            }
            mc.player.setSneaking(true);
         } else {
            if (this.straightLine.getValue()) {
               Vec3d toTarget = this.horizontalDir(mc.player.getPos(), target.getPos());
               Vec3d facing = this.playerFacingHorizontal();
               if (toTarget.x * facing.x + toTarget.z * facing.z < this.lineDot.getValue()) {
                  return;
               }
            }
            if (!this.chargeApproach()) {
               this.applyHorizontalVelocity(this.chargeGoal(), this.chargeSpeed.getValue());
            }
            mc.player.setSneaking(true);
         }
      }
   }

   private boolean chargeApproach() {
      return this.alignSpeed.getValue() && this.flying() && this.applyAimedVelocity(target, this.chargeSpeed.getValue());
   }

   private Vec3d chargeGoal() {
      if (target == null) {
         return mc.player.getPos();
      }
      if (!this.flying()) {
         return target.getPos();
      }
      Vec3d attackVec = this.getAttackVec(target);
      return new Vec3d(attackVec.x, attackVec.y - mc.player.getEyeHeight(mc.player.getPose()), attackVec.z);
   }

   private boolean shuttleMode() {
      return this.elytra.getValue() && this.flyMode.getValue() == FlyMode.Shuttle && this.flying();
   }

   private void beginShuttle() {
      Vec3d axis = this.horizontalDir(target.getPos(), mc.player.getPos());
      this.shuttleAxis = axis.lengthSquared() < 1.0E-6 ? this.playerFacingHorizontal() : axis;
      this.shuttleSide = Side.In;
      this.shuttleGoal = this.launchPoint(this.shuttleSide);
      this.crossed = false;
      this.legStartTick = mc.player.age;
      this.state = State.SHUTTLE;
   }

   private Vec3d launchPoint(Side side) {
      Vec3d center = target.getPos();
      Vec3d offset = this.shuttleAxis.multiply(this.legDistance(side));
      return new Vec3d(center.x + offset.x, center.y + this.passHeight(), center.z + offset.z);
   }

   private double legDistance(Side side) {
      double inner = Math.max(
         this.minReach() + this.reachMargin.getValue(),
         (this.minReach() + Math.min(this.range.getValue(), this.maxReach())) * 0.5
      );
      return side == Side.Out ? Math.max(this.launchDistance.getValue(), inner + 2.0) : inner;
   }

   private void tickShuttle() {
      if (!this.isTargetValid(target)) {
         this.holdForward(false);
         this.releaseElytraSteering();
         this.finishOrReturn();
      } else if (!this.shuttleMode()) {
         this.resetState();
      } else if (this.shuttleGoal != null && this.shuttleAxis != null) {
         this.beginCharge();
         if (this.followTarget.getValue()) {
            this.shuttleGoal = this.launchPoint(this.shuttleSide);
         }
         if (this.rotate.getValue()) {
            this.aimAt(this.getAttackVec(target));
         }
         this.steerElytra(this.shuttleGoal);

         double eyeDist = this.eyeDist(target);
         if (this.shuttleSide == Side.In && this.alignSpeed.getValue() && eyeDist <= this.maxReach() + 2.0) {
            this.applyAimedVelocity(target, this.chargeSpeed.getValue());
         }
         if (eyeDist <= this.maxReach() && eyeDist >= this.minReach()) {
            this.crossed = true;
         }

         double inner = this.legDistance(Side.In);
         double outer = this.legDistance(Side.Out);
         double tolerance = Math.min(this.launchRadius.getValue(), (outer - inner) / 3.0);
         double horizontal = this.hDist(mc.player.getPos(), target.getPos());
         boolean reached = this.shuttleSide == Side.Out ? horizontal >= outer - tolerance : horizontal <= inner;
         if (this.shuttleSide == Side.In) {
            if (this.crossed || reached || this.chargeExpired() || eyeDist < this.minReach()) {
               this.shuttleSide = Side.Out;
               this.shuttleGoal = this.launchPoint(this.shuttleSide);
               this.legStartTick = mc.player.age;
            }
         } else if (reached && mc.player.age - this.legStartTick >= MIN_LEG_TICKS) {
            if (!this.chargeArmed()) {
               this.holdForward(false);
               return;
            }
            this.shuttleSide = Side.In;
            this.shuttleGoal = this.launchPoint(this.shuttleSide);
            this.crossed = false;
            this.legStartTick = mc.player.age;
         }

         this.holdForward(true);
      } else {
         this.resetState();
      }
   }

   private void holdForward(boolean pressed) {
      if (mc.options == null) return;
      if (pressed) {
         if (!mc.options.useKey.isPressed()) {
            mc.options.useKey.setPressed(true);
            this.forwardHeld = true;
         }
      } else if (this.forwardHeld) {
         mc.options.useKey.setPressed(false);
         this.forwardHeld = false;
      }
   }

   private void steerElytra(Vec3d goal) {
      if (ElytraFly.INSTANCE == null) return;
      Vec3d direction = this.horizontalDir(mc.player.getPos(), goal);
      if (direction.lengthSquared() < 1.0E-6) return;
      if (this.aimAxisMove()) {
         this.aimYaw = yawOf(direction);
      }
      // 在原版客户端中这里原本由 ElytraFly 自行转向；这里直接按目标点接管速度，使 Shuttle 真正飞行
      this.applyHorizontalVelocity(goal, this.chargeSpeed.getValue());
   }

   private float avoidYaw(float yaw) {
      if (!this.avoidBlocks.getValue() || this.pathClear(yaw)) {
         return yaw;
      }
      float maxAngle = this.avoidAngle.getValueFloat();
      for (float step : AVOID_STEPS) {
         if (step > maxAngle) break;
         if (this.pathClear(yaw + step)) return yaw + step;
         if (this.pathClear(yaw - step)) return yaw - step;
      }
      return yaw;
   }

   private boolean pathClear(float yaw) {
      double radians = Math.toRadians(yaw);
      Vec3d direction = new Vec3d(-Math.sin(radians), 0.0, Math.cos(radians));
      Vec3d side = new Vec3d(-direction.z, 0.0, direction.x).multiply(AVOID_HALF_WIDTH);
      Vec3d velocity = mc.player.getVelocity();
      double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
      double length = this.avoidDistance.getValue() + speed * AVOID_SPEED_LOOKAHEAD;
      Vec3d offset = direction.multiply(length);
      Vec3d eye = mc.player.getEyePos();
      Vec3d feet = new Vec3d(eye.x, mc.player.getPos().y + 0.3, eye.z);
      for (Vec3d origin : new Vec3d[]{eye, feet}) {
         for (Vec3d lateral : new Vec3d[]{Vec3d.ZERO, side, side.multiply(-1.0)}) {
            Vec3d start = origin.add(lateral);
            if (!this.rayClear(start, start.add(offset))) {
               return false;
            }
         }
      }
      return true;
   }

   private boolean rayClear(Vec3d start, Vec3d end) {
      HitResult hit = mc.world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
      return hit.getType() == HitResult.Type.MISS;
   }

   private static float yawOf(Vec3d direction) {
      return (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
   }

   private void releaseElytraSteering() {
   }

   private void startNextPass() {
      if (!this.holdCharge.getValue() || this.chargeExpired()) {
         this.releaseCharge();
      }
      Vec3d axis = this.horizontalDir(mc.player.getPos(), target.getPos());
      this.chargeAxis = axis.lengthSquared() < 1.0E-6 ? this.playerFacingHorizontal() : axis;
      this.moveAwayGoal = this.retreatGoal(this.chargeAxis);
      this.state = State.MOVING_AWAY;
   }

   private void tickAttacking() {
      if (!this.isTargetValid(target)) {
         this.resetState();
      } else {
         if (this.rotate.getValue()) {
            this.aimAt(this.getAttackVec(target));
         }
         if (this.cooldownReady() && (!this.rotate.getValue() || this.isAimedAt(target))) {
            this.doAttack(target);
            this.finishOrReturn();
         }
      }
   }

   private void tickReturning() {
      if (this.returnGoal == null) {
         this.resetState();
      } else {
         Vec3d pos = mc.player.getPos();
         boolean arrived = this.hDist(pos, this.returnGoal) < 0.4
            && (!this.flying() || Math.abs(pos.y - this.returnGoal.y) < 1.0);
         if (arrived) {
            this.resetState();
         } else {
            this.applyHorizontalVelocity(this.returnGoal, this.moveSpeed.getValue());
            if (this.rotate.getValue() && this.rotateMoveTarget.getValue()) {
               this.aimAt(this.returnGoal);
            }
         }
      }
   }

   private void finishOrReturn() {
      this.releaseCharge();
      target = null;
      if (this.returnAfter.getValue() && this.returnGoal != null) {
         this.state = State.RETURNING;
      } else {
         this.resetState();
      }
   }

   private void beginCharge() {
      if (mc.interactionManager == null || mc.player == null) return;
      int slot = this.findSpearSlot();
      if (slot == -1) return;

      if (!this.selfCharging) {
         this.chargeSlot = mc.player.getInventory().selectedSlot;
         InventoryUtil.switchToSlot(slot);
         mc.options.useKey.setPressed(true);
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
         this.selfCharging = true;
         this.chargeTick = mc.player.age;
         this.chargeHeldSlot = slot;
      } else if (!this.chargeHoldIntact()) {
         this.releaseCharge();
      } else if (this.chargeExpired()) {
         mc.options.useKey.setPressed(false);
         mc.interactionManager.stopUsingItem(mc.player);
         mc.options.useKey.setPressed(true);
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
         this.chargeTick = mc.player.age;
      } else {
         mc.options.useKey.setPressed(true);
         if (!mc.player.isUsingItem()) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            this.chargeTick = mc.player.age;
         }
      }
   }

   private boolean chargeHoldIntact() {
      return mc.player != null
         && this.chargeHeldSlot >= 0
         && mc.player.getInventory().selectedSlot == this.chargeHeldSlot
         && this.isSpear(mc.player.getMainHandStack());
   }

   private void releaseCharge() {
      if (!this.selfCharging) {
         this.chargeTick = -1;
         this.chargeSlot = -1;
         this.chargeHeldSlot = -1;
         return;
      }
      if (mc.player != null && mc.interactionManager != null) {
         mc.options.useKey.setPressed(false);
         mc.interactionManager.stopUsingItem(mc.player);
         if (this.chargeSlot >= 0 && this.chargeSlot < 9 && this.chargeHoldIntact()) {
            InventoryUtil.switchToSlot(this.chargeSlot);
         }
      }
      this.selfCharging = false;
      this.chargeTick = -1;
      this.chargeSlot = -1;
      this.chargeHeldSlot = -1;
   }

   private int chargeElapsed() {
      if (!this.selfCharging || this.chargeTick < 0 || mc.player == null) return 0;
      if (!mc.player.isUsingItem()) return 0;
      return mc.player.age - this.chargeTick;
   }

   private boolean chargeArmed() {
      int elapsed = this.chargeElapsed();
      return elapsed >= this.requiredChargeTicks() && elapsed <= this.maxChargeTicks();
   }

   private int requiredChargeTicks() {
      return FALLBACK_DELAY_TICKS + this.extraCharge.getValueInt();
   }

   private boolean chargeExpired() {
      return this.selfCharging && this.chargeElapsed() > this.maxChargeTicks();
   }

   private int maxChargeTicks() {
      return FALLBACK_MAX_TICKS;
   }

   public double requiredSpeed() {
      return FALLBACK_MIN_REL;
   }

   private double minReach() {
      return FALLBACK_MIN_REACH;
   }

   private double maxReach() {
      return FALLBACK_MAX_REACH;
   }

   private Vec3d retreatGoal(Vec3d axis) {
      double distance = Math.max(this.chargeDistance.getValue(), this.maxReach() + 1.0);
      boolean lineUp = this.straightLine.getValue() && this.autoAlign.getValue();
      Vec3d base = lineUp ? target.getPos() : mc.player.getPos();
      Vec3d goal = base.add(axis.multiply(-distance));
      if (!this.flying()) {
         return goal;
      }
      double baseY = lineUp ? target.getPos().y : mc.player.getPos().y;
      return new Vec3d(goal.x, baseY + this.passHeight(), goal.z);
   }

   private boolean isInFront() {
      Vec3d toTarget = this.horizontalDir(mc.player.getPos(), target.getPos());
      Vec3d facing = this.playerFacingHorizontal();
      return toTarget.lengthSquared() > 1.0E-6 && toTarget.x * facing.x + toTarget.z * facing.z > 0.0;
   }

   private boolean sendStab() {
      if (mc.player == null || mc.getNetworkHandler() == null) return false;
      PlayerActionC2SPacket packet = new PlayerActionC2SPacket(
         PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ORIGIN, Direction.DOWN
      );
      ((SpearStabMarker)packet).inx$markAsStab();
      mc.getNetworkHandler().sendPacket(packet);
      if (SpearFix.INSTANCE != null) {
         SpearFix.INSTANCE.playAttackSound(mc.player.getMainHandStack(), true);
      }
      return true;
   }

   private void doAttack(Entity entity) {
      if (mc.interactionManager == null || entity == null) return;
      int spearSlot = this.findSpearSlot();
      if (spearSlot == -1) return;
      if (!this.isSpear(mc.player.getMainHandStack())) {
         InventoryUtil.switchToSlot(spearSlot);
      }

      if (!this.maceSwap.getValue()) {
         if (this.sendStab()) {
            EntityUtil.swingHand(Hand.MAIN_HAND, SwingSide.All);
         }
         return;
      }

      int oldSlot = mc.player.getInventory().selectedSlot;
      int maceSlot = this.maceInventory.getValue()
         ? InventoryUtil.findItemInventorySlot(Items.MACE)
         : InventoryUtil.findItem(Items.MACE);
      if (maceSlot == -1) {
         if (this.sendStab()) {
            EntityUtil.swingHand(Hand.MAIN_HAND, SwingSide.All);
         }
         return;
      }

      if (this.maceInventory.getValue()) {
         InventoryUtil.inventorySwap(maceSlot, oldSlot);
         mc.interactionManager.attackEntity(mc.player, entity);
         EntityUtil.swingHand(Hand.MAIN_HAND, SwingSide.All);
         InventoryUtil.inventorySwap(maceSlot, oldSlot);
         EntityUtil.syncInventory();
      } else {
         InventoryUtil.switchToSlot(maceSlot);
         mc.interactionManager.attackEntity(mc.player, entity);
         EntityUtil.swingHand(Hand.MAIN_HAND, SwingSide.All);
      }
      if (mc.player.getInventory().selectedSlot != oldSlot) {
         InventoryUtil.switchToSlot(oldSlot);
      }
   }

   private void applyHorizontalVelocity(Vec3d goal, double speed) {
      Vec3d pos = mc.player.getPos();
      Vec3d delta = goal.subtract(pos);
      double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
      double motionY = mc.player.getVelocity().y;
      if (this.aimAxisMove() && horizontal >= 0.01) {
         double radians = Math.toRadians(this.aimYaw);
         double dirX = -Math.sin(radians);
         double dirZ = Math.cos(radians);
         double sign = delta.x * dirX + delta.z * dirZ >= 0.0 ? 1.0 : -1.0;
         if (this.flying()) {
            double dy = goal.y - pos.y;
            motionY = Math.abs(dy) > 0.25 ? Math.clamp(dy, -this.climbSpeed.getValue(), this.climbSpeed.getValue()) : 0.0;
         }
         mc.player.setVelocity(dirX * speed * sign, motionY, dirZ * speed * sign);
      } else {
         if (this.flying()) {
            double dy = goal.y - pos.y;
            motionY = Math.abs(dy) > 0.25 ? Math.clamp(dy, -this.climbSpeed.getValue(), this.climbSpeed.getValue()) : 0.0;
         }
         if (horizontal < 0.01) {
            if (this.flying()) {
               mc.player.setVelocity(0.0, motionY, 0.0);
            }
         } else {
            double dirX = delta.x / horizontal;
            double dirZ = delta.z / horizontal;
            float steerYaw = this.avoidYaw(yawOf(new Vec3d(dirX, 0.0, dirZ)));
            double radians = Math.toRadians(steerYaw);
            dirX = -Math.sin(radians);
            dirZ = Math.cos(radians);
            mc.player.setVelocity(dirX * speed, motionY, dirZ * speed);
         }
      }
   }

   private boolean applyAimedVelocity(Entity entity, double speed) {
      if (entity == null || mc.player == null) return false;
      Vec3d delta = this.getAttackVec(entity).subtract(mc.player.getEyePos());
      if (delta.lengthSquared() < 1.0E-6) return false;
      Vec3d direction = delta.normalize();
      double required = this.requiredSpeed() / 20.0 * this.speedMargin.getValue();
      double targetSpeed = Math.max(speed, required);
      Vec3d horizontal = new Vec3d(direction.x, 0.0, direction.z);
      if (horizontal.lengthSquared() > 1.0E-6) {
         float yaw = yawOf(horizontal);
         float steerYaw = this.avoidYaw(yaw);
         if (steerYaw != yaw) {
            double radians = Math.toRadians(steerYaw);
            double length = Math.sqrt(horizontal.lengthSquared());
            direction = new Vec3d(-Math.sin(radians) * length, direction.y, Math.cos(radians) * length).normalize();
         }
      }
      Vec3d velocity = direction.multiply(targetSpeed);
      mc.player.setVelocity(velocity.x, velocity.y, velocity.z);
      return true;
   }

   private boolean flying() {
      if (mc.player == null || mc.player.isOnGround()) return false;
      if (this.elytraControl) return true;
      ElytraFly elytraFly = ElytraFly.INSTANCE;
      return this.elytra.getValue() && elytraFly != null && elytraFly.isOn() && elytraFly.isFallFlying();
   }

   private double passHeight() {
      return this.flying() ? this.diveHeight.getValue() : 0.0;
   }

   private double yGap(Entity entity) {
      return entity != null && mc.player != null ? this.getAttackVec(entity).y - mc.player.getEyeY() : 0.0;
   }

   private Vec3d horizontalDir(Vec3d from, Vec3d to) {
      Vec3d delta = to.subtract(from);
      double length = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
      return length < 0.01 ? Vec3d.ZERO : new Vec3d(delta.x / length, 0.0, delta.z / length);
   }

   private boolean isInAimRange(Entity entity) {
      return entity != null && mc.player != null && this.eyeDist(entity) <= Math.max(this.range.getValue(), this.maxReach());
   }

   private double eyeDist(Entity entity) {
      if (entity == null || mc.player == null) return Double.MAX_VALUE;
      Vec3d eye = mc.player.getEyePos();
      Box box = entity.getBoundingBox();
      double dx = Math.max(0.0, Math.max(box.minX - eye.x, eye.x - box.maxX));
      double dy = Math.max(0.0, Math.max(box.minY - eye.y, eye.y - box.maxY));
      double dz = Math.max(0.0, Math.max(box.minZ - eye.z, eye.z - box.maxZ));
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   private double hDist(Vec3d a, Vec3d b) {
      double dx = a.x - b.x;
      double dz = a.z - b.z;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private void aimAt(Vec3d vector) {
      if (vector == null || mc.player == null) return;
      float[] rotation = RotationManager.getRotation(vector);
      this.aimYaw = rotation[0];
      this.aimYawSet = true;
      this.aimTargetVec = vector;
      if (this.rotateMode.getValue() == RotateMode.Client) {
         mc.player.setYaw(rotation[0]);
         mc.player.setPitch(rotation[1]);
      }
   }

   private boolean aimAxisMove() {
      return this.rotate.getValue() && this.aimTarget.getValue() && this.aimYawSet;
   }

   private boolean isAimedAt(Entity entity) {
      if (entity == null || mc.player == null) return false;
      if (this.rotateMode.getValue() != RotateMode.Silent) return true;
      float[] desired = RotationManager.getRotation(this.getAttackVec(entity));
      return Math.abs(MathHelper.wrapDegrees(desired[0] - Vermillion.ROTATION.rotationYaw)) <= AIM_TOLERANCE
         && Math.abs(desired[1] - Vermillion.ROTATION.rotationPitch) <= AIM_TOLERANCE;
   }

   private Vec3d playerFacingHorizontal() {
      double radians = Math.toRadians(
         this.rotateMode.getValue() != RotateMode.Silent && mc.player != null
            ? mc.player.getYaw()
            : Vermillion.ROTATION.rotationYaw
      );
      return new Vec3d(-Math.sin(radians), 0.0, Math.cos(radians)).normalize();
   }

   private Entity findTarget(double range) {
      Comparator<Entity> comparator = this.targetFilter.getValue() == TargetMode.HEALTH
         ? Comparator.comparingDouble(e -> e instanceof LivingEntity living ? living.getHealth() + living.getAbsorptionAmount() : Double.MAX_VALUE)
         : Comparator.comparingDouble(e -> mc.player.squaredDistanceTo(e.getPos()));
      Entity best = null;
      double maxDistSq = range * range;
      for (Entity entity : mc.world.getEntities()) {
         if (this.isEnemy(entity)
            && mc.player.squaredDistanceTo(entity.getPos()) <= maxDistSq
            && (this.flying() && this.alignSpeed.getValue() || Math.abs(this.yGap(entity)) <= this.maxYGap.getValue())
            && (best == null || comparator.compare(entity, best) < 0)) {
            best = entity;
         }
      }
      return best;
   }

   private boolean isEnemy(Entity entity) {
      if (entity == null || entity == mc.player) return false;
      if (!(entity instanceof LivingEntity living)) return false;
      if (!living.isAlive() || living.isSpectator()) return false;
      if (living instanceof PlayerEntity player) {
         return Vermillion.FRIEND == null || !Vermillion.FRIEND.isFriend(player);
      }
      return !this.playersOnly.getValue();
   }

   private boolean isTargetValid(Entity entity) {
      return entity != null && this.isEnemy(entity);
   }

   private boolean canAttack(Entity entity) {
      if (entity == null) return false;
      if (this.eyeDist(entity) > Math.min(this.range.getValue(), this.maxReach())) return false;
      if (entity instanceof LivingEntity living && living.hurtTime > this.hurtTime.getValueInt()) return false;
      return this.whileEating.getValue() || !this.isUsingForeignItem();
   }

   private boolean isUsingForeignItem() {
      return mc.player != null && mc.player.isUsingItem() && !this.selfCharging;
   }

   private boolean cooldownReady() {
      return true;
   }

   private Vec3d getAttackVec(Entity entity) {
      Box box = entity.getBoundingBox();
      Vec3d eye = mc.player.getEyePos();
      return new Vec3d(
         Math.clamp(eye.x, box.minX, box.maxX),
         Math.clamp(eye.y, box.minY, box.maxY),
         Math.clamp(eye.z, box.minZ, box.maxZ)
      );
   }

   private boolean hasSpear() {
      return this.findSpearSlot() != -1;
   }

   private int findSpearSlot() {
      if (mc.player == null) return -1;
      for (int slot = 0; slot < 9; slot++) {
         if (this.isSpear(mc.player.getInventory().getStack(slot))) {
            return slot;
         }
      }
      return -1;
   }

   private boolean isSpear(ItemStack stack) {
      if (stack == null || stack.isEmpty()) return false;
      if (SpearFix.INSTANCE != null) {
         try {
            if (SpearFix.INSTANCE.shouldAnimate(stack)) return true;
         } catch (Throwable ignored) {
         }
      }
      String path = Registries.ITEM.getId(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
      if (path.contains("spear")) return true;
      String name = stack.getName().getString().toLowerCase(Locale.ROOT);
      return name.contains("spear") || name.contains("长矛") || name.contains("矛");
   }

   @Override
   public void onRender3D(MatrixStack matrixStack) {
      if (target != null && this.targetEsp.getValue()) {
         Box box = target.getBoundingBox();
         Render3DUtil.drawFill(matrixStack, box, this.espFill.getValue());
         Render3DUtil.drawBox(matrixStack, box, this.espOutline.getValue(), 1.5F);
      }
   }

   private void resetState() {
      this.releaseCharge();
      this.releaseElytraControl();
      this.state = State.IDLE;
      target = null;
      this.moveAwayGoal = null;
      this.returnGoal = null;
      this.chargeAxis = null;
      this.passDirection = null;
      this.shuttleAxis = null;
      this.shuttleGoal = null;
      this.shuttleSide = Side.In;
      this.legStartTick = -1;
      this.crossed = false;
      this.aimTargetVec = null;
      this.aimYawSet = false;
      this.holdForward(false);
      if (mc.player != null && mc.player.input != null) {
         mc.player.setSneaking(mc.player.input.sneaking);
      }
      this.releaseElytraSteering();
   }

   public enum AttackMode {
      Charged,
      Normal
   }

   public enum FlyMode {
      Pass,
      Shuttle
   }

   public enum Page {
      General,
      Movement,
      Rotate,
      Render
   }

   public enum RotateMode {
      Silent,
      Client
   }

   private enum Side {
      In,
      Out
   }

   private enum State {
      IDLE,
      MOVING_AWAY,
      CHARGING,
      ATTACKING,
      RETURNING,
      SHUTTLE
   }

   public enum TargetMode {
      DISTANCE,
      HEALTH
   }
}
