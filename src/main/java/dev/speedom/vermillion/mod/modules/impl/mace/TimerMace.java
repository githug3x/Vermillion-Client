package dev.speedom.vermillion.mod.modules.impl.mace;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.EntityVelocityUpdateEvent;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent.Receive;
import dev.speedom.vermillion.api.events.impl.PacketEvent.Sent;
import dev.speedom.vermillion.api.events.impl.TravelEvent;
import dev.speedom.vermillion.api.events.impl.UpdateRotateEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.math.PredictUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.path.PathUtils;
import dev.speedom.vermillion.api.utils.path.TPUtils;
import dev.speedom.vermillion.api.utils.path.Vec3;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.core.impl.RotationManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.movement.ElytraFly;
import dev.speedom.vermillion.mod.modules.impl.player.InteractTweaks;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import io.netty.buffer.Unpooled;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import net.minecraft.block.Blocks;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class TimerMace extends Module {
   public static TimerMace INSTANCE;
   private final EnumSetting<Mode> mode = this.add(new EnumSetting("Mode", Mode.LagBack));
   private final SliderSetting delay = this.add(new SliderSetting("Delay", 500, 0, 10000));
   private final SliderSetting packetFallHeight = this.add(new SliderSetting("FallHeight", 4.0, 0.5, 5.0, 0.1, () -> this.mode.is(Mode.Packet)));
   private final SliderSetting packetSegments = this.add(new SliderSetting("Segments", 3, 2, 10, () -> this.mode.is(Mode.Packet)));
   private final SliderSetting packetResetDistance = this.add(
      new SliderSetting("ResetDistance", 0.1, 0.05, 0.5, 0.05, () -> this.mode.is(Mode.Packet))
   );
   private final BooleanSetting packetRequireMace = this.add(new BooleanSetting("RequireMace", false, () -> this.mode.is(Mode.Packet)));
   private final BooleanSetting packetCameraLock = this.add(new BooleanSetting("CameraLock", true, () -> this.mode.is(Mode.Packet)));
   private final SliderSetting lagBackRange = this.add(
      new SliderSetting("LagBackRange", 3.5, 0.0, 10.0, 0.1, () -> this.mode.is(Mode.LagBack))
   );
   private final BooleanSetting doubleAttack = this.add(new BooleanSetting("DoubleAttack", false, () -> this.mode.is(Mode.LagBack)));
   private final SliderSetting doubleTime = this.add(new SliderSetting("DoubleTime", 500, 0, 1000, () -> this.mode.is(Mode.LagBack)));
   private final BooleanSetting timerBoost = this.add(new BooleanSetting("TimerBoost", true, () -> this.mode.is(Mode.LagBack)));
   private final SliderSetting firstFallTimer = this.add(
      new SliderSetting("FirstFallTimer", 1.0, 0.1, 10.0, 0.1, () -> this.mode.is(Mode.LagBack) && this.timerBoost.getValue())
   );
   private final SliderSetting normalTimer = this.add(
      new SliderSetting("NormalTimer", 2.5, 0.1, 10.0, 0.1, () -> this.mode.is(Mode.LagBack) && this.timerBoost.getValue())
   );
   private final BooleanSetting recoverFirstTimer = this.add(
      new BooleanSetting("RecoverFirstTimer", false, () -> this.mode.is(Mode.LagBack))
   );
   private final BooleanSetting walkToTarget = this.add(new BooleanSetting("WalkToTarget", false, () -> this.mode.is(Mode.LagBack)));
   private final SliderSetting walkSpeed = this.add(
      new SliderSetting("WalkSpeed", 0.2, 0.05, 0.5, 0.01, () -> this.mode.is(Mode.LagBack) && this.walkToTarget.getValue())
   );
   private final BooleanSetting stopAboveTarget = this.add(
      new BooleanSetting("StopAboveTarget", false, () -> this.mode.is(Mode.LagBack) && this.walkToTarget.getValue())
   );
   private final BooleanSetting elytraChase = this.add(new BooleanSetting("ElytraChase", false));
   private final SliderSetting chaseSpeed = this.add(new SliderSetting("ChaseSpeed", 3.0, 0.5, 10.0, 0.1, () -> this.elytraChase.getValue()));
   private final SliderSetting chaseRange = this.add(new SliderSetting("ChaseRange", 128.0, 10.0, 300.0, 1.0, () -> this.elytraChase.getValue()));
   private final BooleanSetting autoStopFly = this.add(new BooleanSetting("AutoStopFly", false, () -> this.elytraChase.getValue()));
   private final SliderSetting reEnableDelay = this.add(
      new SliderSetting("ReEnableDelay", 500, 0, 5000, () -> this.elytraChase.getValue() && this.autoStopFly.getValue())
   );
   private final Timer reEnableTimer = new Timer();
   private boolean pendingReEnable = false;
   private boolean autoReEnabling = false;
   private final SliderSetting minHeight = this.add(new SliderSetting("MinHeight", 20, 10, 200, () -> this.mode.is(Mode.Firework)));
   private final SliderSetting attackRange = this.add(new SliderSetting("AttackRange", 5, 1, 6, () -> this.mode.is(Mode.Firework)));
   private final SliderSetting fireworkDelay = this.add(new SliderSetting("FireworkDelay", 3000, 5, 10000, () -> this.mode.is(Mode.Firework)));
   private final SliderSetting attackDelay = this.add(new SliderSetting("AttackDelay", 1000, 0, 1000, () -> this.mode.is(Mode.Firework)));
   private final SliderSetting takeOffDelay = this.add(new SliderSetting("TakeOffDelay", 2000, 0, 10000, () -> this.mode.is(Mode.Firework)));
   private final SliderSetting elytraSpeed = this.add(
      new SliderSetting("ElytraSpeed", 0.81011444F, 0.01, 10.0, 0.1, () -> this.mode.is(Mode.Firework))
   );
   private final SliderSetting targetRange = this.add(new SliderSetting("TargetRange", 100, 10, 200, () -> this.mode.is(Mode.Firework)));
   private final SliderSetting flySpeed = this.add(new SliderSetting("FlySpeed", 4.0, 0.0, 10.0, 0.1, () -> this.mode.is(Mode.Fly)));
   private final SliderSetting trackHeight = this.add(
      new SliderSetting("TrackHeight", 20, 0, 100, () -> this.mode.is(Mode.Fly) || this.mode.is(Mode.ElytraBack))
   );
   private final SliderSetting trackRange = this.add(
      new SliderSetting("TrackRange", 5, 0, 10, () -> this.mode.is(Mode.Fly) || this.mode.is(Mode.ElytraBack))
   );
   private final SliderSetting predictTicks = this.add(new SliderSetting("PredictTicks", 3, 0, 10, () -> this.mode.is(Mode.Fly)));
   private final BooleanSetting inventorySwap = this.add(new BooleanSetting("InventorySwap", true));
   private final BooleanSetting disableInteract = this.add(new BooleanSetting("DisableInteract", true));
   private final Timer delayTimer = new Timer();
   private FireworkStage fireworkStage = FireworkStage.PREPARE;
   private final Timer fireworkTimer = new Timer();
   private final Timer attackTimer = new Timer();
   private final Timer takeOffTimer = new Timer();
   private BlockPos startPos = null;
   private PlayerEntity target = null;
   private Vec3d directionVec = null;
   boolean prev;
   float prevPitch;
   float prevYaw;
   private ArrayList<Vec3> path = new ArrayList<>();
   private int pathIndex = 0;
   private boolean elytra = false;
   private boolean chestSwapped = false;
   private int elytraSwapSlot = -1;
   private boolean elytraSwapHotbar = false;
   private WindChargeStage windChargeStage = WindChargeStage.PEARL;
   private final Timer doubleTimer = new Timer();
   private boolean isDoubleAttack;
   private Vec3d lagBackPos;
   private double fallDistance;
   private PlayerEntity lastAttack;
   private boolean firstLagConsumed;
   private boolean timerActive;
   private boolean worldInitialized = false;
   private boolean interactDisabledByMe = false;
   private FlyStage flyStage = FlyStage.TRACK;
   private double packetGroundY;
   private double packetCameraX;
   private double packetCameraY;
   private double packetCameraZ;

   public TimerMace() {
      super("TimerMace", "高速拉回锤：刷 fallDistance 打满额重锤加伤。", Category.Mace);
      this.setChinese("高速拉回锤");
      INSTANCE = this;
      Vermillion.EVENT_BUS.subscribe(new ChaseReEnableTick());
   }

   @Override
   public String getInfo() {
      switch (this.mode.getValue()) {
         case WindChargePearl:
            return this.windChargeStage.name();
         case Firework:
            return this.fireworkStage.name();
         case LagBack:
            return String.valueOf((int)this.fallDistance);
         case Fly:
            return this.flyStage.name();
         case Packet:
            return this.packetFallHeight.getValueInt() + "x" + this.packetSegments.getValueInt();
         case ElytraBack:
         case TP:
         default:
            return null;
      }
   }

   @EventListener
   private void onRotate(UpdateRotateEvent event) {
      if (this.directionVec != null) {
         float[] rotation = RotationManager.getRotation(this.directionVec);
         event.setYaw(rotation[0]);
         event.setPitch(rotation[1]);
      }
   }

   @EventListener
   private void onTravel(TravelEvent event) {
      if (event.isPre()) {
         if (this.directionVec != null) {
            float[] rotation = RotationManager.getRotation(this.directionVec);
            this.prev = true;
            this.prevPitch = mc.player.getPitch();
            this.prevYaw = mc.player.getYaw();
            mc.player.setYaw(rotation[0]);
            mc.player.setPitch(rotation[1]);
         }
      } else if (this.prev) {
         this.prev = false;
         mc.player.setYaw(this.prevYaw);
         mc.player.setPitch(this.prevPitch);
      }
   }

   @EventListener
   private void onMove(MoveEvent event) {
      if (this.isDoubleAttack) {
         event.setY(0.0);
      }

      if (this.mode.is(Mode.LagBack)
         && this.walkToTarget.getValue()
         && !mc.player.isFallFlying()
         && mc.player.getVelocity().y < 0.0) {
         PlayerEntity enemy = CombatUtil.getClosestEnemy(128.0);
         if (enemy != null) {
            double dx = enemy.getX() - mc.player.getX();
            double dz = enemy.getZ() - mc.player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (this.stopAboveTarget.getValue() && dist < 3.0) {
               return;
            }
            Vec3d dir = new Vec3d(dx, 0.0, dz).normalize();
            event.setX(dir.x * this.walkSpeed.getValue());
            event.setZ(dir.z * this.walkSpeed.getValue());
         }
      }
   }

   @EventListener
   private void onChaseTravel(TravelEvent event) {
      if (!event.isPre() || nullCheck() || !this.elytraChase.getValue()) return;
      ElytraFly elytraFly = ElytraFly.INSTANCE;
      if (elytraFly == null || !elytraFly.isOn() || !elytraFly.isFallFlying()) return;
      if (this.mode.is(Mode.Fly) || this.mode.is(Mode.Firework)) return;

      PlayerEntity enemy = CombatUtil.getClosestEnemy(this.chaseRange.getValue());
      if (enemy == null) return;
      double dx = enemy.getX() - mc.player.getX();
      double dz = enemy.getZ() - mc.player.getZ();
      double dist = Math.sqrt(dx * dx + dz * dz);
      if (dist < 1.0E-4) return;

      if (this.autoStopFly.getValue() && dist < 3.0) {
         elytraFly.disable();
         this.disable();
         this.reEnableTimer.reset();
         this.pendingReEnable = true;
      } else {
         double speed = this.chaseSpeed.getValue();
         Vec3d velocity = mc.player.getVelocity();
         mc.player.setVelocity(dx / dist * speed, velocity.y, dz / dist * speed);
         event.cancel();
         mc.player.move(MovementType.SELF, mc.player.getVelocity());
      }
   }

   @EventListener
   private void onFly(MoveEvent event) {
      if (!this.mode.is(Mode.Fly)) return;
      this.target = CombatUtil.getClosestEnemy(128.0);
      Vec3d goal;
      if (this.target == null) {
         this.flyStage = FlyStage.BYPASS;
         BlockPos highPos = mc.player.getBlockPos();
         while (mc.world.getBlockState(highPos).getBlock() != Blocks.AIR && highPos.getY() > mc.world.getBottomY()) {
            highPos = highPos.down();
         }
         goal = new Vec3d(mc.player.getX(), highPos.getY() + 0.5, mc.player.getZ());
      } else {
         Vec3d predict = PredictUtil.getPos(this.target, this.predictTicks.getValueInt());
         double dx = Math.abs(this.target.getX() - mc.player.getX());
         double dz = Math.abs(this.target.getZ() - mc.player.getZ());
         switch (this.flyStage) {
            case TRACK:
               goal = predict.add(0.0, this.trackHeight.getValue(), 0.0);
               if (dx < this.trackRange.getValue()
                  && dz < this.trackRange.getValue()
                  && mc.player.getY() - this.target.getY() >= this.trackHeight.getValue()) {
                  this.flyStage = FlyStage.ATTACK;
               }
               break;
            case ATTACK:
               goal = predict.add(0.0, -3.0, 0.0);
               if (dx > this.trackRange.getValue()
                  || dz > this.trackRange.getValue()
                  || mc.player.getY() - predict.y < 1.5) {
                  this.flyStage = FlyStage.TRACK;
               }
               break;
            default:
               this.flyStage = FlyStage.TRACK;
               goal = predict.add(0.0, this.trackHeight.getValue(), 0.0);
         }
      }

      Vec3d motion = goal.subtract(mc.player.getPos()).normalize().multiply(this.flySpeed.getValue());
      event.setX(motion.x);
      event.setY(motion.y);
      event.setZ(motion.z);
   }

   @Override
   public void onRender3D(MatrixStack matrixStack) {
      if (this.path != null && this.path.size() >= 2) {
         Iterator<Vec3> iterator = this.path.iterator();
         Vec3 node = iterator.next();
         while (iterator.hasNext()) {
            Vec3 next = iterator.next();
            Render3DUtil.drawLine(node.mc(), next.mc(), Color.RED);
            node = next;
         }
      }
   }

   @Override
   public void onEnable() {
      if (this.disableInteract.getValue() && InteractTweaks.INSTANCE != null && InteractTweaks.INSTANCE.isOn()) {
         InteractTweaks.INSTANCE.disable();
         this.interactDisabledByMe = true;
      }

      this.windChargeStage = WindChargeStage.PEARL;
      this.fireworkStage = FireworkStage.PREPARE;
      this.flyStage = FlyStage.BYPASS;
      this.worldInitialized = false;
      if (!nullCheck()) {
         this.initWorldState();
      }
      this.fallDistance = 0.0;
      this.isDoubleAttack = false;
      this.directionVec = null;
      this.target = null;
      this.path.clear();
      this.pathIndex = 0;
      this.elytra = false;
      this.firstLagConsumed = false;
      this.timerActive = false;
      if (!nullCheck() && this.mode.is(Mode.LagBack)) {
         if (!this.autoReEnabling) {
            this.doLagBack();
         }
         this.firstLagConsumed = false;
      }
   }

   private void initWorldState() {
      if (mc.player == null || mc.world == null) return;
      if (this.worldInitialized) return;
      this.worldInitialized = true;
      this.packetGroundY = this.findPacketGroundY();
      this.packetCameraX = mc.player.getX();
      this.packetCameraY = mc.player.getEyeY();
      this.packetCameraZ = mc.player.getZ();
      this.lagBackPos = mc.player.getPos();
   }

   @Override
   public void onDisable() {
      if (this.interactDisabledByMe && InteractTweaks.INSTANCE != null && !InteractTweaks.INSTANCE.isOn()) {
         InteractTweaks.INSTANCE.enable();
         this.interactDisabledByMe = false;
      }

      if (this.chestSwapped) {
         this.swapChestplate();
      } else {
         this.elytra = false;
      }
      this.directionVec = null;
      this.target = null;
      this.isDoubleAttack = false;
      this.path.clear();
      this.pathIndex = 0;
      this.resetTimer();
      this.firstLagConsumed = false;
      this.worldInitialized = false;
   }

   @EventListener
   private void onTick(ClientTickEvent event) {
      if (event.isPost()) return;
      if (nullCheck()) {
         this.resetTimer();
         return;
      }
      this.initWorldState();
      if (!this.mode.is(Mode.LagBack)) {
         this.resetTimer();
      }
      if (!this.mode.is(Mode.Firework)) {
         if (this.chestSwapped) {
            this.swapChestplate();
         }
         if (this.directionVec != null) {
            this.directionVec = null;
         }
         if (!this.path.isEmpty()) {
            this.path.clear();
            this.pathIndex = 0;
         }
         this.fireworkStage = FireworkStage.PREPARE;
      }
      if (!this.mode.is(Mode.WindChargePearl)) {
         this.windChargeStage = WindChargeStage.PEARL;
      }
      switch (this.mode.getValue()) {
         case WindChargePearl:
            this.doWindChargeMode();
            break;
         case Firework:
            this.doFireworkMode();
            break;
         case LagBack:
            this.doLagBackMode();
            break;
         case ElytraBack:
            this.doElytraBackMode();
            break;
         case TP:
            this.doTpMode();
            break;
         default:
            break;
      }
   }

   @EventListener
   private void onPacketModeTick(ClientTickEvent event) {
      if (this.mode.is(Mode.Packet) && !nullCheck() && event.isPre()) {
         this.initWorldState();
         if (!this.packetRequireMace.getValue() || mc.player.getMainHandStack().getItem() == Items.MACE) {
            if (mc.player.getY() <= this.packetGroundY + this.packetResetDistance.getValue()) {
               this.teleportPacketUpInSegments();
               Vec3d velocity = mc.player.getVelocity();
               mc.player.setVelocity(velocity.x, 0.0, velocity.z);
            }
         }
      }
   }

   @EventListener
   private void onAttack(Sent event) {
      if (!nullCheck()
         && event.getPacket() instanceof PlayerInteractEntityC2SPacket packet
         && getInteractType(packet) == InteractType.ATTACK
         && getEntity(packet) instanceof PlayerEntity player) {
         this.lastAttack = player;
      }
   }

   public static Entity getEntity(PlayerInteractEntityC2SPacket packet) {
      PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
      packet.write(buf);
      int entityId = buf.readVarInt();
      return mc.world == null ? null : mc.world.getEntityById(entityId);
   }

   public static InteractType getInteractType(PlayerInteractEntityC2SPacket packet) {
      PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
      packet.write(buf);
      buf.readVarInt();
      return buf.readEnumConstant(InteractType.class);
   }

   public enum InteractType {
      INTERACT, ATTACK, INTERACT_AT
   }

   @EventListener
   private void onHurt(Receive event) {
      if (!nullCheck()
         && this.lastAttack != null
         && event.getPacket() instanceof EntityStatusS2CPacket packet
         && packet.getStatus() == 4
         && packet.getEntity(mc.world) == this.lastAttack) {
         this.lastAttack = null;
         if (this.mode.is(Mode.LagBack)) {
            this.doLagBack();
         }
      }
   }

   private void doTpMode() {
      PlayerEntity enemy = CombatUtil.getClosestEnemy(10000.0);
      if (enemy != null && mc.player.getY() >= enemy.getY() + 1.5) {
         if (this.delayTimer.passedMs(this.delay.getValue())) {
            this.delayTimer.reset();
            Vec3d newPos = enemy.getPos();
            TPUtils.newTeleport(newPos);
            Vec3d velocity = mc.player.getVelocity();
            mc.player.setVelocity(velocity.x, 0.0, velocity.z);
            mc.player.setPosition(newPos.x, newPos.y, newPos.z);
         }
      }
   }

   private void teleportPacketUpInSegments() {
      double x = mc.player.getX();
      double startY = mc.player.getY();
      double z = mc.player.getZ();
      double segmentHeight = this.packetFallHeight.getValue();
      int segmentCount = this.packetSegments.getValueInt();
      double targetY = startY + segmentHeight * segmentCount;
      for (int step = 1; step <= segmentCount; step++) {
         double packetY = startY + segmentHeight * step;
         mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, packetY, z, false));
      }
      mc.player.setPosition(x, targetY, z);
   }

   private double findPacketGroundY() {
      BlockPos pos = mc.player.getBlockPos();
      int worldBottom = mc.world.getBottomY();
      while (pos.getY() > worldBottom) {
         BlockPos below = pos.down();
         if (mc.world.getBlockState(below).getBlock() != Blocks.AIR) {
            return below.getY() + 1.0;
         }
         pos = below;
      }
      return mc.player.getY();
   }

   public boolean shouldLockPacketCamera() {
      return this.isOn()
         && this.mode.is(Mode.Packet)
         && this.packetCameraLock.getValue()
         && !nullCheck()
         && mc.options.getPerspective().isFirstPerson();
   }

   public double getPacketCameraY() {
      return this.packetCameraY;
   }

   public double getPacketCameraX() {
      return this.packetCameraX;
   }

   public double getPacketCameraZ() {
      return this.packetCameraZ;
   }

   public boolean canPacketAttackFromLockedCamera(Entity target) {
      if (mc.player.getMainHandStack().getItem() != Items.MACE) return true;
      return mc.player.getVelocity().y < 0.0
         && mc.player.fallDistance > 1.5F
         && mc.player.squaredDistanceTo(target) < 36.0;
   }

   public void updatePacketGround() {
      this.packetGroundY = this.findPacketGroundY();
   }

   private void doElytraBackMode() {
      PlayerEntity enemy = CombatUtil.getClosestEnemy(10000.0);
      if (enemy == null) return;
      if (Math.abs(enemy.getX() - mc.player.getX()) > this.trackRange.getValue()
         || Math.abs(enemy.getZ() - mc.player.getZ()) > this.trackRange.getValue()) {
         return;
      }
      if (mc.player.getY() - enemy.getY() < this.trackHeight.getValue()) {
         return;
      }
      if (!this.delayTimer.passedMs(this.delay.getValue())) {
         return;
      }

      this.delayTimer.reset();
      Vec3d to = new Vec3d(mc.player.getX(), enemy.getY() + 3.5, mc.player.getZ());
      Vec3d velocity = mc.player.getVelocity();
      mc.player.setVelocity(velocity.x, -0.2, velocity.z);
      if (mc.player.fallDistance > 0.3F && !mc.player.isFallFlying()) {
         mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
         mc.player.startFallFlying();
      }
      TPUtils.newTeleport(to);
      mc.player.setPosition(to.x, to.y, to.z);
   }

   private void doLagBackMode() {
      this.handleLagBackTimer();
      BlockPos bottom = mc.player.getBlockPos();
      while (mc.world.isAir(bottom) && bottom.getY() > -64) {
         bottom = bottom.down();
      }
      this.fallDistance = this.lagBackPos.y - bottom.getY() - 0.5;
      if (ElytraFly.INSTANCE != null && ElytraFly.INSTANCE.isOn() || this.fallDistance < this.lagBackRange.getValue()) {
         this.isDoubleAttack = false;
         this.lagBackPos = mc.player.getPos();
      } else if (mc.player.getY() - bottom.getY() - 0.5 > this.lagBackRange.getValue()) {
         this.isDoubleAttack = false;
         this.doubleTimer.reset();
      } else if (this.doubleAttack.getValue() && !this.doubleTimer.passedMs(this.doubleTime.getValue())) {
         this.isDoubleAttack = true;
      } else {
         this.doLagBack();
      }
   }

   @EventListener
   private void onEntityVelocityUpdate(EntityVelocityUpdateEvent event) {
      if (this.mode.is(Mode.LagBack) && event.getEntity() == mc.player && event.getY() > 0.0) {
         if (this.recoverFirstTimer.getValue() && this.fallDistance < this.lagBackRange.getValue()) {
            this.firstLagConsumed = false;
            return;
         }
         this.doLagBack();
      }
   }

   private void doLagBack() {
      if (mc.player == null || mc.getNetworkHandler() == null) return;
      mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), 10000.0, mc.player.getZ(), false));
      this.firstLagConsumed = true;
   }

   private void handleLagBackTimer() {
      if (this.timerBoost.getValue()
         && (ElytraFly.INSTANCE == null || !ElytraFly.INSTANCE.isOn())
         && !mc.player.isFallFlying()) {
         Vermillion.TIMER.set(this.getTimerValue());
         this.timerActive = true;
      } else {
         this.resetTimer();
      }
   }

   private void resetTimer() {
      if (this.timerActive) {
         Vermillion.TIMER.reset();
         this.timerActive = false;
      }
   }

   private float getTimerValue() {
      return !this.firstLagConsumed ? this.firstFallTimer.getValueFloat() : this.normalTimer.getValueFloat();
   }

   private void doWindChargeMode() {
      if (this.delayTimer.passedMs(this.delay.getValue())) {
         this.delayTimer.reset();
         switch (this.windChargeStage) {
            case PEARL:
               this.doPearl();
               break;
            case WINDBRUST:
               this.doWindCharge(Direction.UP);
               break;
            case STOP:
               this.disable();
         }
      }
   }

   public void doPearl() {
      int pearl = this.inventorySwap.getValue()
         ? InventoryUtil.findItemInventorySlot(Items.ENDER_PEARL)
         : InventoryUtil.findItem(Items.ENDER_PEARL);
      if (pearl == -1) {
         this.sendMessage("§cNo pearls");
         this.disable();
         return;
      }

      float yaw = Vermillion.ROTATION.getLastYaw();
      Vermillion.ROTATION.snapAt(yaw, -90.0F);
      int select = mc.player.getInventory().selectedSlot;
      if (this.inventorySwap.getValue()) {
         InventoryUtil.inventorySwap(pearl, select);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, Vermillion.ROTATION.getLastYaw(), -90.0F));
         InventoryUtil.inventorySwap(pearl, select);
         EntityUtil.syncInventory();
      } else {
         InventoryUtil.switchToSlot(pearl);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, Vermillion.ROTATION.getLastYaw(), -90.0F));
         InventoryUtil.switchToSlot(select);
      }
      this.windChargeStage = WindChargeStage.WINDBRUST;
   }

   public void doWindCharge(Direction direction) {
      int windCharge = this.inventorySwap.getValue()
         ? InventoryUtil.findItemInventorySlot(Items.WIND_CHARGE)
         : InventoryUtil.findItem(Items.WIND_CHARGE);
      if (windCharge == -1) {
         this.sendMessage("§cNo wind charges");
         this.disable();
         return;
      }

      float pitch;
      if (direction == Direction.UP) {
         pitch = -90.0F;
      } else if (direction == Direction.DOWN) {
         pitch = 90.0F;
      } else {
         pitch = 0.0F;
      }

      float yaw = Vermillion.ROTATION.getLastYaw();
      Vermillion.ROTATION.snapAt(yaw, pitch);
      int select = mc.player.getInventory().selectedSlot;
      if (this.inventorySwap.getValue()) {
         InventoryUtil.inventorySwap(windCharge, select);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, Vermillion.ROTATION.getLastYaw(), pitch));
         InventoryUtil.inventorySwap(windCharge, select);
         EntityUtil.syncInventory();
      } else {
         InventoryUtil.switchToSlot(windCharge);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, Vermillion.ROTATION.getLastYaw(), pitch));
         InventoryUtil.switchToSlot(select);
      }
      this.windChargeStage = WindChargeStage.STOP;
   }

   private void doFireworkMode() {
      switch (this.fireworkStage) {
         case PREPARE:
            this.doPrepare();
            break;
         case TAKEOFF:
            this.doTakeoff();
            break;
         case TRACKING:
            this.doTracking();
            break;
         case ATTACK:
            this.doAttack();
            break;
         default:
            break;
      }
   }

   private void doPrepare() {
      int maceSlot = InventoryUtil.findItem(Items.MACE);
      if (maceSlot == -1) {
         this.sendMessage("§cNo Mace");
         this.disable();
         return;
      }
      int firework = InventoryUtil.findItem(Items.FIREWORK_ROCKET);
      if (firework == -1) {
         this.sendMessage("§cNo Firework Rockets");
         this.disable();
         return;
      }
      if (!this.hasElytraAvailable()) {
         this.sendMessage("§cNo Elytra");
         this.disable();
         return;
      }
      this.startPos = mc.player.getBlockPos();
      this.fireworkStage = FireworkStage.TAKEOFF;
      this.takeOffTimer.reset();
   }

   private boolean hasElytraAvailable() {
      if (mc.player.getEquippedStack(EquipmentSlot.CHEST).getItem() == Items.ELYTRA) return true;
      return this.findElytraSlot() != -1;
   }

   private int findElytraSlot() {
      for (int i = 0; i < 36; i++) {
         if (mc.player.getInventory().getStack(i).getItem() == Items.ELYTRA) {
            return i;
         }
      }
      return -1;
   }

   private void doTakeoff() {
      this.swapElytra();
      if (mc.player.isFallFlying() && this.takeOffTimer.passedMs(this.takeOffDelay.getValue())) {
         if (mc.player.getY() >= this.startPos.getY() + this.minHeight.getValue()) {
            this.fireworkStage = FireworkStage.TRACKING;
            this.directionVec = null;
         } else {
            this.directionVec = new Vec3d(mc.player.getX(), mc.player.getY() + 100.0, mc.player.getZ());
            if (this.fireworkTimer.passedMs(this.fireworkDelay.getValue())) {
               this.useFirework();
               this.fireworkTimer.reset();
            }
         }
      } else {
         this.directionVec = null;
         this.startFallFlying();
      }
   }

   private void doTracking() {
      if (this.target == null || this.target.isRemoved() || !this.target.isAlive()) {
         this.target = CombatUtil.getClosestEnemy(this.targetRange.getValue());
         if (this.target == null) return;
      }

      double distance = mc.player.distanceTo(this.target);
      if (distance <= this.attackRange.getValue()) {
         this.attackTimer.reset();
         this.fireworkStage = FireworkStage.ATTACK;
         return;
      }

      if (this.path.isEmpty() || this.pathIndex >= this.path.size()) {
         this.path = this.calculatePathToTarget();
         this.pathIndex = 0;
      }
      if (!this.path.isEmpty()) {
         Vec3 targetPos = this.path.get(Math.min(this.pathIndex, this.path.size() - 1));
         double distToPoint = mc.player.getPos().squaredDistanceTo(targetPos.mc());
         if (distToPoint < 2.0) {
            this.pathIndex++;
            if (this.pathIndex >= this.path.size()) {
               this.path = this.calculatePathToTarget();
               this.pathIndex = 0;
            }
         }
         if (!this.path.isEmpty()) {
            targetPos = this.path.get(Math.min(this.pathIndex, this.path.size() - 1));
            this.directionVec = targetPos.mc();
         }
         if (mc.player.isFallFlying() && this.fireworkTimer.passedMs(this.fireworkDelay.getValue())) {
            this.useFirework();
            this.fireworkTimer.reset();
         }
      }
      if (!mc.player.isFallFlying()) {
         this.startFallFlying();
      }
   }

   private void doAttack() {
      this.swapChestplate();
      if (this.attackTimer.passedMs(this.attackDelay.getValue())) {
         int maceSlot = InventoryUtil.findItem(Items.MACE);
         if (maceSlot != -1) {
            InventoryUtil.switchToSlot(maceSlot);
            if (this.target != null && this.target.isAlive()) {
               this.directionVec = this.target.getPos();
               mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(this.target, mc.player.isSneaking()));
               mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(this.target, mc.player.isSneaking()));
               mc.player.swingHand(Hand.MAIN_HAND);
            }
         }
         this.fireworkStage = FireworkStage.PREPARE;
         this.target = null;
         this.path.clear();
         this.pathIndex = 0;
      }
   }

   private void swapElytra() {
      this.elytra = true;
      if (mc.player == null || mc.interactionManager == null || mc.currentScreen != null) return;
      if (this.chestSwapped) return;
      if (mc.player.getEquippedStack(EquipmentSlot.CHEST).getItem() == Items.ELYTRA) return;

      int slot = this.findElytraSlot();
      if (slot == -1) return;
      int syncId = mc.player.currentScreenHandler.syncId;
      if (slot < 9) {
         mc.interactionManager.clickSlot(syncId, 6, slot, SlotActionType.SWAP, mc.player);
         this.elytraSwapSlot = slot;
         this.elytraSwapHotbar = true;
      } else {
         mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.PICKUP, mc.player);
         mc.interactionManager.clickSlot(syncId, slot, 0, SlotActionType.PICKUP, mc.player);
         mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.PICKUP, mc.player);
         this.elytraSwapSlot = slot;
         this.elytraSwapHotbar = false;
      }
      this.chestSwapped = true;
      EntityUtil.syncInventory();
   }

   private void swapChestplate() {
      this.elytra = false;
      if (!this.chestSwapped) return;
      if (mc.player != null && mc.interactionManager != null && mc.currentScreen == null) {
         int syncId = mc.player.currentScreenHandler.syncId;
         if (this.elytraSwapHotbar) {
            mc.interactionManager.clickSlot(syncId, 6, this.elytraSwapSlot, SlotActionType.SWAP, mc.player);
         } else {
            mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(syncId, this.elytraSwapSlot, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.PICKUP, mc.player);
         }
         EntityUtil.syncInventory();
         this.chestSwapped = false;
         this.elytraSwapSlot = -1;
         this.elytraSwapHotbar = false;
      }
   }

   public boolean shouldElytra() {
      return this.isOn() && this.elytra;
   }

   private void startFallFlying() {
      if (mc.player.fallDistance > 0.3F) {
         mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
         mc.player.startFallFlying();
      }
   }

   private void useFirework() {
      int firework = InventoryUtil.findItem(Items.FIREWORK_ROCKET);
      if (firework != -1) {
         int oldSlot = mc.player.getInventory().selectedSlot;
         InventoryUtil.switchToSlot(firework);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, mc.player.getYaw(), mc.player.getPitch()));
         InventoryUtil.switchToSlot(oldSlot);
      }
   }

   private ArrayList<Vec3> calculatePathToTarget() {
      if (this.target == null) {
         return new ArrayList<>();
      }
      Vec3 start = new Vec3(mc.player.getX(), mc.player.getY(), mc.player.getZ());
      Vec3 end = new Vec3(this.target.getX(), this.target.getY(), this.target.getZ());
      return PathUtils.computePath(start, end);
   }

   private class ChaseReEnableTick {
      @EventListener
      private void onTick(ClientTickEvent event) {
         if (!event.isPost() && TimerMace.this.pendingReEnable) {
            if (!TimerMace.this.getBindSetting().isPressed()) {
               TimerMace.this.pendingReEnable = false;
               if (TimerMace.this.isOn()) {
                  TimerMace.this.disable();
               }
            } else if (TimerMace.this.reEnableTimer.passedMs(TimerMace.this.reEnableDelay.getValue())) {
               TimerMace.this.pendingReEnable = false;
               TimerMace.this.autoReEnabling = true;
               TimerMace.this.enable();
               TimerMace.this.autoReEnabling = false;
            }
         }
      }
   }

   private enum FireworkStage {
      PREPARE,
      TAKEOFF,
      TRACKING,
      ATTACK
   }

   private enum FlyStage {
      TRACK,
      ATTACK,
      BYPASS
   }

   private enum Mode {
      WindChargePearl,
      Firework,
      LagBack,
      ElytraBack,
      TP,
      Fly,
      Packet
   }

   private enum WindChargeStage {
      PEARL,
      WINDBRUST,
      STOP
   }
}
