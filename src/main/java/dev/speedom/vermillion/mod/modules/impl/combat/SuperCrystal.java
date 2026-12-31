package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.EntitySpawnedEvent;
import dev.speedom.vermillion.api.events.impl.Render3DEvent;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.entity.PlayerEntityPredict;
import dev.speedom.vermillion.api.utils.math.AnimateUtil;
import dev.speedom.vermillion.api.utils.math.ExplosionUtil;
import dev.speedom.vermillion.api.utils.math.MathUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.ColorUtil;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.ClientSetting;
import dev.speedom.vermillion.mod.modules.settings.enums.SwingSide;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class SuperCrystal extends Module {
    public static SuperCrystal INSTANCE;
    private final SliderSetting cps = this.add(new SliderSetting("CPS", 16, 1, 32).setSuffix("cps"));
    private final SliderSetting placeRange = this.add(new SliderSetting("PlaceRange", 5.0, 0.0, 6.0, 0.01).setSuffix("m"));
    private final SliderSetting breakRange = this.add(new SliderSetting("BreakRange", 4.0, 0.0, 6.0, 0.01).setSuffix("m"));
    // 上限收敛到 10：历史配置中设为 12~36 会导致无目标满足伤害条件、模块完全不攻击
    private final SliderSetting minDamage = this.add(new SliderSetting("MinDamage", 4.0, 0.0, 20.0, 0.1).setSuffix("dmg"));
    private final SliderSetting maxSelfDamage = this.add(new SliderSetting("MaxSelfDmg", 10.0, 0.0, 36.0, 0.1).setSuffix("dmg"));
    private final EnumSetting<SwapMode> autoSwap = this.add(new EnumSetting<SwapMode>("AutoSwap", SwapMode.None));
    private final BooleanSetting fastLayer = this.add(new BooleanSetting("FastLayer", true).setParent());
    private final BooleanSetting render = this.add(new BooleanSetting("Render", true));
    private final BooleanSetting eatingPause = this.add(new BooleanSetting("EatingPause", false));
    private final EnumSetting<Page> page = this.add(new EnumSetting<Page>("Page", Page.Combat));
    private final SliderSetting reserve = this.add(new SliderSetting("Reserve", 2.0, 0.0, 10.0, 0.1).setSuffix("hp"));
    private final SliderSetting targetRange = this.add(new SliderSetting("TargetRange", 12.0, 0.0, 20.0, 0.1).setSuffix("m"));
    private final BooleanSetting mobs = this.add(new BooleanSetting("Mobs", true));
    private final SliderSetting wallRange = this.add(new SliderSetting("WallRange", 6.0, 0.0, 6.0, 0.01).setSuffix("m"));
    private final BooleanSetting strongLoop = this.add(new BooleanSetting("StrongLoop", true));
    private final BooleanSetting instantBreak = this.add(new BooleanSetting("InstantBreak", true));
    private final SliderSetting attackFactor = this.add(new SliderSetting("AttackFactor", 1.0, 1.0, 8.0, 1.0).setSuffix("x"));
    private final SliderSetting placeRate = this.add(new SliderSetting("PlaceRate", 1.0, 1.0, 10.0, 1.0).setSuffix("t"));
    private final BooleanSetting onlyBestDamage = this.add(new BooleanSetting("OnlyBestDmg", false));
    private final BooleanSetting silentSwap = this.add(new BooleanSetting("SilentSwap", false));
    private final BooleanSetting remove = this.add(new BooleanSetting("Remove", false));
    private final SliderSetting updateDelay = this.add(new SliderSetting("UpdateDelay", 30, 0, 200).setSuffix("ms"));
    private final BooleanSetting rotations = this.add(new BooleanSetting("Rotations", false));
    private final BooleanSetting predict = this.add(new BooleanSetting("Predict", true).setParent());
    private final SliderSetting predictTicks = this.add(new SliderSetting("PredictTicks", 4, 0, 20).setSuffix("ticks"));
    private final SliderSetting maxMotionY = this.add(new SliderSetting("MaxMotionY", 0.34, 0.0, 2.0, 0.01).setSuffix("b/t"));
    private final BooleanSetting usingPause = this.add(new BooleanSetting("UsingPause", true));
    private final BooleanSetting guiPause = this.add(new BooleanSetting("GuiPause", true));
    private final BooleanSetting shrink = this.add(new BooleanSetting("Shrink", true));
    private final ColorSetting fill = this.add(new ColorSetting("Fill", new Color(255, 255, 255, 100)).injectBoolean(true));
    private final ColorSetting box = this.add(new ColorSetting("Box", new Color(255, 255, 255, 255)).injectBoolean(true));
    private final SliderSetting lineWidth = this.add(new SliderSetting("LineWidth", 1.5, 0.01, 3.0, 0.01));
    private final SliderSetting sliderSpeed = this.add(new SliderSetting("SliderSpeed", 0.2, 0.01, 1.0, 0.01));
    private final SliderSetting startFade = this.add(new SliderSetting("StartFade", 0.3, 0.0, 2.0, 0.01).setSuffix("s"));
    private final SliderSetting fadeSpeed = this.add(new SliderSetting("FadeSpeed", 0.2, 0.01, 1.0, 0.01));
    private final BooleanSetting damageText = this.add(new BooleanSetting("DamageText", true));
    private final ColorSetting textColor = this.add(new ColorSetting("TextColor", new Color(255, 255, 255, 255)));
    private static Constructor<?> ATTACK_CTOR;
    private static Object ATTACK_TYPE;
    private static Field ATTACK_ID_FIELD;
    private static boolean ATTACK_REFLECT_READY;
    private static Field INTERACTION_MANAGER_FIELD;
    private static Method SYNC_SELECTED_SLOT_METHOD;
    private final Timer updateTimer;
    private final Timer placeTimer;
    private final Timer breakTimer;
    private final Timer renderTimer;
    private final Timer rotationTimer;
    private int placeTickCount;
    private final DecimalFormat damageFormat;
    private Vec3d rotationTarget;
    private BlockPos bestPlacePos;
    private EndCrystalEntity bestBreakCrystal;
    private EndCrystalEntity targetCrystal;
    private LivingEntity bestTarget;
    private float bestPlaceDamage;
    private float bestBreakDamage;
    private float targetDamage;
    private Vec3d renderTargetPos;
    private Vec3d renderPos;
    private double renderScale;

    public SuperCrystal() {
        super("SuperCrystal", Module.Category.Combat);
        this.page.setHidden();
        this.updateTimer = new Timer();
        this.placeTimer = new Timer();
        this.breakTimer = new Timer();
        this.renderTimer = new Timer();
        this.rotationTimer = new Timer();
        this.placeTickCount = 0;
        this.damageFormat = new DecimalFormat("0.0");
        this.setChinese("光速水晶");
        INSTANCE = this;
        Vermillion.EVENT_BUS.subscribe(new FastRender());
    }

    @Override
    public String getInfo() {
        if (this.bestTarget != null && this.targetDamage > 0.0f) {
            return this.damageFormat.format(this.targetDamage);
        }
        return null;
    }

    @Override
    public void onEnable() {
        this.resetState();
    }

    @Override
    public void onDisable() {
        this.resetState();
    }

    private void resetState() {
        this.bestPlacePos = null;
        this.bestBreakCrystal = null;
        this.targetCrystal = null;
        this.bestTarget = null;
        this.bestPlaceDamage = 0.0f;
        this.bestBreakDamage = 0.0f;
        this.targetDamage = 0.0f;
        this.rotationTarget = null;
        this.renderTargetPos = null;
        this.renderPos = null;
        this.renderScale = 0.0;
    }

    private long crystalPeriod() {
        int v = this.cps.getValueInt();
        if (v < 1) {
            v = 1;
        }
        return (long) (1000.0 / (double) v);
    }

    @EventListener
    public void onRotate(RotationEvent event) {
        if (this.rotationTimer.passedMs(300.0)) {
            this.rotationTarget = null;
        }
        if (this.rotationTarget != null) {
            event.setTarget(this.rotationTarget, 1.0f, 100.0f);
        }
    }

    private void setRotationTarget(Vec3d vec) {
        if (!this.rotations.getValue() || vec == null) {
            return;
        }
        this.rotationTarget = vec;
        this.rotationTimer.reset();
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck()) {
            return;
        }
        if (event.isPost()) {
            return;
        }
        ++this.placeTickCount;
        if (this.shouldPause()) {
            this.placePosReset();
            return;
        }
        long period = this.crystalPeriod();
        if (this.updateTimer.passedMs(this.updateDelay.getValueInt())) {
            this.updateTimer.reset();
            this.findBestTargets();
            this.targetCrystal = this.bestBreakCrystal;
            this.targetDamage = Math.max(this.bestPlaceDamage, this.bestBreakDamage);
        }
        this.processTargets(period);
    }

    private void placePosReset() {
        this.bestPlacePos = null;
        this.bestBreakCrystal = null;
        this.targetCrystal = null;
        this.bestTarget = null;
        this.rotationTarget = null;
    }

    private void processTargets(long period) {
        BlockPos pos;
        if (this.targetCrystal != null) {
            this.breakCrystal(this.targetCrystal, period);
        }
        if ((pos = this.bestPlacePos) == null) {
            return;
        }
        if (this.hasCrystalAt(pos)) {
            this.breakNearestCrystal(pos);
            return;
        }
        if (this.placeRate.getValueInt() > 1 && this.placeTickCount % this.placeRate.getValueInt() != 0) {
            return;
        }
        if (this.onlyBestDamage.getValue() && this.bestBreakDamage > 0.0f && this.bestPlaceDamage < this.bestBreakDamage) {
            return;
        }
        if (this.rotations.getValue()) {
            this.setRotationTarget(this.getPlaceRotationVec(pos));
        }
        this.placeCrystal(pos, period, false);
    }

    private void findBestTargets() {
        Vec3d attackVec;
        this.bestBreakCrystal = null;
        this.bestBreakDamage = 0.0f;
        this.bestPlacePos = null;
        this.bestPlaceDamage = 0.0f;
        this.bestTarget = null;
        ArrayList<LivingEntity> enemies = new ArrayList<>(CombatUtil.getEnemies(this.targetRange.getValueFloat()));
        if (this.mobs.getValue()) {
            for (Entity entity : Vermillion.THREAD.getEntities()) {
                if (!(entity instanceof Monster) || !(entity instanceof LivingEntity mob)
                        || entity instanceof PlayerEntity || !mob.isAlive()) {
                    continue;
                }
                if (mc.player.distanceTo(mob) > this.targetRange.getValue()) continue;
                enemies.add(mob);
            }
        }
        if (enemies.isEmpty()) {
            return;
        }
        int predictTicks = this.predict.getValue() ? this.predictTicks.getValueInt() : 0;
        ArrayList<Target> predicted = new ArrayList<>();
        for (LivingEntity enemy : enemies) {
            if (enemy instanceof PlayerEntity player) {
                predicted.add(new Target(player, new PlayerEntityPredict(player, this.maxMotionY.getValue(), predictTicks, 5, false, false, false, true).predict));
            } else {
                predicted.add(new Target(enemy, enemy));
            }
        }
        PlayerEntityPredict selfPredict = new PlayerEntityPredict(mc.player, this.maxMotionY.getValue(), 0, 5, false, false, false, true);
        Target self = new Target(selfPredict.player, selfPredict.predict);
        float hpPool = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            float selfDamage;
            double dist;
            EndCrystalEntity crystal;
            if (!(entity instanceof EndCrystalEntity) || !(crystal = (EndCrystalEntity) entity).isAlive() || (attackVec = this.getVisiblePoint(crystal.getPos())) == null || (dist = mc.player.getEyePos().distanceTo(attackVec)) > this.breakRange.getValue() || !mc.player.canSee(crystal) && dist > this.wallRange.getValue() || (double) (selfDamage = this.getCrystalDamageFromVec(crystal.getPos(), self)) > this.maxSelfDamage.getValue() || this.reserve.getValue() > 0.0 && (double) selfDamage > (double) hpPool - this.reserve.getValue()) continue;
            for (Target target : predicted) {
                float damage = this.getCrystalDamageFromVec(crystal.getPos(), target);
                if (!(damage > this.bestBreakDamage) || (double) damage < this.minDamage.getValue()) continue;
                this.bestBreakDamage = damage;
                this.bestBreakCrystal = crystal;
                this.bestTarget = target.entity;
            }
        }
        float range = this.placeRange.getValueFloat() + 1.5f;
        for (BlockPos pos : BlockUtil.getSphere(range)) {
            float selfDamage;
            attackVec = this.getVisiblePoint(pos.toCenterPos());
            if (attackVec == null || !this.isWithinReach(pos.down(), this.placeRange.getValue()) || !this.isMoving(pos) || (double) (selfDamage = this.getCrystalDamage(pos, self)) > this.maxSelfDamage.getValue() || this.reserve.getValue() > 0.0 && (double) selfDamage > (double) hpPool - this.reserve.getValue()) continue;
            for (Target target : predicted) {
                float damage = this.getCrystalDamage(pos, target);
                if (!(damage > this.bestPlaceDamage) || (double) damage < this.minDamage.getValue()) continue;
                this.bestPlaceDamage = damage;
                this.bestPlacePos = pos;
                this.bestTarget = target.entity;
            }
        }
    }

    private void breakCrystal(EndCrystalEntity crystal, long period) {
        if (crystal == null || !crystal.isAlive()) {
            return;
        }
        if (!this.breakTimer.passedMs(period)) {
            return;
        }
        if (!this.canBreakCrystal(crystal)) {
            return;
        }
        if (this.rotations.getValue()) {
            Vec3d attackVec = this.getVisiblePoint(crystal.getPos());
            this.setRotationTarget(attackVec != null ? attackVec : crystal.getPos());
        }
        this.attackCrystal(crystal);
    }

    private boolean breakNearestCrystal(BlockPos pos) {
        if (!this.breakTimer.passedMs(this.crystalPeriod())) {
            return false;
        }
        ArrayList<BlockPos> positions = new ArrayList<BlockPos>();
        positions.add(pos);
        positions.add(pos.up());
        for (int x = -1; x <= 1; ++x) {
            for (int z = -1; z <= 1; ++z) {
                if (x == 0 && z == 0) continue;
                BlockPos offset = pos.add(x, 0, z);
                positions.add(offset);
                positions.add(offset.up());
            }
        }
        ArrayList<EndCrystalEntity> crystals = new ArrayList<EndCrystalEntity>();
        for (BlockPos checkPos : positions) {
            for (EndCrystalEntity crystal : BlockUtil.getEndCrystals(new Box(checkPos))) {
                if (!crystal.isAlive() || crystals.contains(crystal)) continue;
                crystals.add(crystal);
            }
        }
        if (crystals.isEmpty()) {
            return false;
        }
        EndCrystalEntity closest = null;
        double closestDist = Double.MAX_VALUE;
        for (EndCrystalEntity crystal : crystals) {
            double dist;
            Vec3d attackVec = this.getVisiblePoint(crystal.getPos());
            if (attackVec == null || (dist = mc.player.getEyePos().distanceTo(attackVec)) > this.breakRange.getValue() || !mc.player.canSee(crystal) && dist > this.wallRange.getValue() || !(dist < closestDist)) continue;
            closestDist = dist;
            closest = crystal;
        }
        if (closest != null) {
            if (this.rotations.getValue()) {
                Vec3d attackVec = this.getVisiblePoint(closest.getPos());
                this.setRotationTarget(attackVec != null ? attackVec : closest.getPos());
            }
            this.attackCrystal(closest);
            return true;
        }
        return false;
    }

    private void attackCrystal(EndCrystalEntity crystal) {
        if (crystal == null || !crystal.isAlive()) {
            return;
        }
        PlayerInteractEntityC2SPacket attack = PlayerInteractEntityC2SPacket.attack(crystal, mc.player.isSneaking());
        mc.getNetworkHandler().sendPacket(attack);
        this.sendAttackFactor(attack);
        mc.player.swingHand(Hand.MAIN_HAND);
        mc.player.resetLastAttackedTicks();
        if (this.remove.getValue()) {
            mc.world.removeEntity(crystal.getId(), Entity.RemovalReason.KILLED);
        }
        this.breakTimer.reset();
        if (this.strongLoop.getValue() && this.bestPlacePos != null && !this.hasCrystalAt(this.bestPlacePos)) {
            this.placeCrystal(this.bestPlacePos, 0L, true);
        }
    }

    private void sendAttackFactor(PlayerInteractEntityC2SPacket base) {
        int factor;
        int n = factor = this.fastLayer.getValue() ? this.attackFactor.getValueInt() : 1;
        if (factor <= 1) {
            return;
        }
        try {
            ensureAttackReflection();
            if (!ATTACK_REFLECT_READY) {
                return;
            }
            int entityId = ATTACK_ID_FIELD.getInt(base);
            boolean sneaking = base.isPlayerSneaking();
            for (int i = 1; i < factor; ++i) {
                mc.getNetworkHandler().sendPacket((Packet<?>) ATTACK_CTOR.newInstance(entityId + i, sneaking, ATTACK_TYPE));
            }
        } catch (Throwable throwable) {
            // ignore
        }
    }

    private static synchronized void ensureAttackReflection() {
        if (ATTACK_REFLECT_READY) {
            return;
        }
        try {
            Class<?> typeHandler = Class.forName("net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket$InteractTypeHandler");
            ATTACK_CTOR = PlayerInteractEntityC2SPacket.class.getDeclaredConstructor(Integer.TYPE, Boolean.TYPE, typeHandler);
            ATTACK_CTOR.setAccessible(true);
            Field attackField = PlayerInteractEntityC2SPacket.class.getDeclaredField("ATTACK");
            attackField.setAccessible(true);
            ATTACK_TYPE = attackField.get(null);
            ATTACK_ID_FIELD = PlayerInteractEntityC2SPacket.class.getDeclaredField("entityId");
            ATTACK_ID_FIELD.setAccessible(true);
            ATTACK_REFLECT_READY = true;
        } catch (Throwable t) {
            ATTACK_REFLECT_READY = false;
        }
    }

    @EventListener
    private void onEntitySpawn(EntitySpawnedEvent event) {
        if (nullCheck()) {
            return;
        }
        if (this.shouldPause()) {
            return;
        }
        if (!this.fastLayer.getValue() || !this.instantBreak.getValue()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof EndCrystalEntity)) {
            return;
        }
        EndCrystalEntity crystal = (EndCrystalEntity) entity;
        BlockPos pos = this.bestPlacePos;
        if (pos == null) {
            return;
        }
        if (this.blockBoxContains(pos, crystal.getPos())) {
            this.attackCrystal(crystal);
        }
    }

    private void placeCrystal(BlockPos pos, long period, boolean force) {
        Hand hand;
        BlockPos obsPos;
        Direction facing;
        if (!force && !this.placeTimer.passedMs(period)) {
            return;
        }
        if (this.hasCrystalAt(pos)) {
            return;
        }
        if (!this.isMoving(pos)) {
            return;
        }
        if (!this.isWithinReach(pos.down(), this.placeRange.getValue())) {
            return;
        }
        boolean mainHandCrystal = mc.player.getMainHandStack().getItem() == Items.END_CRYSTAL;
        boolean offHandCrystal = mc.player.getOffHandStack().getItem() == Items.END_CRYSTAL;
        int crystalSlot = -1;
        if (!mainHandCrystal && !offHandCrystal) {
            if (this.autoSwap.getValue() == SwapMode.None) {
                return;
            }
            crystalSlot = this.findCrystalSlot();
            if (crystalSlot == -1) {
                return;
            }
        }
        int oldSlot = mc.player.getInventory().selectedSlot;
        if (crystalSlot != -1) {
            this.swapToSlot(crystalSlot);
        }
        if ((facing = BlockUtil.getClickSide(obsPos = pos.down())) == null) {
            facing = Direction.DOWN;
        }
        hand = offHandCrystal ? Hand.OFF_HAND : Hand.MAIN_HAND;
        if (crystalSlot != -1) {
            hand = Hand.MAIN_HAND;
        }
        BlockUtil.clickBlock(obsPos, facing, false, hand, SwingSide.All);
        if (crystalSlot != -1) {
            SwapMode mode = this.autoSwap.getValue();
            if (mode == SwapMode.Silent) {
                InventoryUtil.switchToSlot(oldSlot);
            } else if (mode == SwapMode.Inventory) {
                InventoryUtil.inventorySwap(crystalSlot, mc.player.getInventory().selectedSlot);
                EntityUtil.syncInventory();
            }
        }
        this.placeTimer.reset();
    }

    private int findCrystalSlot() {
        SwapMode mode = this.autoSwap.getValue();
        if (mode == SwapMode.Silent || mode == SwapMode.Normal) {
            return InventoryUtil.findItem(Items.END_CRYSTAL);
        }
        if (mode == SwapMode.Inventory) {
            return InventoryUtil.findItemInventorySlot(Items.END_CRYSTAL);
        }
        return -1;
    }

    private void swapToSlot(int slot) {
        if (this.fastLayer.getValue() && this.silentSwap.getValue()) {
            this.silentSelectSlot(slot);
            return;
        }
        SwapMode mode = this.autoSwap.getValue();
        if (mode == SwapMode.Silent || mode == SwapMode.Normal) {
            InventoryUtil.switchToSlot(slot);
        } else if (mode == SwapMode.Inventory) {
            InventoryUtil.inventorySwap(slot, mc.player.getInventory().selectedSlot);
        }
    }

    private void silentSelectSlot(int slot) {
        if (slot < 0 || slot > 8) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getNetworkHandler() == null) {
            return;
        }
        int previous = client.player.getInventory().selectedSlot;
        if (previous == slot) {
            return;
        }
        try {
            if (INTERACTION_MANAGER_FIELD == null) {
                INTERACTION_MANAGER_FIELD = MinecraftClient.class.getDeclaredField("interactionManager");
                INTERACTION_MANAGER_FIELD.setAccessible(true);
            }
            ClientPlayerInteractionManager interactionManager = (ClientPlayerInteractionManager) INTERACTION_MANAGER_FIELD.get(client);
            client.player.getInventory().selectedSlot = slot;
            if (SYNC_SELECTED_SLOT_METHOD == null) {
                SYNC_SELECTED_SLOT_METHOD = ClientPlayerInteractionManager.class.getDeclaredMethod("syncSelectedSlot", new Class[0]);
                SYNC_SELECTED_SLOT_METHOD.setAccessible(true);
            }
            SYNC_SELECTED_SLOT_METHOD.invoke(interactionManager, new Object[0]);
        } catch (Throwable t) {
            client.player.getInventory().selectedSlot = previous;
        }
    }

    private boolean shouldPause() {
        if (this.usingPause.getValue() && mc.player.isUsingItem()) {
            return true;
        }
        if (this.eatingPause.getValue() && this.isEating()) {
            return true;
        }
        if (this.usingPause.getValue() && mc.options.useKey.isPressed()) {
            Item mainHand = mc.player.getMainHandStack().getItem();
            Item offHand = mc.player.getOffHandStack().getItem();
            if (this.isUsablePauseItem(mainHand) || this.isUsablePauseItem(offHand)) {
                return true;
            }
        }
        if (this.guiPause.getValue() && mc.currentScreen instanceof HandledScreen) {
            return true;
        }
        return false;
    }

    private boolean isEating() {
        return mc.player.isUsingItem() && mc.player.getActiveItem().getItem().getComponents().contains(DataComponentTypes.FOOD);
    }

    private boolean isUsablePauseItem(Item item) {
        return item == Items.TOTEM_OF_UNDYING || item == Items.ENCHANTED_GOLDEN_APPLE || item == Items.GOLDEN_APPLE || item == Items.CHORUS_FRUIT || item == Items.BOW || item == Items.POTION || item == Items.SHIELD || item == Items.EXPERIENCE_BOTTLE;
    }

    private float getCrystalDamage(BlockPos pos, Target target) {
        Vec3d vec = new Vec3d((double) pos.getX() + 0.5, (double) pos.getY(), (double) pos.getZ() + 0.5);
        return ExplosionUtil.calculateDamage(vec, target.entity, target.predict, 6.0f);
    }

    private float getCrystalDamageFromVec(Vec3d vec, Target target) {
        return ExplosionUtil.calculateDamage(vec, target.entity, target.predict, 6.0f);
    }

    /** 目标缓存：玩家使用预测实体，敌对生物直接使用自身。 */
    private record Target(LivingEntity entity, LivingEntity predict) {
    }

    private Vec3d getVisiblePoint(Vec3d vec) {
        return MathUtil.getPointToBoxFromBottom(mc.player.getEyePos(), vec, this.breakRange.getValue(), 2.0, 0.1);
    }

    public boolean isMoving(BlockPos pos) {
        BlockPos down = pos.down();
        if (BlockUtil.getBlock(down) != Blocks.NETHERRACK && BlockUtil.getBlock(down) != Blocks.OBSIDIAN) {
            return false;
        }
        if (BlockUtil.getClickSideStrict(down) == null) {
            return false;
        }
        if (!mc.world.isAir(pos) && BlockUtil.getBlock(pos) != Blocks.FIRE) {
            return false;
        }
        if (ClientSetting.INSTANCE.lowVersion.getValue() && !mc.world.isAir(pos.up())) {
            return false;
        }
        if (!this.isBlockClear(pos)) {
            return false;
        }
        return this.isBlockClear(pos.up());
    }

    private boolean isBlockClear(BlockPos pos) {
        Box box = new Box(pos);
        for (Entity entity : BlockUtil.getEntities(box)) {
            if (!entity.isAlive() || entity instanceof ItemEntity || entity instanceof EndCrystalEntity) continue;
            return false;
        }
        return true;
    }

    private boolean isWithinReach(BlockPos pos, double range) {
        Direction side = BlockUtil.getClickSideStrict(pos);
        if (side == null) {
            return false;
        }
        Vec3d sideOffset = new Vec3d((double) side.getOffsetX() * 0.5, (double) side.getOffsetY() * 0.5, (double) side.getOffsetZ() * 0.5);
        return pos.toCenterPos().add(sideOffset).distanceTo(mc.player.getEyePos()) <= range;
    }

    private boolean canBreakCrystal(EndCrystalEntity crystal) {
        Vec3d attackVec = this.getVisiblePoint(crystal.getPos());
        if (attackVec == null) {
            return false;
        }
        double dist = mc.player.getEyePos().distanceTo(attackVec);
        if (dist > this.breakRange.getValue()) {
            return false;
        }
        if (!mc.player.canSee(crystal)) {
            return dist <= this.wallRange.getValue();
        }
        return true;
    }

    private boolean hasCrystalAt(BlockPos pos) {
        Box box = new Box((double) pos.getX(), (double) pos.getY(), (double) pos.getZ(), (double) (pos.getX() + 1), (double) (pos.getY() + 2), (double) (pos.getZ() + 1));
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            EndCrystalEntity crystal;
            if (!(entity instanceof EndCrystalEntity) || !(crystal = (EndCrystalEntity) entity).isAlive() || !crystal.getBoundingBox().intersects(box)) continue;
            return true;
        }
        return false;
    }

    private boolean blockBoxContains(BlockPos pos, Vec3d vec) {
        Box box = new Box((double) pos.getX(), (double) pos.getY(), (double) pos.getZ(), (double) (pos.getX() + 1), (double) (pos.getY() + 2), (double) (pos.getZ() + 1));
        return box.contains(vec);
    }

    private Vec3d getPlaceRotationVec(BlockPos pos) {
        BlockPos obsPos = pos.down();
        Direction side = BlockUtil.getClickSide(obsPos);
        if (side == null) {
            return obsPos.toCenterPos().add(0.0, 0.5, 0.0);
        }
        return obsPos.toCenterPos().add((double) side.getOffsetX() * 0.5, (double) side.getOffsetY() * 0.5, (double) side.getOffsetZ() * 0.5);
    }

    public BlockPos getPlacePos() {
        return this.bestPlacePos;
    }

    public float getRenderDamage() {
        return this.targetDamage;
    }

    public enum SwapMode {
        None,
        Normal,
        Silent,
        Inventory
    }

    public enum Page {
        Combat,
        Misc,
        Render
    }

    private class FastRender {
        private FastRender() {
        }

        @EventListener
        public void onRender3D(Render3DEvent event) {
            Color color;
            int alpha;
            boolean active;
            if (SuperCrystal.this.nullCheck()) {
                return;
            }
            MatrixStack matrixStack = event.matrixStack;
            BlockPos blockPos = SuperCrystal.this.bestPlacePos;
            if (blockPos != null) {
                SuperCrystal.this.renderTargetPos = blockPos.down().toCenterPos();
                SuperCrystal.this.renderTimer.reset();
            }
            if (SuperCrystal.this.renderTargetPos == null) {
                return;
            }
            boolean bl = active = !SuperCrystal.this.renderTimer.passedMs((long) (SuperCrystal.this.startFade.getValue() * 1000.0));
            SuperCrystal.this.renderScale = SuperCrystal.this.fadeSpeed.getValue() >= 1.0 ? (active ? 0.5 : 0.0) : AnimateUtil.animate(SuperCrystal.this.renderScale, active ? 0.5 : 0.0, SuperCrystal.this.fadeSpeed.getValue() / 10.0);
            if (SuperCrystal.this.renderScale <= 0.001) {
                SuperCrystal.this.renderPos = null;
                return;
            }
            if (SuperCrystal.this.renderPos != null && SuperCrystal.this.sliderSpeed.getValue() < 1.0) {
                double speed = SuperCrystal.this.sliderSpeed.getValue() / 10.0;
                SuperCrystal.this.renderPos = new Vec3d(AnimateUtil.animate(SuperCrystal.this.renderPos.x, SuperCrystal.this.renderTargetPos.x, speed), AnimateUtil.animate(SuperCrystal.this.renderPos.y, SuperCrystal.this.renderTargetPos.y, speed), AnimateUtil.animate(SuperCrystal.this.renderPos.z, SuperCrystal.this.renderTargetPos.z, speed));
            } else {
                SuperCrystal.this.renderPos = SuperCrystal.this.renderTargetPos;
            }
            if (!SuperCrystal.this.render.getValue()) {
                return;
            }
            Box box = new Box(SuperCrystal.this.renderPos, SuperCrystal.this.renderPos);
            box = SuperCrystal.this.shrink.getValue() ? box.expand(SuperCrystal.this.renderScale) : box.expand(0.5);
            double scale = SuperCrystal.this.renderScale * 2.0;
            if (SuperCrystal.this.fill.booleanValue) {
                alpha = (int) ((double) SuperCrystal.this.fill.getValue().getAlpha() * scale);
                color = ColorUtil.injectAlpha(SuperCrystal.this.fill.getValue(), alpha);
                Render3DUtil.drawFill(matrixStack, box, color);
            }
            if (SuperCrystal.this.box.booleanValue) {
                alpha = (int) ((double) SuperCrystal.this.box.getValue().getAlpha() * scale);
                color = ColorUtil.injectAlpha(SuperCrystal.this.box.getValue(), alpha);
                Render3DUtil.drawBox(matrixStack, box, color, SuperCrystal.this.lineWidth.getValueFloat());
            }
            if (SuperCrystal.this.damageText.getValue() && SuperCrystal.this.targetDamage > 0.0f && active) {
                Render3DUtil.drawText3D(SuperCrystal.this.damageFormat.format(SuperCrystal.this.targetDamage), SuperCrystal.this.renderPos, SuperCrystal.this.textColor.getValue());
            }
        }
    }
}
