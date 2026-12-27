package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.EntitySpawnedEvent;
import dev.speedom.vermillion.api.events.impl.Render3DEvent;
import dev.speedom.vermillion.api.events.impl.UpdateRotateEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.entity.PlayerEntityPredict;
import dev.speedom.vermillion.api.utils.math.AnimateUtil;
import dev.speedom.vermillion.api.utils.math.DamageUtils;
import dev.speedom.vermillion.api.utils.math.ExplosionUtil;
import dev.speedom.vermillion.api.utils.math.MathUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.ColorUtil;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.api.utils.world.BlockPosX;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.AntiCheat;
import dev.speedom.vermillion.mod.modules.impl.client.ClientSetting;
import dev.speedom.vermillion.mod.modules.impl.exploit.Phase;
import dev.speedom.vermillion.mod.modules.impl.player.PacketMine;
import dev.speedom.vermillion.mod.modules.settings.enums.SwingSide;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * 移植自 Forever 的 CrystalHurtPeople：带底座铺设、双落点、绕过角度、预测与渲染的完整水晶战斗模块。
 */
public class CrystalHurtPeople extends Module {
    public static CrystalHurtPeople INSTANCE;

    private final EnumSetting<Page> page = this.add(new EnumSetting<>("Page", Page.Place));
    private final SliderSetting placeDelay = this.add(new SliderSetting("PlaceDelay", 300, 0, 1000, () -> this.page.is(Page.Place)).setSuffix("ms"));
    private final EnumSetting<PlaceMode> placeMode = this.add(new EnumSetting<>("PlaceMode", PlaceMode.Strong, () -> this.page.is(Page.Place)));
    private final EnumSetting<SwapMode> autoSwap = this.add(new EnumSetting<>("AutoSwap", SwapMode.None, () -> this.page.is(Page.Place)));
    private final SliderSetting placeRange = this.add(new SliderSetting("PlaceRange", 5.0, 0.0, 6.0, 0.01, () -> this.page.is(Page.Place)).setSuffix("m"));
    private final SliderSetting minPDamage = this.add(new SliderSetting("MinPDamage", 5.0, 0.0, 36.0, 0.1, () -> this.page.is(Page.Place)).setSuffix("dmg"));
    private final SliderSetting maxSelfDamage = this.add(new SliderSetting("MaxSelfDmg", 12.0, 0.0, 36.0, 0.1, () -> this.page.is(Page.Place)).setSuffix("dmg"));
    private final SliderSetting reserve = this.add(new SliderSetting("Reserve", 2.0, 0.0, 10.0, 0.1, () -> this.page.is(Page.Place)).setSuffix("hp"));
    private final SliderSetting breakDelay = this.add(new SliderSetting("BreakDelay", 300, 0, 1000, () -> this.page.is(Page.Break)).setSuffix("ms"));
    private final EnumSetting<ExplodeMode> explodeMode = this.add(new EnumSetting<>("ExplodeMode", ExplodeMode.Normal, () -> this.page.is(Page.Break)));
    private final SliderSetting breakRange = this.add(new SliderSetting("BreakRange", 4.0, 0.0, 6.0, 0.01, () -> this.page.is(Page.Break)).setSuffix("m"));
    private final BooleanSetting breakRemove = this.add(new BooleanSetting("Remove", false, () -> this.page.is(Page.Break)));
    private final BooleanSetting syncWeb = this.add(new BooleanSetting("SyncWeb", false, () -> this.page.is(Page.Break)));
    private final BooleanSetting basePlace = this.add(new BooleanSetting("BasePlace", true, () -> this.page.is(Page.Base)).setParent());
    private final SliderSetting basePlaceRange = this.add(new SliderSetting("BasePlaceRange", 5.0, 0.0, 6.0, 0.01, () -> this.page.is(Page.Base) && this.basePlace.isOpen()).setSuffix("m"));
    private final SliderSetting baseDelay = this.add(new SliderSetting("BaseDelay", 3000, 0, 10000, () -> this.page.is(Page.Base) && this.basePlace.isOpen()).setSuffix("ms"));
    private final SliderSetting baseMin = this.add(new SliderSetting("BaseMin", 6.0, 0.0, 36.0, 0.1, () -> this.page.is(Page.Base) && this.basePlace.isOpen()).setSuffix("dmg"));
    private final SliderSetting baseMax = this.add(new SliderSetting("BaseMax", 12.0, 0.0, 36.0, 0.1, () -> this.page.is(Page.Base) && this.basePlace.isOpen()).setSuffix("dmg"));
    private final SliderSetting overrideMax = this.add(new SliderSetting("OverrideMax", 8.0, 0.0, 36.0, 0.1, () -> this.page.is(Page.Base) && this.basePlace.isOpen()).setSuffix("dmg"));
    private final BooleanSetting baseBalance = this.add(new BooleanSetting("BaseBalance", true, () -> this.page.is(Page.Base) && this.basePlace.isOpen()));
    private final BooleanSetting onlyBelow = this.add(new BooleanSetting("OnlyBelow", true, () -> this.page.is(Page.Base) && this.basePlace.isOpen()));
    private final BooleanSetting baseInventorySwap = this.add(new BooleanSetting("InventorySwap", true, () -> this.page.is(Page.Base) && this.basePlace.isOpen()));
    private final BooleanSetting detectMining = this.add(new BooleanSetting("DetectMining", true, () -> this.page.is(Page.Base) && this.basePlace.isOpen()));
    private final BooleanSetting rotateOnPlace = this.add(new BooleanSetting("OnPlace", true, () -> this.page.is(Page.Rotation)));
    private final BooleanSetting rotateOnBreak = this.add(new BooleanSetting("OnBreak", true, () -> this.page.is(Page.Rotation)));
    private final EnumSetting<RotationBypass> rotationBypass = this.add(new EnumSetting<>("RotationBypass", RotationBypass.Off, () -> this.page.is(Page.Rotation) && (this.rotateOnPlace.getValue() || this.rotateOnBreak.getValue())));
    private final SliderSetting extraHitboxExpand = this.add(new SliderSetting("HitboxExpand", 0.5, 0.1, 2.0, 0.1, () -> this.page.is(Page.Rotation) && (this.rotateOnPlace.getValue() || this.rotateOnBreak.getValue()) && this.rotationBypass.is(RotationBypass.ExtraHitbox)));
    private final BooleanSetting placeTWall = this.add(new BooleanSetting("PlaceTWall", false, () -> this.page.is(Page.RayTrace)).setParent());
    private final SliderSetting pWallRange = this.add(new SliderSetting("PWallRange", 3.0, 0.0, 6.0, 0.01, () -> this.page.is(Page.RayTrace) && this.placeTWall.isOpen()).setSuffix("m"));
    private final BooleanSetting breakTWall = this.add(new BooleanSetting("BreakTWall", false, () -> this.page.is(Page.RayTrace)).setParent());
    private final SliderSetting bWallRange = this.add(new SliderSetting("BWallRange", 3.0, 0.0, 6.0, 0.01, () -> this.page.is(Page.RayTrace) && this.breakTWall.isOpen()).setSuffix("m"));
    private final BooleanSetting predict = this.add(new BooleanSetting("Predict", true, () -> this.page.is(Page.Prediction)).setParent());
    private final SliderSetting predictTicks = this.add(new SliderSetting("PredictTicks", 4, 0, 20, () -> this.page.is(Page.Prediction) && this.predict.isOpen()).setSuffix("ticks"));
    private final SliderSetting maxMotionXZ = this.add(new SliderSetting("MaxMotionXZ", 0.6, 0.0, 2.0, 0.01, () -> this.page.is(Page.Prediction) && this.predict.isOpen()).setSuffix("b/t"));
    private final SliderSetting maxMotionY = this.add(new SliderSetting("MaxMotionY", 0.34, 0.0, 2.0, 0.01, () -> this.page.is(Page.Prediction) && this.predict.isOpen()).setSuffix("b/t"));
    private final BooleanSetting selfPredict = this.add(new BooleanSetting("SelfPredict", true, () -> this.page.is(Page.Prediction)).setParent());
    private final SliderSetting selfPredictTicks = this.add(new SliderSetting("SelfPredictTicks", 0, 0, 10, () -> this.page.is(Page.Prediction) && this.selfPredict.isOpen()).setSuffix("ticks"));
    private final BooleanSetting usingPause = this.add(new BooleanSetting("UsingPause", true, () -> this.page.is(Page.Misc)));
    private final BooleanSetting guiPause = this.add(new BooleanSetting("GuiPause", true, () -> this.page.is(Page.Misc)));
    private final BooleanSetting phasePause = this.add(new BooleanSetting("PhasePause", true, () -> this.page.is(Page.Misc)));
    private final BooleanSetting pushPause = this.add(new BooleanSetting("PushPause", true, () -> this.page.is(Page.Misc)));
    private final EnumSetting<PlacePosMode> placePosMode = this.add(new EnumSetting<>("PlacePosMode", PlacePosMode.Single, () -> this.page.is(Page.Misc)));
    private final SliderSetting posUpdateDelay = this.add(new SliderSetting("PosUpdateDelay", 50, 0, 5000, () -> this.page.is(Page.Misc)).setSuffix("ms"));
    private final SliderSetting targetRange = this.add(new SliderSetting("TargetRange", 12.0, 0.0, 20.0, 0.1, () -> this.page.is(Page.Misc)).setSuffix("m"));
    private final SliderSetting wallRange = this.add(new SliderSetting("WallRange", 6.0, 0.0, 6.0, 0.01, () -> this.page.is(Page.Misc)).setSuffix("m"));
    private final BooleanSetting balance = this.add(new BooleanSetting("Balance", true, () -> this.page.is(Page.Misc)).setParent());
    private final SliderSetting balanceOffset = this.add(new SliderSetting("BalanceOffset", 0.0, -20.0, 20.0, 0.1, () -> this.page.is(Page.Misc) && this.balance.isOpen()).setSuffix("hp"));
    private final BooleanSetting render = this.add(new BooleanSetting("Render", true, () -> this.page.is(Page.Render)));
    private final BooleanSetting shrink = this.add(new BooleanSetting("Shrink", true, () -> this.page.is(Page.Render) && this.render.getValue()));
    private final ColorSetting fillColor = this.add(new ColorSetting("Fill", new Color(255, 255, 255, 100), () -> this.page.is(Page.Render) && this.render.getValue()).injectBoolean(true));
    private final ColorSetting boxColor = this.add(new ColorSetting("Box", new Color(255, 255, 255, 255), () -> this.page.is(Page.Render) && this.render.getValue()).injectBoolean(true));
    private final SliderSetting lineWidth = this.add(new SliderSetting("LineWidth", 1.5, 0.01, 3.0, 0.01, () -> this.page.is(Page.Render) && this.render.getValue()));
    private final SliderSetting sliderSpeed = this.add(new SliderSetting("SliderSpeed", 0.2, 0.01, 1.0, 0.01, () -> this.page.is(Page.Render) && this.render.getValue()));
    private final SliderSetting startFadeTime = this.add(new SliderSetting("StartFade", 0.3, 0.0, 2.0, 0.01, () -> this.page.is(Page.Render) && this.render.getValue()).setSuffix("s"));
    private final SliderSetting fadeSpeed = this.add(new SliderSetting("FadeSpeed", 0.2, 0.01, 1.0, 0.01, () -> this.page.is(Page.Render) && this.render.getValue()));
    private final BooleanSetting renderText = this.add(new BooleanSetting("DamageText", true, () -> this.page.is(Page.Render) && this.render.getValue()));
    private final ColorSetting textColor = this.add(new ColorSetting("TextColor", new Color(255, 255, 255, 255), () -> this.page.is(Page.Render) && this.render.getValue() && this.renderText.getValue()));
    private final BooleanSetting itemSpoof = this.add(new BooleanSetting("ItemSpoof", false, () -> this.page.is(Page.Render)).setParent());
    private final EnumSetting<SpoofMode> spoofMode = this.add(new EnumSetting<>("SpoofMode", SpoofMode.Crystal, () -> this.page.is(Page.Render) && this.itemSpoof.isOpen()));
    private final BooleanSetting onlyActive = this.add(new BooleanSetting("OnlyActive", false, () -> this.page.is(Page.Render) && this.itemSpoof.isOpen()));

    private boolean firstBase = true;
    private final Timer placeTimer = new Timer();
    private final Timer breakTimer = new Timer();
    private final Timer baseTimer = new Timer();
    private final Timer posLockTimer = new Timer();
    private final Timer noPosTimer = new Timer();
    private final Timer rotationResetTimer = new Timer();
    private final DecimalFormat df = new DecimalFormat("0.0");
    private Vec3d rotationTarget = null;
    private Vec3d placeRotationPoint = null;
    private Vec3d unifiedRotationPoint = null;
    private BlockPos tempPos = null;
    private BlockPos tempBasePos = null;
    public BlockPos crystalPos = null;
    private BlockPos basePos = null;
    private EndCrystalEntity tempBreakCrystal = null;
    private EndCrystalEntity breakCrystal = null;
    private PlayerEntity currentTarget = null;
    private float tempDamage = 0.0f;
    private float lastDamage = 0.0f;
    private float breakDamage = 0.0f;
    private PosCandidate lockedCandidate1 = null;
    private PosCandidate lockedCandidate2 = null;
    private boolean useSecondPos = false;
    private Vec3d placeVec3d = null;
    private Vec3d curVec3d = null;
    private double currentFade = 0.0;

    public CrystalHurtPeople() {
        super("CrystalHurtPeople", Module.Category.Combat);
        this.setChinese("水晶伤害人们");
        INSTANCE = this;
    }

    @Override
    public String getInfo() {
        if (this.currentTarget != null && this.lastDamage > 0.0f) {
            return this.df.format(this.lastDamage);
        }
        return null;
    }

    @Override
    public void onEnable() {
        this.firstBase = true;
        this.resetState();
        this.noPosTimer.reset();
        this.posLockTimer.reset();
        this.placeTimer.reset();
        this.breakTimer.reset();
        this.baseTimer.reset();
        this.rotationResetTimer.reset();
    }

    @Override
    public void onDisable() {
        this.resetState();
        CombatUtil.modifyPos = null;
        CombatUtil.modifyBlockState = null;
    }

    private void resetState() {
        this.tempPos = null;
        this.tempBasePos = null;
        this.crystalPos = null;
        this.basePos = null;
        this.tempBreakCrystal = null;
        this.breakCrystal = null;
        this.currentTarget = null;
        this.tempDamage = 0.0f;
        this.lastDamage = 0.0f;
        this.breakDamage = 0.0f;
        this.lockedCandidate1 = null;
        this.lockedCandidate2 = null;
        this.useSecondPos = false;
        this.placeVec3d = null;
        this.curVec3d = null;
        this.currentFade = 0.0;
        this.rotationTarget = null;
        this.placeRotationPoint = null;
        this.unifiedRotationPoint = null;
    }

    // ------------------------------------------------------------------
    // 旋转
    // ------------------------------------------------------------------

    @EventListener
    public void onRotate(UpdateRotateEvent event) {
        if (this.rotationResetTimer.passedMs(300.0)) {
            this.rotationTarget = null;
        }
        if (this.rotationTarget != null) {
            float[] angles = this.calculateAngles(this.rotationTarget);
            event.setYaw(angles[0]);
            event.setPitch(angles[1]);
        }
    }

    private void setRotationTarget(Vec3d pos) {
        if (pos == null) return;
        this.rotationTarget = pos;
        this.rotationResetTimer.reset();
    }

    private void setPlaceRotation(Vec3d placeVec) {
        if (placeVec == null) return;
        if (this.rotationBypass.is(RotationBypass.Off)) {
            this.setRotationTarget(placeVec);
        } else if (this.rotationBypass.is(RotationBypass.ExtraHitbox)) {
            this.setRotationTarget(placeVec);
            this.placeRotationPoint = placeVec;
        } else if (this.rotationBypass.is(RotationBypass.Point)) {
            this.unifiedRotationPoint = placeVec;
            this.setRotationTarget(placeVec);
        } else {
            this.setRotationTarget(placeVec);
            this.placeRotationPoint = placeVec;
        }
    }

    private void setBreakRotation(Vec3d crystalVec, EndCrystalEntity crystal) {
        if (this.rotationBypass.is(RotationBypass.Off)) {
            this.setRotationTarget(crystalVec);
        } else if (this.rotationBypass.is(RotationBypass.ExtraHitbox)) {
            if (this.placeRotationPoint != null) {
                this.setRotationTarget(this.placeRotationPoint);
            } else {
                this.setRotationTarget(new Vec3d(crystal.getX(), crystal.getY() - this.extraHitboxExpand.getValue(), crystal.getZ()));
            }
        } else if (this.rotationBypass.is(RotationBypass.Point)) {
            if (this.unifiedRotationPoint != null) {
                this.setRotationTarget(this.unifiedRotationPoint);
            } else {
                this.setRotationTarget(new Vec3d(crystal.getX(), crystal.getY(), crystal.getZ()));
            }
        } else {
            if (this.placeRotationPoint != null) {
                this.setRotationTarget(this.placeRotationPoint);
            } else {
                this.setRotationTarget(new Vec3d(crystal.getX(), crystal.getY(), crystal.getZ()));
            }
        }
    }

    private boolean canHitWithExpandedHitbox(EndCrystalEntity crystal, Vec3d lookTarget) {
        if (!this.rotationBypass.is(RotationBypass.ExtraHitbox)) return true;
        Box expandedBox = crystal.getBoundingBox().expand(0.0, this.extraHitboxExpand.getValue(), 0.0)
                .offset(0.0, -this.extraHitboxExpand.getValue(), 0.0);
        Vec3d eyePos = mc.player.getEyePos();
        float[] angles = this.calculateAngles(lookTarget);
        Vec3d lookVec = this.getVectorForRotation(angles[1], angles[0]);
        Vec3d reachVec = eyePos.add(lookVec.multiply(this.breakRange.getValue()));
        return expandedBox.raycast(eyePos, reachVec).isPresent();
    }

    private float[] calculateAngles(Vec3d target) {
        Vec3d eyePos = mc.player.getEyePos();
        double dx = target.x - eyePos.x;
        double dy = target.y - eyePos.y;
        double dz = target.z - eyePos.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, dist)));
        return new float[]{MathHelper.wrapDegrees(yaw), MathHelper.clamp(pitch, -90.0f, 90.0f)};
    }

    private Vec3d getVectorForRotation(float pitch, float yaw) {
        float f = MathHelper.cos(-yaw * ((float) Math.PI / 180) - (float) Math.PI);
        float f1 = MathHelper.sin(-yaw * ((float) Math.PI / 180) - (float) Math.PI);
        float f2 = -MathHelper.cos(-pitch * ((float) Math.PI / 180));
        float f3 = MathHelper.sin(-pitch * ((float) Math.PI / 180));
        return new Vec3d(f1 * f2, f3, f * f2);
    }

    // ------------------------------------------------------------------
    // Tick / 渲染 / 生成
    // ------------------------------------------------------------------

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck() || event.isPost()) return;
        if (this.shouldPause()) {
            this.crystalPos = null;
            this.basePos = null;
            this.breakCrystal = null;
            this.currentTarget = null;
            this.rotationTarget = null;
            this.placeRotationPoint = null;
            this.unifiedRotationPoint = null;
            this.lockedCandidate1 = null;
            this.lockedCandidate2 = null;
            CombatUtil.modifyPos = null;
            CombatUtil.modifyBlockState = null;
            return;
        }
        if (this.posLockTimer.passedMs(this.posUpdateDelay.getValue())) {
            this.posLockTimer.reset();
            this.calcCrystalPos();
            CombatUtil.modifyPos = null;
            CombatUtil.modifyBlockState = null;
            this.lastDamage = this.tempDamage;
            this.breakCrystal = this.tempBreakCrystal;
            this.crystalPos = this.tempPos;
            this.basePos = this.tempBasePos;
        }
        this.placeRotationPoint = null;
        this.unifiedRotationPoint = null;
        this.doInteract();
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;
        if (this.crystalPos != null) {
            this.placeVec3d = this.crystalPos.down().toCenterPos();
            this.noPosTimer.reset();
        }
        if (this.placeVec3d == null) return;
        boolean hasPos = !this.noPosTimer.passed((long) (this.startFadeTime.getValue() * 1000.0));
        this.currentFade = this.fadeSpeed.getValue() >= 1.0
                ? (hasPos ? 0.5 : 0.0)
                : AnimateUtil.animate(this.currentFade, hasPos ? 0.5 : 0.0, this.fadeSpeed.getValue() / 10.0);
        if (this.currentFade <= 0.001) {
            this.curVec3d = null;
            return;
        }
        if (this.curVec3d != null && this.sliderSpeed.getValue() < 1.0) {
            double sp = this.sliderSpeed.getValue() / 10.0;
            this.curVec3d = new Vec3d(
                    AnimateUtil.animate(this.curVec3d.x, this.placeVec3d.x, sp),
                    AnimateUtil.animate(this.curVec3d.y, this.placeVec3d.y, sp),
                    AnimateUtil.animate(this.curVec3d.z, this.placeVec3d.z, sp));
        } else {
            this.curVec3d = this.placeVec3d;
        }
        if (!this.render.getValue()) return;
        Box box = new Box(this.curVec3d, this.curVec3d);
        box = this.shrink.getValue() ? box.expand(this.currentFade) : box.expand(0.5);
        double alphaMultiplier = this.currentFade * 2.0;
        if (this.fillColor.booleanValue) {
            Render3DUtil.drawFill(event.matrixStack, box, ColorUtil.injectAlpha(
                    this.fillColor.getValue(), (int) ((double) this.fillColor.getValue().getAlpha() * alphaMultiplier)));
        }
        if (this.boxColor.booleanValue) {
            Render3DUtil.drawBox(event.matrixStack, box, ColorUtil.injectAlpha(
                    this.boxColor.getValue(), (int) ((double) this.boxColor.getValue().getAlpha() * alphaMultiplier)),
                    this.lineWidth.getValueFloat());
        }
        if (this.renderText.getValue() && this.lastDamage > 0.0f && hasPos) {
            Render3DUtil.drawText3D(this.df.format(this.lastDamage), this.curVec3d, this.textColor.getValue());
        }
    }

    @EventListener
    private void onEntitySpawn(EntitySpawnedEvent event) {
        if (nullCheck() || this.shouldPause()) return;
        if (this.basePos != null) return;
        if (!(event.getEntity() instanceof EndCrystalEntity crystal)) return;
        if (this.explodeMode.getValue() == ExplodeMode.Normal) return;
        BlockPos pos = this.crystalPos;
        if (pos == null) return;
        if (this.isInPlaceBox(pos, crystal.getPos())) {
            this.executeBreak(crystal);
        }
    }

    private boolean shouldPause() {
        if (this.phasePause.getValue() && Phase.INSTANCE != null && Phase.INSTANCE.isOn()) return true;
        if (this.pushPause.getValue() && AutoPush.INSTANCE != null && AutoPush.INSTANCE.isOn()) return true;
        if (this.usingPause.getValue() && mc.player.isUsingItem()) return true;
        if (this.usingPause.getValue() && mc.options.useKey.isPressed()) {
            Item mainItem = mc.player.getMainHandStack().getItem();
            Item offItem = mc.player.getOffHandStack().getItem();
            if (this.isUseableItem(mainItem) || this.isUseableItem(offItem)) return true;
        }
        if (this.guiPause.getValue() && mc.currentScreen instanceof HandledScreen) return true;
        return false;
    }

    private boolean isUseableItem(Item item) {
        return item == Items.TOTEM_OF_UNDYING || item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE
                || item == Items.CHORUS_FRUIT || item == Items.BOW || item == Items.POTION
                || item == Items.SHIELD || item == Items.EXPERIENCE_BOTTLE;
    }

    // ------------------------------------------------------------------
    // 目标与落点计算
    // ------------------------------------------------------------------

    public float calculateDamage(BlockPos pos, PlayerEntity player, PlayerEntity predict) {
        return ExplosionUtil.calculateDamage(new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5),
                player, predict, 6.0f);
    }

    public float calculateDamage(Vec3d pos, PlayerEntity player, PlayerEntity predict) {
        return ExplosionUtil.calculateDamage(pos, player, predict, 6.0f);
    }

    private float calculateBaseDamage(BlockPos pos, PlayerEntity player, PlayerEntity predict) {
        return DamageUtils.overridingExplosionDamage(player, predict,
                new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5), 12.0f,
                pos.down(), Blocks.OBSIDIAN.getDefaultState());
    }

    private void calcCrystalPos() {
        Vec3d attackVec;
        this.tempBreakCrystal = null;
        this.breakDamage = 0.0f;
        this.tempPos = null;
        this.tempDamage = 0.0f;
        this.tempBasePos = null;
        float baseDamage = 0.0f;
        List<PlayerEntity> enemies = CombatUtil.getEnemies(this.targetRange.getValueFloat());
        if (enemies.isEmpty()) {
            this.currentTarget = null;
            return;
        }
        boolean needBasePlace = this.basePlace.getValue() && this.getObsidianSlot() != -1;
        int enemyTicks = this.predict.getValue() ? this.predictTicks.getValueInt() : 0;
        int selfTicks = this.selfPredict.getValue() ? this.selfPredictTicks.getValueInt() : 0;
        ArrayList<PlayerEntityPredict> list = new ArrayList<>();
        for (PlayerEntity enemy : enemies) {
            list.add(new PlayerEntityPredict(enemy, this.maxMotionY.getValue(), enemyTicks, 5, false, false, false, true));
        }
        PlayerEntityPredict self = new PlayerEntityPredict(mc.player, this.maxMotionY.getValue(), selfTicks, 5, false, false, false, true);
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            float selfDamage;
            EndCrystalEntity crystal;
            if (!(entity instanceof EndCrystalEntity) || !(crystal = (EndCrystalEntity) entity).isAlive()
                    || (attackVec = this.getAttackVec(crystal.getPos())) == null
                    || !mc.player.canSee(crystal) && mc.player.getEyePos().distanceTo(attackVec) > this.wallRange.getValue()
                    || (double) (selfDamage = this.calculateDamage(new BlockPosX(crystal.getX() - 0.5, crystal.getY() - 1.0, crystal.getZ() - 0.5), self.player, self.predict)) > this.maxSelfDamage.getValue()
                    || this.reserve.getValue() > 0.0 && selfDamage > mc.player.getHealth() + mc.player.getAbsorptionAmount() - this.reserve.getValueFloat()) {
                continue;
            }
            for (PlayerEntityPredict pap : list) {
                float damage = this.calculateDamage(new BlockPosX(crystal.getX() - 0.5, crystal.getY() - 1.0, crystal.getZ() - 0.5), pap.player, pap.predict);
                if (!(damage > this.breakDamage) || !((double) damage >= this.getMinDamage())
                        || this.balance.getValue() && !((double) damage >= (double) selfDamage + this.balanceOffset.getValue())) {
                    continue;
                }
                this.breakDamage = damage;
                this.tempBreakCrystal = crystal;
                this.currentTarget = pap.player;
            }
        }
        for (BlockPos pos : BlockUtil.getSphere(this.placeRange.getValueFloat() + 1.5f)) {
            if (!this.canPlaceCrystal(pos) || (attackVec = this.getAttackVec(pos.toCenterPos())) == null
                    || this.behindWall(pos, attackVec) || !this.canTouch(pos.down(), this.placeRange.getValue())) {
                continue;
            }
            float selfDamage = this.calculateDamage(pos, self.player, self.predict);
            for (PlayerEntityPredict pap : list) {
                float damage = this.calculateDamage(pos, pap.player, pap.predict);
                if (!(damage > this.tempDamage) || !((double) selfDamage <= this.maxSelfDamage.getValue())
                        || this.reserve.getValue() > 0.0 && selfDamage > mc.player.getHealth() + mc.player.getAbsorptionAmount() - this.reserve.getValueFloat()
                        || !((double) damage >= this.getMinDamage())
                        || this.balance.getValue() && !((double) damage >= (double) selfDamage + this.balanceOffset.getValue())) {
                    continue;
                }
                this.currentTarget = pap.player;
                this.tempPos = pos;
                this.tempDamage = damage;
            }
        }
        if (needBasePlace && (double) this.tempDamage <= this.overrideMax.getValue()) {
            for (BlockPos pos : BlockUtil.getSphere(this.basePlaceRange.getValueFloat() + 1.5f)) {
                if (!BlockUtil.canPlace(pos.down()) || !this.canPlaceCrystalWithBase(pos)
                        || (attackVec = this.getAttackVec(pos.toCenterPos())) == null || this.behindWall(pos, attackVec)
                        || !this.canTouch(pos.down(), this.basePlaceRange.getValue())) {
                    continue;
                }
                CombatUtil.modifyPos = pos.down();
                CombatUtil.modifyBlockState = Blocks.OBSIDIAN.getDefaultState();
                float selfDamage = this.calculateBaseDamage(pos, self.player, self.predict);
                for (PlayerEntityPredict pap : list) {
                    float damage;
                    if (this.onlyBelow.getValue() && (double) pos.getY() - 0.5 > pap.player.getY()
                            || !((damage = this.calculateBaseDamage(pos, pap.player, pap.predict)) > this.tempDamage)
                            || !(damage > baseDamage) || !((double) selfDamage <= this.baseMax.getValue())
                            || this.reserve.getValue() > 0.0 && selfDamage > mc.player.getHealth() + mc.player.getAbsorptionAmount() - this.reserve.getValueFloat()
                            || !(damage >= EntityUtil.getHealth(pap.player))
                            && (!((double) damage >= this.baseMin.getValue()) || this.baseBalance.getValue() && !(damage >= selfDamage))) {
                        continue;
                    }
                    this.currentTarget = pap.player;
                    baseDamage = damage;
                    this.tempBasePos = pos.down();
                    this.tempPos = null;
                }
                CombatUtil.modifyPos = null;
                CombatUtil.modifyBlockState = null;
            }
        }
        if (this.placePosMode.getValue() == PlacePosMode.Double) {
            this.recalcSecondPos(list, self, baseDamage);
        }
    }

    private void recalcSecondPos(List<PlayerEntityPredict> list, PlayerEntityPredict self, float baseDamage) {
        this.lockedCandidate2 = null;
        if (this.tempPos == null) return;
        for (BlockPos pos : BlockUtil.getSphere(this.placeRange.getValueFloat() + 1.5f)) {
            float selfDamage;
            Vec3d attackVec;
            if (pos.equals(this.tempPos)) continue;
            CombatUtil.modifyPos = null;
            CombatUtil.modifyBlockState = null;
            if (!this.canPlaceCrystal(pos) || (attackVec = this.getAttackVec(pos.toCenterPos())) == null
                    || this.behindWall(pos, attackVec) || !this.canTouch(pos.down(), this.placeRange.getValue())
                    || (double) (selfDamage = this.calculateDamage(pos, self.player, self.predict)) > this.maxSelfDamage.getValue()
                    || this.reserve.getValue() > 0.0 && selfDamage > mc.player.getHealth() + mc.player.getAbsorptionAmount() - this.reserve.getValueFloat()) {
                continue;
            }
            for (PlayerEntityPredict pap : list) {
                float damage = this.calculateDamage(pos, pap.player, pap.predict);
                if (!((double) damage >= this.getMinDamage())
                        || this.balance.getValue() && !((double) damage >= (double) selfDamage + this.balanceOffset.getValue())) {
                    continue;
                }
                this.lockedCandidate2 = new PosCandidate(pos, pap.player, damage, selfDamage, false);
                return;
            }
        }
    }

    private double getMinDamage() {
        return this.minPDamage.getValue();
    }

    // ------------------------------------------------------------------
    // 交互
    // ------------------------------------------------------------------

    private boolean breakBlockingCrystals(BlockPos placePos) {
        if (placePos == null) return false;
        ArrayList<BlockPos> checkPositions = new ArrayList<>();
        checkPositions.add(placePos);
        checkPositions.add(placePos.up());
        for (int dx = -1; dx <= 1; ++dx) {
            for (int dz = -1; dz <= 1; ++dz) {
                if (dx == 0 && dz == 0) continue;
                BlockPos offset = placePos.add(dx, 0, dz);
                checkPositions.add(offset);
                checkPositions.add(offset.up());
            }
        }
        ArrayList<EndCrystalEntity> blockingCrystals = new ArrayList<>();
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive()) continue;
            for (BlockPos checkPos : checkPositions) {
                if (!crystal.getBoundingBox().intersects(new Box(checkPos))) continue;
                if (!blockingCrystals.contains(crystal)) blockingCrystals.add(crystal);
                break;
            }
        }
        if (blockingCrystals.isEmpty()) return false;
        EndCrystalEntity targetCrystal = null;
        double minDist = Double.MAX_VALUE;
        for (EndCrystalEntity crystal : blockingCrystals) {
            double dist;
            Vec3d attackVec = this.getAttackVec(crystal.getPos());
            if (attackVec == null || (dist = mc.player.getEyePos().distanceTo(attackVec)) > this.breakRange.getValue()
                    || this.rotationBypass.is(RotationBypass.ExtraHitbox) && this.placeRotationPoint != null && !this.canHitWithExpandedHitbox(crystal, this.placeRotationPoint)
                    || !mc.player.canSee(crystal) && (!this.breakTWall.getValue() || dist > this.bWallRange.getValue())
                    || !(dist < minDist)) {
                continue;
            }
            minDist = dist;
            targetCrystal = crystal;
        }
        if (targetCrystal != null) {
            if (this.rotateOnBreak.getValue()) {
                Vec3d attackVec = this.getAttackVec(targetCrystal.getPos());
                this.setBreakRotation(attackVec != null ? attackVec : targetCrystal.getPos(), targetCrystal);
            }
            mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(targetCrystal, mc.player.isSneaking()));
            mc.player.swingHand(Hand.MAIN_HAND);
            mc.player.resetLastAttackedTicks();
            if (this.breakRemove.getValue()) {
                mc.world.removeEntity(targetCrystal.getId(), Entity.RemovalReason.KILLED);
            }
            this.breakTimer.reset();
            return true;
        }
        return false;
    }

    private void doInteract() {
        BlockPos cp = this.crystalPos;
        BlockPos bp = this.basePos;
        if (cp == null && this.breakCrystal == null && bp == null) return;
        if (bp != null) {
            Vec3d baseRotateVec = this.getBaseRotationVec(bp);
            if (baseRotateVec != null) {
                this.setRotationTarget(baseRotateVec);
            }
            this.doPlaceBase(bp);
            return;
        }
        if (this.breakCrystal != null) {
            if (this.rotateOnBreak.getValue()) {
                Vec3d attackVec = this.getAttackVec(this.breakCrystal.getPos());
                this.setBreakRotation(attackVec != null ? attackVec : this.breakCrystal.getPos(), this.breakCrystal);
            }
            this.doBreakCrystal(this.breakCrystal);
            this.breakCrystal = null;
            if (this.placePosMode.getValue() == PlacePosMode.Double) {
                this.useSecondPos = !this.useSecondPos;
            }
        }
        BlockPos activePlacePos = cp;
        if (this.placePosMode.getValue() == PlacePosMode.Double && this.useSecondPos && this.lockedCandidate2 != null) {
            activePlacePos = this.lockedCandidate2.pos;
        }
        if (activePlacePos != null && this.breakBlockingCrystals(activePlacePos)) return;
        if (activePlacePos != null) {
            if (this.rotateOnPlace.getValue()) {
                this.setPlaceRotation(this.getPlaceRotationVec(activePlacePos));
            }
            this.doPlaceCrystal(activePlacePos);
        }
    }

    private Vec3d getBaseRotationVec(BlockPos pos) {
        Direction side = BlockUtil.getClickSide(pos);
        if (side == null) return pos.toCenterPos();
        return pos.toCenterPos().add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
    }

    private void doPlaceBase(BlockPos obsPos) {
        if (!this.firstBase && !this.baseTimer.passedMs(this.baseDelay.getValue())) return;
        if (BlockUtil.getBlock(obsPos) == Blocks.OBSIDIAN || BlockUtil.getBlock(obsPos) == Blocks.BEDROCK) return;
        if (!BlockUtil.canPlace(obsPos)) return;
        if (this.detectMining.getValue()) {
            BlockPos breakPos = PacketMine.getBreakPos();
            if (breakPos != null && breakPos.equals(obsPos)) return;
        }
        int obbySlot = this.getObsidianSlot();
        if (obbySlot == -1) return;
        int oldSlot = mc.player.getInventory().selectedSlot;
        if (!this.baseInventorySwap.getValue()) {
            InventoryUtil.switchToSlot(obbySlot < 36 ? obbySlot : obbySlot - 36);
            BlockUtil.placeBlock(obsPos, false);
            InventoryUtil.switchToSlot(oldSlot);
        } else {
            if (obbySlot >= 36) {
                InventoryUtil.inventorySwap(obbySlot, oldSlot);
                BlockUtil.placeBlock(obsPos, false);
                InventoryUtil.inventorySwap(obbySlot, oldSlot);
            } else if (AntiCheat.INSTANCE != null && AntiCheat.INSTANCE.invSwapBypass.getValue()) {
                mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(obbySlot));
                BlockUtil.placeBlock(obsPos, false);
                InventoryUtil.switchToSlot(oldSlot);
            } else {
                mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, obbySlot, oldSlot, SlotActionType.SWAP, mc.player);
                mc.player.getInventory().updateItems();
                BlockUtil.placeBlock(obsPos, false);
                mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, obbySlot, oldSlot, SlotActionType.SWAP, mc.player);
                mc.player.getInventory().updateItems();
            }
            EntityUtil.syncInventory();
        }
        this.firstBase = false;
        this.baseTimer.reset();
    }

    private void doPlaceCrystal(BlockPos pos) {
        if (this.placeMode.getValue() == PlaceMode.None) return;
        if (!this.placeTimer.passedMs(this.placeDelay.getValue())) return;
        if (this.hasCrystalAt(pos)) return;
        if (!this.canPlaceCrystal(pos)) return;
        if (!this.canTouch(pos.down(), this.placeRange.getValue())) return;
        boolean mainHand = mc.player.getMainHandStack().getItem() == Items.END_CRYSTAL;
        boolean offHand = mc.player.getOffHandStack().getItem() == Items.END_CRYSTAL;
        int crystalSlot = -1;
        if (!mainHand && !offHand) {
            if (this.autoSwap.getValue() == SwapMode.None) return;
            crystalSlot = this.getCrystalSlot();
            if (crystalSlot == -1) return;
        }
        int oldSlot = mc.player.getInventory().selectedSlot;
        if (crystalSlot != -1) {
            this.doSwap(crystalSlot, this.autoSwap.getValue());
        }
        BlockPos obsPos = pos.down();
        Direction facing = BlockUtil.getClickSide(obsPos);
        if (facing == null) facing = Direction.DOWN;
        Hand hand = offHand ? Hand.OFF_HAND : Hand.MAIN_HAND;
        if (crystalSlot != -1) hand = Hand.MAIN_HAND;
        BlockUtil.clickBlock(obsPos, facing, false, hand, SwingSide.All);
        if (crystalSlot != -1) {
            if (this.autoSwap.getValue() == SwapMode.Silent) {
                InventoryUtil.switchToSlot(oldSlot);
            } else if (this.autoSwap.getValue() == SwapMode.Inventory) {
                InventoryUtil.inventorySwap(crystalSlot, mc.player.getInventory().selectedSlot);
                EntityUtil.syncInventory();
            }
        }
        this.placeTimer.reset();
    }

    private void doBreakCrystal(EndCrystalEntity crystal) {
        if (crystal == null || !crystal.isAlive()) return;
        if (!this.breakTimer.passedMs(this.breakDelay.getValue())) return;
        if (!this.canReachForBreak(crystal)) return;
        this.executeBreak(crystal);
    }

    private void executeBreak(EndCrystalEntity crystal) {
        if (crystal == null || !crystal.isAlive()) return;
        mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(crystal, mc.player.isSneaking()));
        mc.player.swingHand(Hand.MAIN_HAND);
        mc.player.resetLastAttackedTicks();
        if (this.breakRemove.getValue()) {
            mc.world.removeEntity(crystal.getId(), Entity.RemovalReason.KILLED);
        }
        this.breakTimer.reset();
        this.setTick();
        if (this.placeMode.getValue() == PlaceMode.Strong && this.crystalPos != null) {
            this.doPlaceCrystal(this.crystalPos);
        }
    }

    private Vec3d getAttackVec(Vec3d feetPos) {
        return MathUtil.getPointToBoxFromBottom(mc.player.getEyePos(), feetPos, this.breakRange.getValue(), 2.0, 0.1);
    }

    // ------------------------------------------------------------------
    // 放置条件
    // ------------------------------------------------------------------

    public boolean canPlaceCrystal(BlockPos pos) {
        BlockPos obsPos = pos.down();
        if (BlockUtil.getBlock(obsPos) != Blocks.OBSIDIAN && BlockUtil.getBlock(obsPos) != Blocks.BEDROCK) return false;
        if (BlockUtil.getClickSideStrict(obsPos) == null) return false;
        if (!mc.world.isAir(pos) && BlockUtil.getBlock(pos) != Blocks.FIRE) return false;
        if (ClientSetting.INSTANCE.lowVersion.getValue() && !mc.world.isAir(pos.up())) return false;
        if (!this.noEntityBlockCrystal(pos)) return false;
        return this.noEntityBlockCrystal(pos.up());
    }

    private boolean canPlaceCrystalWithBase(BlockPos pos) {
        if (!mc.world.isAir(pos) && BlockUtil.getBlock(pos) != Blocks.FIRE) return false;
        if (ClientSetting.INSTANCE.lowVersion.getValue() && !mc.world.isAir(pos.up())) return false;
        if (!this.noEntityBlockCrystal(pos)) return false;
        return this.noEntityBlockCrystal(pos.up());
    }

    private boolean noEntityBlockCrystal(BlockPos pos) {
        for (Entity entity : BlockUtil.getEntities(new Box(pos))) {
            if (!entity.isAlive() || entity instanceof ItemEntity || entity instanceof EndCrystalEntity) continue;
            return false;
        }
        return true;
    }

    private boolean behindWall(BlockPos pos, Vec3d attackVec) {
        Vec3d crystalEyePos = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.7, pos.getZ() + 0.5);
        BlockHitResult result = mc.world.raycast(new RaycastContext(mc.player.getEyePos(), crystalEyePos,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (result == null || result.getType() == HitResult.Type.MISS) return false;
        return mc.player.getEyePos().distanceTo(attackVec) > this.wallRange.getValue();
    }

    private boolean canTouch(BlockPos pos, double range) {
        Direction side = BlockUtil.getClickSideStrict(pos);
        if (side == null) return false;
        return pos.toCenterPos().add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5)
                .distanceTo(mc.player.getEyePos()) <= range;
    }

    private boolean canReachForBreak(EndCrystalEntity crystal) {
        Vec3d attackVec = this.getAttackVec(crystal.getPos());
        if (attackVec == null) return false;
        double dist = mc.player.getEyePos().distanceTo(attackVec);
        if (dist > this.breakRange.getValue()) return false;
        if (this.rotationBypass.is(RotationBypass.ExtraHitbox) && this.placeRotationPoint != null
                && !this.canHitWithExpandedHitbox(crystal, this.placeRotationPoint)) return false;
        if (!mc.player.canSee(crystal)) {
            return this.breakTWall.getValue() && dist <= this.bWallRange.getValue();
        }
        return true;
    }

    private boolean hasCrystalAt(BlockPos pos) {
        Box box = new Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 2, pos.getZ() + 1);
        for (Entity entity : Vermillion.THREAD.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive() || !crystal.getBoundingBox().intersects(box)) continue;
            return true;
        }
        return false;
    }

    private boolean isInPlaceBox(BlockPos placePos, Vec3d crystalPos) {
        Box box = new Box(placePos.getX(), placePos.getY(), placePos.getZ(),
                placePos.getX() + 1, placePos.getY() + 2, placePos.getZ() + 1);
        return box.contains(crystalPos);
    }

    private Vec3d getPlaceRotationVec(BlockPos pos) {
        BlockPos obsPos = pos.down();
        Direction side = BlockUtil.getClickSide(obsPos);
        if (side == null) return obsPos.toCenterPos().add(0.0, 0.5, 0.0);
        return obsPos.toCenterPos().add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
    }

    private int getCrystalSlot() {
        if (this.autoSwap.getValue() == SwapMode.Silent || this.autoSwap.getValue() == SwapMode.Normal) {
            return InventoryUtil.findItem(Items.END_CRYSTAL);
        }
        if (this.autoSwap.getValue() == SwapMode.Inventory) {
            return InventoryUtil.findItemInventorySlot(Items.END_CRYSTAL);
        }
        return -1;
    }

    private int getObsidianSlot() {
        return this.baseInventorySwap.getValue()
                ? InventoryUtil.findBlockInventorySlot(Blocks.OBSIDIAN)
                : InventoryUtil.findBlock(Blocks.OBSIDIAN);
    }

    private void doSwap(int slot, SwapMode mode) {
        if (mode == SwapMode.Silent || mode == SwapMode.Normal) {
            InventoryUtil.switchToSlot(slot);
        } else if (mode == SwapMode.Inventory) {
            InventoryUtil.inventorySwap(slot, mc.player.getInventory().selectedSlot);
        }
    }

    public BlockPos getPlacePos() {
        return this.crystalPos;
    }

    public ItemStack getSpoofItem() {
        if (!this.isOn() || !this.itemSpoof.getValue()) return null;
        if (mc.player.isUsingItem() && mc.player.getActiveHand() == Hand.MAIN_HAND) return null;
        if (this.onlyActive.getValue() && this.currentTarget == null) return null;
        return this.spoofMode.is(SpoofMode.Crystal)
                ? new ItemStack(Items.END_CRYSTAL)
                : new ItemStack(Items.TOTEM_OF_UNDYING);
    }

    public float getCurrentDamage() {
        return this.lastDamage;
    }

    public void resetBreakTimer() {
        this.breakTimer.reset();
    }

    public void setTick() {
        if (this.syncWeb.getValue() && AutoWeb.INSTANCE != null && AutoWeb.INSTANCE.isOn()) {
            AutoWeb.force = true;
        }
    }

    // ------------------------------------------------------------------
    // 枚举与内部类
    // ------------------------------------------------------------------

    private enum Page {
        Place, Break, Base, Rotation, RayTrace, Prediction, Misc, Render
    }

    private enum PlaceMode {
        None, Weak, Strong
    }

    private enum SwapMode {
        None, Normal, Silent, Inventory
    }

    private enum ExplodeMode {
        Normal, Sync, Both
    }

    private enum RotationBypass {
        Off, ExtraHitbox, Point, PlaceAngle
    }

    private enum PlacePosMode {
        Single, Double
    }

    private enum SpoofMode {
        Crystal, Totem
    }

    private static class PosCandidate {
        final BlockPos pos;
        final PlayerEntity enemy;
        final float enemyDamage;
        final float selfDamage;
        final boolean isBase;

        PosCandidate(BlockPos pos, PlayerEntity enemy, float enemyDamage, float selfDamage, boolean isBase) {
            this.pos = pos;
            this.enemy = enemy;
            this.enemyDamage = enemyDamage;
            this.selfDamage = selfDamage;
            this.isBase = isBase;
        }
    }
}
