package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.RotationEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.math.MathUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.world.BlockPosX;
import dev.speedom.vermillion.api.utils.world.BlockUtil;
import dev.speedom.vermillion.core.impl.RotationManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.SmartSync;
import dev.speedom.vermillion.mod.modules.impl.player.PacketMine;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.block.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class PistonPush extends Module {
    public static PistonPush INSTANCE;
    private final EnumSetting<Page> page = add(new EnumSetting<>("Page", Page.Place).setChinese("分页"));
    public final BooleanSetting mine = add(new BooleanSetting("Mine", true, () -> page.getValue() == Page.Place).setParent().setChinese("挖掘"));
    private final BooleanSetting pauseCity = this.add(new BooleanSetting("PauseCity", true, () -> mine.isOpen() && page.getValue() == Page.Place).setChinese("暂停城市"));
    private final BooleanSetting forceMine = this.add(new BooleanSetting("ForceMine", true, () -> mine.isOpen() && page.getValue() == Page.Place).setChinese("强制挖掘"));
    private final SliderSetting maxDamage = add(new SliderSetting("MaxDamage", 0.6, 0, 1, 0.1, () -> mine.isOpen() && forceMine.getValue() && page.getValue() == Page.Place).setChinese("最大伤害"));
    public final SliderSetting updateDelay = add(new SliderSetting("Delay", 200, 0, 1000, () -> page.getValue() == Page.Place).setChinese("延迟"));
    //rotate
    private final BooleanSetting powerRotation = add(new BooleanSetting("PowerRotation", true, () -> page.getValue() == Page.Rotate).setChinese("充能旋转"));
    private final BooleanSetting startPushRotation = add(new BooleanSetting("StartPushRotation", false, () -> page.getValue() == Page.Rotate).setChinese("开始推旋转"));
    private final BooleanSetting endPushRotation = add(new BooleanSetting("EndPushRotation", true, () -> page.getValue() == Page.Rotate).setChinese("结束推旋转"));
    private final BooleanSetting facingRotation = add(new BooleanSetting("FacingRotation", true, () -> page.getValue() == Page.Rotate).setChinese("朝向旋转"));
    private final BooleanSetting yawStep = add(new BooleanSetting("YawStep", false, () -> page.getValue() == Page.Rotate).setChinese("偏航角分步"));
    private final SliderSetting steps = add(new SliderSetting("Steps", 1, 0, 1, 0.01, () -> page.getValue() == Page.Rotate).setChinese("步长"));
    private final SliderSetting priority = add(new SliderSetting("Priority", 100, 0, 100, () -> page.getValue() == Page.Rotate).setChinese("优先级"));
    private final SliderSetting noPosTimerSet = add(new SliderSetting("RotationTimer", 75, 0, 1000, () -> page.getValue() == Page.Rotate).setChinese("旋转计时器"));
    private final BooleanSetting onlyOnceRotate = add(new BooleanSetting("OnlyOnceRotate", true, () -> page.getValue() == Page.Rotate).setChinese("仅旋转一次"));
    private final BooleanSetting smartRotate = add(new BooleanSetting("SmartRotate", true, () -> page.getValue() == Page.Rotate).setParent().setChinese("智能旋转"));
    private final SliderSetting fov = add(new SliderSetting("Fov", 5f, 0f, 30f, () -> page.getValue() == Page.Rotate && smartRotate.isOpen()).setChinese("视场角"));
    //check
    private final BooleanSetting pauseWeb = add(new BooleanSetting("PauseWeb", true, () -> page.getValue() == Page.Check).setParent().setChinese("暂停蛛网"));
    private final BooleanSetting onlyStop = add(new BooleanSetting("OnlyStop", false, () -> page.getValue() == Page.Check && pauseWeb.isOpen()).setChinese("仅停止"));
    private final BooleanSetting noEating = add(new BooleanSetting("EatingPause", true, () -> page.getValue() == Page.Check).setChinese("进食暂停"));
    private final BooleanSetting selfGround = add(new BooleanSetting("SelfGround", true, () -> page.getValue() == Page.Check).setChinese("自身落地"));
    private final BooleanSetting onlyGround = add(new BooleanSetting("OnlyGround", false, () -> page.getValue() == Page.Check).setChinese("仅地面"));
    private final BooleanSetting onlyNoInside = add(new BooleanSetting("OnlyNoInside", false, () -> page.getValue() == Page.Check).setChinese("仅非内部"));
    private final BooleanSetting onlyInside = add(new BooleanSetting("OnlyInside", true, () -> page.getValue() == Page.Check).setChinese("仅内部"));
    private final SliderSetting surroundCheck = add(new SliderSetting("SurroundCheck", 0, 0, 4, () -> page.getValue() == Page.Check).setChinese("包围检查"));
    //place
    private final BooleanSetting torch = add(new BooleanSetting("Torch", false, () -> page.getValue() == Page.Place).setChinese("火把"));
    private final BooleanSetting pistonPacket = add(new BooleanSetting("PistonPacket", true, () -> page.getValue() == Page.Place).setChinese("活塞发包"));
    private final BooleanSetting powerPacket = add(new BooleanSetting("PowerPacket", false, () -> page.getValue() == Page.Place).setChinese("充能发包"));
    private final BooleanSetting autoDisable = add(new BooleanSetting("AutoDisable", true, () -> page.getValue() == Page.Place).setChinese("自动关闭"));
    private final SliderSetting range = add(new SliderSetting("Range", 4.5, 0.0, 6.0, () -> page.getValue() == Page.Place).setChinese("范围"));
    private final SliderSetting placeRange = add(new SliderSetting("PlaceRange", 4.5, 0.0, 6.0, () -> page.getValue() == Page.Place).setChinese("放置范围"));
    private final BooleanSetting inventory = add(new BooleanSetting("InventorySwap", true, () -> page.getValue() == Page.Place).setChinese("库存切槽"));
    //Calc
    private final BooleanSetting rootPushWeb = add(new BooleanSetting("RootPushWeb", true, () -> page.getValue() == Page.Calc).setParent().setChinese("根部推蛛网"));
    private final SliderSetting isRootOffset = add(new SliderSetting("IsRootOffset", 0.8, 0, 0.3, 0.01, () -> page.getValue() == Page.Calc && rootPushWeb.isOpen()).setChinese("根部偏移量"));
    private final Timer timer = new Timer();
    private final Timer StepTimer = new Timer();
    private final Timer waitTimer = new Timer();
    public volatile long lastPistonTime = 0;
    public boolean wantToPush = false;
    public boolean haveRotate = false;
    Vec3d directionVec = null;

    public PistonPush() {
        super("PistonPush", Category.Combat);
        setChinese("自动活塞推");
        INSTANCE = this;
    }

    public static void pistonFacing(Direction i) {
        if (i == Direction.EAST) {
            Vermillion.ROTATION.snapAt(-90.0f, 5.0f);
        } else if (i == Direction.WEST) {
            Vermillion.ROTATION.snapAt(90.0f, 5.0f);
        } else if (i == Direction.NORTH) {
            Vermillion.ROTATION.snapAt(180.0f, 5.0f);
        } else if (i == Direction.SOUTH) {
            Vermillion.ROTATION.snapAt(0.0f, 5.0f);
        }
    }

    @Override
    public void onEnable() {
        wantToPush = false;
        //CrystalAura.INSTANCE.faceTimer.reset();
    }

    @Override
    public void onDisable() {
        wantToPush = false;
    }

    @EventListener
    public void onRotate(RotationEvent event) {
        if (directionVec != null && (powerRotation.getValue() || startPushRotation.getValue() || endPushRotation.getValue()) && yawStep.getValue()) {
            event.setTarget(directionVec, steps.getValueFloat(), priority.getValueFloat());
        }
    }

    private boolean faceVector(Vec3d directionVec) {
        if (onlyOnceRotate.getValue()) {
            if (haveRotate) {
                return true;
            } else {
                haveRotate = true;
            }
        }
        if (smartRotate.getValue()) {
            if (Vermillion.ROTATION.inFov(directionVec, fov.getValueFloat())) {
                return true;
            }
        }
        if (!yawStep.getValue()) {
            Vermillion.ROTATION.lookAt(directionVec);
        } else {
            this.directionVec = directionVec;
        }
        return true;
    }

    boolean isTargetHere(BlockPos pos, Entity target) {
        return new Box(pos).intersects(target.getBoundingBox());
    }
    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (wantToPush) {
            if (waitTimer.passedMs(75L)) {
                wantToPush = false;
            }
        }
        if (nullCheck()) return;
        if (StepTimer.passedMs(noPosTimerSet.getValue())) {
            directionVec = null;
        }
        if (!timer.passedMs(updateDelay.getValue())) return;
        if (selfGround.getValue() && !mc.player.isOnGround()) {
            return;
        }
        if (findBlock(getBlockType()) == -1 || findClass(PistonBlock.class) == -1) {
            if (autoDisable.getValue()) disable();
            return;
        }
        if (noEating.getValue() && mc.player.isUsingItem()) return;
        for (PlayerEntity player : CombatUtil.getEnemies(range.getValue())) {
            if (!canPush(player)) continue;
            for (Direction i : Direction.values()) {
                if (i == Direction.UP || i == Direction.DOWN) continue;
                if (!canPushOutWeb(player, EntityUtil.getEntityPos(player).offset(i.getOpposite()), i)) continue;
                BlockPos pos = EntityUtil.getEntityPos(player).offset(i);
                if (isTargetHere(pos, player)) {
                    if (mc.world.canCollide(player, new Box(pos))) {
                        if (tryPush(EntityUtil.getEntityPos(player).offset(i.getOpposite()), i)) {
                            timer.reset();
                            return;
                        }
                        if (tryPush(EntityUtil.getEntityPos(player).offset(i.getOpposite()).up(), i)) {
                            timer.reset();
                            return;
                        }
                    }
                }
            }
            float[] offset = new float[]{-0.25f, 0f, 0.25f};
            for (float x : offset) {
                for (float z : offset) {
                    BlockPosX playerPos = new BlockPosX(player.getX() + x, player.getY() + 0.5, player.getZ() + z);
                    for (Direction i : Direction.values()) {
                        if (i == Direction.UP || i == Direction.DOWN) continue;
                        if (!canPushOutWeb(player, playerPos.offset(i.getOpposite()), i)) continue;
                        BlockPos pos = playerPos.offset(i);
                        if (isTargetHere(pos, player)) {
                            if (mc.world.canCollide(player, new Box(pos))) {
                                if (tryPush(playerPos.offset(i.getOpposite()), i)) {
                                    timer.reset();
                                    return;
                                }
                                if (tryPush(playerPos.offset(i.getOpposite()).up(), i)) {
                                    timer.reset();
                                    return;
                                }
                            }
                        }
                    }
                }
            }
            if (!mc.world.canCollide(player, new Box(new BlockPosX(player.getX(), player.getY() + 2.5, player.getZ())))) {
                for (Direction i : Direction.values()) {
                    if (i == Direction.UP || i == Direction.DOWN) continue;
                    if (!canPushOutWeb(player, EntityUtil.getEntityPos(player).offset(i.getOpposite()), i)) continue;
                    BlockPos pos = EntityUtil.getEntityPos(player).offset(i);
                    Box box = player.getBoundingBox().offset(new Vec3d(i.getOffsetX(), i.getOffsetY(), i.getOffsetZ()));
                    if (getBlock(pos.up()) != Blocks.PISTON_HEAD && !mc.world.canCollide(player, box.offset(0, 1, 0)) && !isTargetHere(pos, player)) {
                        if (tryPush(EntityUtil.getEntityPos(player).offset(i.getOpposite()).up(), i)) {
                            timer.reset();
                            return;
                        }
                        if (tryPush(EntityUtil.getEntityPos(player).offset(i.getOpposite()), i)) {
                            timer.reset();
                            return;
                        }
                    }
                }
            }
            for (float x : offset) {
                for (float z : offset) {
                    BlockPosX playerPos = new BlockPosX(player.getX() + x, player.getY() + 0.5, player.getZ() + z);
                    for (Direction i : Direction.values()) {
                        if (i == Direction.UP || i == Direction.DOWN) continue;
                        if (!canPushOutWeb(player, playerPos.offset(i.getOpposite()), i)) continue;
                        BlockPos pos = playerPos.offset(i);
                        if (isTargetHere(pos, player)) {
                            if (tryPush(playerPos.offset(i.getOpposite()).up(), i)) {
                                timer.reset();
                                return;
                            }
                            if (tryPush(playerPos.offset(i.getOpposite()), i)) {
                                timer.reset();
                                return;
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean tryPush(BlockPos piston, Direction direction) {
        if (SmartSync.INSTANCE.isOn() && SmartSync.INSTANCE.pushSync.getValue()) {
            lastPistonTime = System.currentTimeMillis();
        }
        haveRotate = false;
        if (!mc.world.isAir(piston.offset(direction))) return false;
        if (isTrueFacing(piston, direction)) {
            if (BlockUtil.clientCanPlace(piston, false)) {
                boolean canPower = false;
                if (BlockUtil.getPlaceSide(piston, placeRange.getValue()) != null) {
                    Direction powerSide = null;
                    CombatUtil.modifyPos = piston;
                    CombatUtil.modifyBlockState = Blocks.PISTON.getDefaultState();
                    for (Direction i : Direction.values()) {
                        if (getBlock(piston.offset(i)) == getBlockType()) {
                            canPower = true;
                            break;
                        }
                    }
                    for (Direction i : Direction.values()) {
                        if (canPower) break;
                        if (BlockUtil.canPlace(piston.offset(i), placeRange.getValue())) {
                            canPower = true;
                        }
                    }
                    CombatUtil.modifyPos = null;
                    if (canPower) {
                        int pistonSlot = findClass(PistonBlock.class);
                        Direction side = BlockUtil.getPlaceSide(piston, placeRange.getValue());
                        if (side != null) {
                            if (startPushRotation.getValue()) {
                                Vec3d directionVec = new Vec3d(
                                        piston.getX() + 0.5 + side.getVector().getX() * 0.5,
                                        piston.getY() + 0.5 + side.getVector().getY() * 0.5,
                                        piston.getZ() + 0.5 + side.getVector().getZ() * 0.5);
                                if (!faceVector(directionVec)) return true;
                            }
                            if (facingRotation.getValue()) pistonFacing(direction.getOpposite());
                            int old = mc.player.getInventory().selectedSlot;
                            doSwap(pistonSlot);
                            CombatUtil.attackCrystal(piston, false, false);
                            wantToPush = true;
                            waitTimer.reset();
                            StepTimer.reset();
                            lastPistonTime = System.currentTimeMillis();
                            BlockUtil.placeBlock(piston, false, pistonPacket.getValue());
                            if (inventory.getValue()) {
                                doSwap(pistonSlot);
                                EntityUtil.syncInventory();
                            } else {
                                doSwap(old);
                            }
                            if (endPushRotation.getValue()) {
                                Vec3d directionVec = new Vec3d(
                                        piston.offset(side).getX() + 0.5 + side.getVector().getX() * 0.5,
                                        piston.offset(side).getY() + 0.5 + side.getVector().getY() * 0.5,
                                        piston.offset(side).getZ() + 0.5 + side.getVector().getZ() * 0.5);
                                if (!faceVector(directionVec)) return true;
                            }
                            for (Direction i : Direction.values()) {
                                if (getBlock(piston.offset(i)) == getBlockType()) {
                                    if (this.mine.getValue() && (!pauseCity.getValue() || PacketMine.getBreakPos() == PacketMine.secondPos || forceMine.getValue() && PacketMine.progress <= maxDamage.getValueFloat())) {
                                        PacketMine.INSTANCE.mine(piston.offset(i));
                                    }
                                    if (autoDisable.getValue()) {
                                        disable();
                                    }
                                    return true;
                                }
                            }
                            for (Direction i : Direction.values()) {
                                if (i == Direction.UP && torch.getValue()) continue;
                                if (BlockUtil.clientCanPlace(piston.offset(i), false)) {
                                    powerSide = BlockUtil.getPlaceSide(piston.offset(i), placeRange.getValue());
                                    if (powerSide != null) {
                                        int oldSlot = mc.player.getInventory().selectedSlot;
                                        int powerSlot = findBlock(getBlockType());
                                        doSwap(powerSlot);
                                        CombatUtil.attackCrystal(piston.offset(i), false, false);
                                        if (powerRotation.getValue()) {
                                            Vec3d directionVec = new Vec3d(
                                                    piston.offset(i).getX() + 0.5 + powerSide.getVector().getX() * 0.5,
                                                    piston.offset(i).getY() + 0.5 + powerSide.getVector().getY() * 0.5,
                                                    piston.offset(i).getZ() + 0.5 + powerSide.getVector().getZ() * 0.5);
                                            if (!faceVector(directionVec)) return true;
                                        }
                                        wantToPush = true;
                                        waitTimer.reset();
                                        StepTimer.reset();
                                        lastPistonTime = System.currentTimeMillis();
                                        BlockUtil.placeBlock(piston.offset(i), false, powerPacket.getValue());
                                        if (inventory.getValue()) {
                                            doSwap(powerSlot);
                                            EntityUtil.syncInventory();
                                        } else {
                                            doSwap(oldSlot);
                                        }
                                        if (this.mine.getValue() && (!pauseCity.getValue() || PacketMine.getBreakPos() == PacketMine.secondPos || forceMine.getValue() && PacketMine.progress <= maxDamage.getValueFloat())) {
                                            PacketMine.INSTANCE.mine(piston.offset(i));
                                        }
                                        return true;
                                    }
                                }
                            }
                            return true;
                        }
                    }
                } else {
                    Direction side = null;
                    Direction powerFacing = null;
                    for (Direction i : Direction.values()) {
                        if (i == Direction.UP && torch.getValue()) continue;
                        if (powerFacing != null) break;
                        CombatUtil.modifyPos = piston.offset(i);
                        CombatUtil.modifyBlockState = getBlockType().getDefaultState();
                        if (BlockUtil.getPlaceSide(piston, placeRange.getValue()) != null) {
                            powerFacing = i;
                        }
                        CombatUtil.modifyPos = null;
                        if (powerFacing != null && !BlockUtil.canPlace(piston.offset(powerFacing))) {
                            powerFacing = null;
                            side = null;
                        }
                    }
                    if (powerFacing != null) {
                        Direction powerSide = BlockUtil.getPlaceSide(piston.offset(powerFacing), placeRange.getValue());
                        if (powerSide != null) {
                            int oldSlot = mc.player.getInventory().selectedSlot;
                            int powerSlot = findBlock(getBlockType());
                            doSwap(powerSlot);
                            CombatUtil.attackCrystal(piston.offset(powerFacing), false, false);
                            if (powerRotation.getValue()) {
                                Vec3d directionVec = new Vec3d(
                                        piston.offset(powerFacing).getX() + 0.5 + powerSide.getVector().getX() * 0.5,
                                        piston.offset(powerFacing).getY() + 0.5 + powerSide.getVector().getY() * 0.5,
                                        piston.offset(powerFacing).getZ() + 0.5 + powerSide.getVector().getZ() * 0.5);
                                if (!faceVector(directionVec)) return true;
                            }
                            wantToPush = true;
                            waitTimer.reset();
                            StepTimer.reset();
                            lastPistonTime = System.currentTimeMillis();
                            BlockUtil.placeBlock(piston.offset(powerFacing), false, powerPacket.getValue());
                            if (inventory.getValue()) {
                                doSwap(powerSlot);
                                EntityUtil.syncInventory();
                            } else {
                                doSwap(oldSlot);
                            }
                            int pistonSlot = findClass(PistonBlock.class);
                            side = BlockUtil.getPlaceSide(piston, placeRange.getValue());
                            if (side != null) {
                                if (startPushRotation.getValue()) {
                                    Vec3d directionVec = new Vec3d(
                                            piston.getX() + 0.5 + side.getVector().getX() * 0.5,
                                            piston.getY() + 0.5 + side.getVector().getY() * 0.5,
                                            piston.getZ() + 0.5 + side.getVector().getZ() * 0.5);
                                    if (!faceVector(directionVec)) return true;
                                }
                                if (facingRotation.getValue()) pistonFacing(direction.getOpposite());
                                int old = mc.player.getInventory().selectedSlot;
                                doSwap(pistonSlot);
                                CombatUtil.attackCrystal(piston, false, false);
                                wantToPush = true;
                                waitTimer.reset();
                                StepTimer.reset();
                                lastPistonTime = System.currentTimeMillis();
                                BlockUtil.placeBlock(piston, false, pistonPacket.getValue());
                                if (inventory.getValue()) {
                                    doSwap(pistonSlot);
                                    EntityUtil.syncInventory();
                                } else {
                                    doSwap(old);
                                }
                                if (endPushRotation.getValue()) {
                                    Vec3d directionVec = new Vec3d(
                                            piston.offset(side).getX() + 0.5 + side.getVector().getX() * 0.5,
                                            piston.offset(side).getY() + 0.5 + side.getVector().getY() * 0.5,
                                            piston.offset(side).getZ() + 0.5 + side.getVector().getZ() * 0.5);
                                    if (!faceVector(directionVec)) return true;
                                }
                            }
                            return true;
                        }
                    }
                }
            }
        }
        BlockState state = mc.world.getBlockState(piston);
        if (state.getBlock() instanceof PistonBlock && !mc.world.isAir(piston)) {
            if (state.get(FacingBlock.FACING) == direction) {
                for (Direction i : Direction.values()) {
                    if (getBlock(piston.offset(i)) == getBlockType()) {
                        if (autoDisable.getValue()) {
                            disable();
                            return true;
                        }
                        return false;
                    }
                }
                for (Direction i : Direction.values()) {
                    if (i == Direction.UP && torch.getValue()) continue;
                    if (BlockUtil.canPlace(piston.offset(i), placeRange.getValue())) {
                        Direction powerSide = BlockUtil.getPlaceSide(piston.offset(i), placeRange.getValue());
                        if (powerSide != null) {
                            int oldSlot = mc.player.getInventory().selectedSlot;
                            int powerSlot = findBlock(getBlockType());
                            doSwap(powerSlot);
                            CombatUtil.attackCrystal(piston.offset(i), false, false);
                            if (powerRotation.getValue()) {
                                Vec3d directionVec = new Vec3d(
                                        piston.offset(i).getX() + 0.5 + powerSide.getVector().getX() * 0.5,
                                        piston.offset(i).getY() + 0.5 + powerSide.getVector().getY() * 0.5,
                                        piston.offset(i).getZ() + 0.5 + powerSide.getVector().getZ() * 0.5);
                                if (!faceVector(directionVec)) return true;
                            }
                            wantToPush = true;
                            waitTimer.reset();
                            StepTimer.reset();
                            lastPistonTime = System.currentTimeMillis();
                            BlockUtil.placeBlock(piston.offset(i), false, powerPacket.getValue());
                            if (inventory.getValue()) {
                                doSwap(powerSlot);
                                EntityUtil.syncInventory();
                            } else {
                                doSwap(oldSlot);
                            }
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public String getInfo() {
        return "CollisionCalc";
    }

    private boolean canPushOutWeb(PlayerEntity player, BlockPos piston, Direction direction) {
        if (!rootPushWeb.getValue()) return true;
        if (!Vermillion.PLAYER.isInWeb(player)) return true;
        BlockPos checkPos = piston.offset(direction);
        double[] xzOffset = new double[]{isRootOffset.getValueFloat(), -isRootOffset.getValueFloat()};
        for (double x : xzOffset) {
            for (double z : xzOffset) {
                BlockPos offsetPos = new BlockPosX(player.getX() + x, player.getY(), player.getZ() + z);
                if (!checkPos.equals(offsetPos)) return false;
            }
        }
        return true;
    }

    private boolean isTrueFacing(BlockPos pos, Direction facing) {
        if (facingRotation.getValue()) return true;
        Direction side = BlockUtil.getPlaceSide(pos, placeRange.getValue());
        if (side == null) return false;
        Vec3d directionVec = new Vec3d(pos.getX() + 0.5 + side.getVector().getX() * 0.5, pos.getY() + 0.5 + side.getVector().getY() * 0.5, pos.getZ() + 0.5 + side.getVector().getZ() * 0.5);
        float[] rotation = RotationManager.getRotation(directionVec);
        return MathUtil.getFacingOrder(rotation[0], rotation[1]).getOpposite() == facing;
    }

    private void doSwap(int slot) {
        if (inventory.getValue()) {
            InventoryUtil.inventorySwap(slot, mc.player.getInventory().selectedSlot);
        } else {
            InventoryUtil.switchToSlot(slot);
        }
    }

    public int findBlock(Block blockIn) {
        if (inventory.getValue()) {
            return InventoryUtil.findBlockInventorySlot(blockIn);
        } else {
            return InventoryUtil.findBlock(blockIn);
        }
    }

    public int findClass(Class clazz) {
        if (inventory.getValue()) {
            return InventoryUtil.findClassInventorySlot(clazz);
        } else {
            return InventoryUtil.findClass(clazz);
        }
    }

    private boolean isMoving(PlayerEntity player) {
        return player.getX() - player.prevX != 0 || player.getZ() - player.prevZ != 0;
    }

    private boolean burrowUpdate(PlayerEntity player) {
        for (float x : new float[]{0.3F, -0.3f}) {
            for (float z : new float[]{0.3F, -0.3f}) {
                BlockPos pos = new BlockPosX(player.getX() + x, player.getY() + 0.5, player.getZ() + z);
                if (new Box(pos).intersects(player.getBoundingBox()) && (mc.world.getBlockState(pos).getBlock() == Blocks.OBSIDIAN || mc.world.getBlockState(pos).getBlock() == Blocks.RESPAWN_ANCHOR || mc.world.getBlockState(pos).getBlock() == Blocks.BEDROCK || mc.world.getBlockState(pos).getBlock() == Blocks.ENDER_CHEST || mc.world.getBlockState(pos).getBlock() == Blocks.CRYING_OBSIDIAN)) {
                    return true;
                }
            }
        }
        return false;
    }

    public Boolean canPush(PlayerEntity player) {
        if (onlyGround.getValue() && !player.isOnGround()) return false;
        if (pauseWeb.getValue() && (Vermillion.PLAYER.isInWeb(player)) && (!isMoving(player) || !onlyStop.getValue()))
            return false;
        if (onlyNoInside.getValue() && burrowUpdate(player)) return false;
        if (onlyInside.getValue() && !burrowUpdate(player)) return false;

        float[] offset = new float[]{-0.25f, 0f, 0.25f};

        int progress = 0;

        if (mc.world.canCollide(player, new Box(new BlockPosX(player.getX() + 1, player.getY() + 0.5, player.getZ()))))
            progress++;
        if (mc.world.canCollide(player, new Box(new BlockPosX(player.getX() - 1, player.getY() + 0.5, player.getZ()))))
            progress++;
        if (mc.world.canCollide(player, new Box(new BlockPosX(player.getX(), player.getY() + 0.5, player.getZ() + 1))))
            progress++;
        if (mc.world.canCollide(player, new Box(new BlockPosX(player.getX(), player.getY() + 0.5, player.getZ() - 1))))
            progress++;

        for (float x : offset) {
            for (float z : offset) {
                BlockPosX playerPos = new BlockPosX(player.getX() + x, player.getY() + 0.5, player.getZ() + z);
                for (Direction i : Direction.values()) {
                    if (i == Direction.UP || i == Direction.DOWN) continue;
                    BlockPos pos = playerPos.offset(i);
                    if (isTargetHere(pos, player)) {
                        if (mc.world.canCollide(player, new Box(pos))) {
                            return true;
                        }
                        if (progress > surroundCheck.getValue() - 1) {
                            return true;
                        }
                    }
                }
            }
        }

        if (!mc.world.canCollide(player, new Box(new BlockPosX(player.getX(), player.getY() + 2.5, player.getZ())))) {
            for (Direction i : Direction.values()) {
                if (i == Direction.UP || i == Direction.DOWN) continue;
                BlockPos pos = EntityUtil.getEntityPos(player).offset(i);
                Box box = player.getBoundingBox().offset(new Vec3d(i.getOffsetX(), i.getOffsetY(), i.getOffsetZ()));
                if (getBlock(pos.up()) != Blocks.PISTON_HEAD && !mc.world.canCollide(player, box.offset(0, 1, 0)) && !isTargetHere(pos, player)) {
                    if (mc.world.canCollide(player, new Box(new BlockPosX(player.getX(), player.getY() + 0.5, player.getZ())))) {
                        return true;
                    }
                }
            }
        }

        return progress > surroundCheck.getValue() - 1 || Vermillion.HOLE.isHard(new BlockPosX(player.getX(), player.getY() + 0.5, player.getZ()));
    }

    private boolean isBurrowBlock(BlockPos pos, PlayerEntity player) {
        double[] xzOffset = new double[]{0.3, -0.3};
        for (double xx : xzOffset) {
            for (double zz : xzOffset) {
                if (pos.equals(new BlockPosX(player.getX() + xx, player.getY(), player.getZ() + zz))) return true;
                if (pos.equals(new BlockPosX(player.getX() + xx, player.getEyeY(), player.getZ() + zz))) return true;
            }
        }
        return false;
    }

    private Block getBlock(BlockPos pos) {
        return mc.world.getBlockState(pos).getBlock();
    }

    private Block getBlockType() {
        if (torch.getValue()) {
            return Blocks.REDSTONE_TORCH;
        }
        return Blocks.REDSTONE_BLOCK;
    }

    private BlockState getBlockState(BlockPos pos) {
        return mc.world.getBlockState(pos);
    }

    private enum Page {
        Place, Rotate, Check, Calc
    }
}
