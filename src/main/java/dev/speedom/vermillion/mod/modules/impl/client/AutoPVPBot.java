/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  net.minecraft.block.Block
 *  net.minecraft.block.Blocks
 *  net.minecraft.client.gui.DrawContext
 *  net.minecraft.client.util.math.MatrixStack
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.decoration.EndCrystalEntity
 *  net.minecraft.entity.player.PlayerEntity
 *  net.minecraft.item.Items
 *  net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.math.Box
 *  net.minecraft.util.math.Vec3d
 */
package dev.speedom.vermillion.mod.modules.impl.client;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.MoveEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;

import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.world.BlockPosX;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec2f;

import java.awt.*;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.PriorityQueue;

public class AutoPVPBot extends Module {

    public static AutoPVPBot INSTANCE;

    private final Random random = new Random();
    private final Timer decisionTimer = new Timer();
    private final Timer stepTimer = new Timer();
    private final Timer pathPlanningTimer = new Timer();
    private final Timer pathUpdateTimer = new Timer();
    private final Timer stuckTimer = new Timer();

    private Vec3d currentTacticalTarget = null;
    private boolean isInCriticalMode = false;
    private PlayerEntity primaryTarget = null;
    private long lastTargetSwitch = 0;
    private boolean isInsideBlock = false;
    private long insideBlockDetectionTime = 0;
    private long criticalModeEndTime = 0;
    private boolean shouldBeJumping = false;
    private long jumpEndTime = 0;
    private int jumpCooldown = 0;
    private Vec3d obstacleAvoidanceTarget = null;
    private boolean isRecoveringHealth = false;
    private long recoveryEndTime = 0;
    private String currentAction = "等待目标";
    private boolean isStepping = false;
    private List<Vec3d> stepPositions = new ArrayList<>();
    private int stepIndex = 0;
    private Vec3d lastTargetPos = null;
    private List<Vec3d> plannedPath = new ArrayList<>();
    private int currentPathIndex = 0;
    private boolean isPathPlanning = false;
    private List<Vec3d> movementPath = new ArrayList<>();

    private final EnumSetting<Page> page = this.add(new EnumSetting<>("Page", Page.Tactical).setChinese("分页"));
    public final SliderSetting optimalHeightDiff = this.add(new SliderSetting("OptimalHeight", -2.0, -5.0, 2.0, 0.5, () -> page.getValue() == Page.Tactical).setChinese("最佳高度差"));
    public final SliderSetting minCrystalRange = this.add(new SliderSetting("MinCrystalRange", 4.0, 2.0, 8.0, 0.5, () -> page.getValue() == Page.Tactical).setSuffix("格").setChinese("最小水晶距离"));
    public final SliderSetting maxCrystalRange = this.add(new SliderSetting("MaxCrystalRange", 6.0, 4.0, 12.0, 0.5, () -> page.getValue() == Page.Tactical).setSuffix("格").setChinese("最大水晶距离"));
    public final SliderSetting evasionThreshold = this.add(new SliderSetting("EvasionThreshold", 2.5, 1.0, 5.0, 0.5, () -> page.getValue() == Page.Tactical).setSuffix("格").setChinese("躲避阈值"));
    public final SliderSetting decisionInterval = this.add(new SliderSetting("DecisionInterval", 100.0, 50.0, 500.0, 10.0, () -> page.getValue() == Page.Tactical).setSuffix("ms").setChinese("决策间隔"));
    public final BooleanSetting dynamicCircling = this.add(new BooleanSetting("DynamicCircling", true, () -> page.getValue() == Page.Tactical).setChinese("动态环绕"));
    public final BooleanSetting useMicroMovements = this.add(new BooleanSetting("MicroMovements", true, () -> page.getValue() == Page.Tactical).setChinese("微调移动"));
    public final SliderSetting pathSearchRadius = this.add(new SliderSetting("SearchRadius", 15.0, 5.0, 30.0, 1.0, () -> page.getValue() == Page.Tactical).setSuffix("格").setChinese("路径搜索半径"));
    public final SliderSetting insideBlockSlowdown = this.add(new SliderSetting("InsideBlockSlow", 30.0, 0.0, 100.0, 5.0, () -> page.getValue() == Page.Tactical).setSuffix("%").setChinese("方块内减速"));
    public final BooleanSetting autoDisengage = this.add(new BooleanSetting("AutoDisengage", true, () -> page.getValue() == Page.Coordination).setChinese("自动脱离"));
    public final BooleanSetting enableSprintJump = this.add(new BooleanSetting("SprintJump", true, () -> page.getValue() == Page.Tactical).setChinese("奔跑跳跃"));
    public final SliderSetting jumpApproachRange = this.add(new SliderSetting("JumpRange", 8.0, 3.0, 15.0, 0.5, () -> page.getValue() == Page.Tactical).setSuffix("格").setChinese("跳跃接近范围"));
    public final BooleanSetting autoObstacleAvoid = this.add(new BooleanSetting("AvoidObstacles", true, () -> page.getValue() == Page.Tactical).setChinese("自动避障"));
    public final BooleanSetting enableStep = this.add(new BooleanSetting("EnableStep", true, () -> page.getValue() == Page.Tactical).setChinese("启用跨步"));
    public final SliderSetting healthRecoveryThreshold = this.add(new SliderSetting("RecoverHealth", 15.0, 10.0, 30.0, 1.0, () -> page.getValue() == Page.Coordination).setChinese("脱离回血阈值"));
    public final BooleanSetting showTacticalInfo = this.add(new BooleanSetting("ShowTacticalInfo", true, () -> page.getValue() == Page.Visual).setChinese("显示战术信息"));
    public final ColorSetting targetIndicatorColor = this.add(new ColorSetting("TargetColor", Color.CYAN, () -> page.getValue() == Page.Visual && showTacticalInfo.getValue()).setChinese("目标指示器颜色"));
    public final ColorSetting pathColor = this.add(new ColorSetting("PathColor", Color.GREEN, () -> page.getValue() == Page.Visual && showTacticalInfo.getValue()).setChinese("路径颜色"));
    public final BooleanSetting showPath = this.add(new BooleanSetting("ShowPath", true, () -> page.getValue() == Page.Visual && showTacticalInfo.getValue()).setChinese("显示路径"));

    public enum Page {
        Tactical,
        Coordination,
        Visual
    }

    public AutoPVPBot() {
        super("AutoPVPBot", Module.Category.Combat);
        this.setChinese("战斗辅助机器人+");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        currentTacticalTarget = null;
        isInCriticalMode = false;
        primaryTarget = null;
        lastTargetSwitch = 0;
        isInsideBlock = false;
        insideBlockDetectionTime = 0;
        shouldBeJumping = false;
        jumpEndTime = 0;
        isRecoveringHealth = false;
        recoveryEndTime = 0;
        currentAction = "启动中";
        isStepping = false;
        stepPositions = new ArrayList<>();
        stepIndex = 0;
        movementPath = new ArrayList<>();
        plannedPath = new ArrayList<>();
        currentPathIndex = 0;
        decisionTimer.reset();
        pathUpdateTimer.reset();
        lastTargetPos = null;
        isPathPlanning = false;
    }

    @Override
    public void onDisable() {
        currentTacticalTarget = null;
        primaryTarget = null;
        obstacleAvoidanceTarget = null;
        if (mc.options.jumpKey.isPressed()) mc.options.jumpKey.setPressed(false);
        if (mc.options.useKey.isPressed()) mc.options.useKey.setPressed(false);
        currentAction = "已禁用";
        movementPath = new ArrayList<>();
        plannedPath = new ArrayList<>();
    }

    @Override
    public void onRender3D(MatrixStack matrixStacks) {
        try {
            updateTacticalMovement();
            if (showPath.getValue() && showTacticalInfo.getValue()) {
                drawMovementPath(matrixStacks);
            }
        } catch (Exception e) {
            currentAction = "发生错误";
        }
    }

    @Override
    public void onRender2D(DrawContext drawContext, float tickDelta) {
        if (showTacticalInfo.getValue()) {
            int y = 5;
            drawContext.drawTextWithShadow(mc.textRenderer, "状态: " + currentAction, 5, y, Color.WHITE.getRGB());
            y += 12;

            if (primaryTarget != null && currentTacticalTarget != null) {
                String targetInfo = String.format("目标: %s | 高度差: %.1f | 距离: %.1f",
                        primaryTarget.getName().getString(),
                        mc.player.getPos().y - primaryTarget.getPos().y,
                        mc.player.distanceTo(primaryTarget));
                drawContext.drawTextWithShadow(mc.textRenderer, targetInfo, 5, y, targetIndicatorColor.getValue().getRGB());
                y += 12;
            }

            if (isInsideBlock) {
                drawContext.drawTextWithShadow(mc.textRenderer, String.format("方块内减速: %.0f%%", insideBlockSlowdown.getValue()), 5, y, Color.ORANGE.getRGB());
                y += 12;
            }

            if (isStepping) {
                drawContext.drawTextWithShadow(mc.textRenderer, "正在Step: " + stepIndex + "/" + stepPositions.size(), 5, y, Color.GREEN.getRGB());
            }
        }
    }

    @EventListener
    public void onMove(MoveEvent event) {
        if (!mc.player.isAlive() || mc.player.isFallFlying() || currentTacticalTarget == null) {
            return;
        }

        if (isStepping) {
            event.setX(0);
            event.setZ(0);
            return;
        }

        Vec3d playerPos = mc.player.getPos();
        double distanceToTarget = playerPos.distanceTo(currentTacticalTarget);

        if (distanceToTarget < 0.3) {
            event.setX(0);
            event.setZ(0);
            return;
        }

        Vec2f rotationVec = getRotationTo(
                new Vec3d(playerPos.x, playerPos.y, playerPos.z),
                new Vec3d(currentTacticalTarget.x, playerPos.y, currentTacticalTarget.z)
        );
        float yawRad = rotationVec.x / 180.0f * (float) Math.PI;

        double baseSpeed = 0.2873;
        double speedMultiplier = 1.0;

        if (isRecoveringHealth) speedMultiplier = 0.4;
        if (isInCriticalMode) speedMultiplier = 1.3;

        if (isInsideBlock && insideBlockSlowdown.getValue() > 0) {
            double slowdownFactor = (100.0 - insideBlockSlowdown.getValue()) / 100.0;
            speedMultiplier *= slowdownFactor;
        }

        double speed = Math.min(baseSpeed * speedMultiplier, distanceToTarget * 0.5);

        if (distanceToTarget < 1.0) {
            speed = Math.min(speed, distanceToTarget * 0.3);
        }

        double moveX = -Math.sin(yawRad) * speed;
        double moveZ = Math.cos(yawRad) * speed;

        event.setX(moveX);
        event.setZ(moveZ);
    }

    private void updateTacticalMovement() throws IOException {
        if (this.nullCheck()) {
            currentAction = "等待世界加载";
            return;
        }

        updateInternalStates();
        updateInsideBlockDetection();
        updateJumpKeyState();
        updateStepMovement();

        if (isStepping) {
            return;
        }

        if (autoDisengage.getValue() && shouldEmergencyDisengage()) {
            currentAction = "紧急脱离";
            if (mc.player.getHealth() < healthRecoveryThreshold.getValue() && hasGoldenApple()) {
                isRecoveringHealth = true;
                recoveryEndTime = System.currentTimeMillis() + 3000;
                useGoldenApple();
                currentAction = "紧急脱离 - 回血中";
            }
            executeEmergencyDisengage();
            return;
        }

        if (isRecoveringHealth) {
            currentAction = "回血恢复中";
            executeHealthRecoveryMovement();
            return;
        }

        updatePrimaryTarget();

        if (primaryTarget == null) {
            currentTacticalTarget = null;
            plannedPath.clear();
            currentPathIndex = 0;
            currentAction = "等待目标";
            return;
        }

        Vec3d tacticalPos = calculateOptimalPosition(primaryTarget);

        if (tacticalPos == null) {
            currentAction = "无法计算战术位置";
            return;
        }

        boolean targetChanged = lastTargetPos == null ||
                tacticalPos.distanceTo(lastTargetPos) > 1.0;

        if (targetChanged || plannedPath.isEmpty() || currentPathIndex >= plannedPath.size()) {
            lastTargetPos = tacticalPos;
            currentTacticalTarget = tacticalPos;

            if (!isPathPlanning && pathPlanningTimer.passedMs(500)) {
                isPathPlanning = true;
                new Thread(() -> {
                    try {
                        plannedPath = findPath(mc.player.getPos(), tacticalPos);
                        currentPathIndex = 0;
                        CommandManager.sendMessage("路径规划完成，找到 " + plannedPath.size() + " 个路径点");
                        if (!plannedPath.isEmpty()) {
                            CommandManager.sendMessage("起点: " + plannedPath.get(0));
                            CommandManager.sendMessage("终点: " + plannedPath.get(plannedPath.size() - 1));
                        }
                    } catch (Exception e) {
                        plannedPath.clear();
                        CommandManager.sendMessage("路径规划出错: " + e.getMessage());
                    }
                    isPathPlanning = false;
                }).start();
                pathPlanningTimer.reset();
            }
        }

        if (!plannedPath.isEmpty() && currentPathIndex < plannedPath.size()) {
            currentAction = "沿路径移动 (" + (currentPathIndex + 1) + "/" + plannedPath.size() + ")";
            followPlannedPath();
        } else if (currentTacticalTarget != null) {
            currentAction = "直接移动";
            navigateToPosition(currentTacticalTarget);
        }
    }

    private void drawMovementPath(MatrixStack matrixStack) {
        if (mc.player == null || mc.world == null || !showPath.getValue()) return;

        Vec3d cameraPos = mc.gameRenderer.getCamera().getPos();

        matrixStack.push();
        matrixStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

        Color color = pathColor.getValue();

        if (!plannedPath.isEmpty() && currentPathIndex < plannedPath.size()) {

            for (int i = currentPathIndex; i < plannedPath.size() - 1; i++) {
                Vec3d start = plannedPath.get(i);
                Vec3d end = plannedPath.get(i + 1);
                Render3DUtil.drawLine(start, end, color, 2.0f);
            }

            if (currentPathIndex < plannedPath.size()) {
                Vec3d target = currentTacticalTarget;
                drawTargetBox(target, color);
            }

            if (!plannedPath.isEmpty()) {
                Vec3d finalTarget = plannedPath.get(plannedPath.size() - 1);
                drawTargetBox(finalTarget, Color.RED);
            }
        }

        if (currentTacticalTarget != null) {
            drawTargetBox(currentTacticalTarget, Color.YELLOW);
        }

        if (isStepping && !stepPositions.isEmpty()) {
            drawStepPath();
        }

        matrixStack.pop();
    }

    private void drawTargetBox(Vec3d target, Color color) {
        double size = 0.3;
        Vec3d min = target.subtract(size, size, size);
        Vec3d max = target.add(size, size, size);

        Render3DUtil.drawLine(min, new Vec3d(max.x, min.y, min.z), color, 2.0f);
        Render3DUtil.drawLine(min, new Vec3d(min.x, max.y, min.z), color, 2.0f);
        Render3DUtil.drawLine(min, new Vec3d(min.x, min.y, max.z), color, 2.0f);
        Render3DUtil.drawLine(max, new Vec3d(min.x, max.y, max.z), color, 2.0f);
        Render3DUtil.drawLine(max, new Vec3d(max.x, min.y, max.z), color, 2.0f);
        Render3DUtil.drawLine(max, new Vec3d(max.x, max.y, min.z), color, 2.0f);
        Render3DUtil.drawLine(new Vec3d(min.x, max.y, min.z), new Vec3d(max.x, max.y, min.z), color, 2.0f);
        Render3DUtil.drawLine(new Vec3d(min.x, max.y, min.z), new Vec3d(min.x, max.y, max.z), color, 2.0f);
        Render3DUtil.drawLine(new Vec3d(max.x, min.y, min.z), new Vec3d(max.x, max.y, min.z), color, 2.0f);
        Render3DUtil.drawLine(new Vec3d(max.x, min.y, min.z), new Vec3d(max.x, min.y, max.z), color, 2.0f);
        Render3DUtil.drawLine(new Vec3d(min.x, min.y, max.z), new Vec3d(max.x, min.y, max.z), color, 2.0f);
        Render3DUtil.drawLine(new Vec3d(min.x, min.y, max.z), new Vec3d(min.x, max.y, max.z), color, 2.0f);
    }

    private void drawStepPath() {
        Color stepColor = new Color(0, 255, 0, 150);

        for (int i = 0; i < stepPositions.size() - 1; i++) {
            Vec3d start = stepPositions.get(i);
            Vec3d end = stepPositions.get(i + 1);
            Render3DUtil.drawLine(start, end, stepColor, 2.0f);
        }
    }

    private List<Vec3d> findPath(Vec3d start, Vec3d goal) {
        List<Vec3d> path = new ArrayList<>();

        if (start == null || goal == null || mc.world == null) {
            return path;
        }

        try {
            BlockPos startPos = new BlockPosX(Math.floor(start.x), Math.floor(start.y), Math.floor(start.z));
            BlockPos goalPos = new BlockPosX(Math.floor(goal.x), Math.floor(goal.y), Math.floor(goal.z));

            if (startPos.equals(goalPos)) {
                path.add(start);
                path.add(goal);
                return path;
            }

            PriorityQueue<AStarNode> openSet = new PriorityQueue<>(Comparator.comparingDouble(n -> n.fCost));
            Map<BlockPos, BlockPos> cameFrom = new HashMap<>();
            Map<BlockPos, Double> gScore = new HashMap<>();
            Map<BlockPos, Double> fScore = new HashMap<>();

            gScore.put(startPos, 0.0);
            fScore.put(startPos, heuristic(startPos, goalPos));
            openSet.add(new AStarNode(startPos, fScore.get(startPos)));

            int maxIterations = 500;
            int iterations = 0;

            while (!openSet.isEmpty() && iterations < maxIterations) {
                iterations++;

                AStarNode current = openSet.poll();
                BlockPos currentPos = current.pos;

                if (currentPos.getManhattanDistance(goalPos) <= 3) {
                    return reconstructAStarPath(cameFrom, currentPos, start, goal);
                }

                List<BlockPos> neighbors = getAStarNeighbors(currentPos);

                for (BlockPos neighbor : neighbors) {
                    double tentativeG = gScore.getOrDefault(currentPos, Double.MAX_VALUE) +
                            distanceBetween(currentPos, neighbor);

                    if (tentativeG < gScore.getOrDefault(neighbor, Double.MAX_VALUE)) {
                        cameFrom.put(neighbor, currentPos);
                        gScore.put(neighbor, tentativeG);

                        double fValue = tentativeG + heuristic(neighbor, goalPos);
                        fScore.put(neighbor, fValue);

                        if (!openSetContains(openSet, neighbor)) {
                            openSet.add(new AStarNode(neighbor, fValue));
                        }
                    }
                }
            }

            CommandManager.sendMessage("[AutoPVPBot] A*算法未能找到路径，使用直线路径");
            return createStraightPath(start, goal);

        } catch (Exception e) {
            CommandManager.sendMessage("[AutoPVPBot] 路径规划异常: " + e.getMessage());
            e.printStackTrace();
            return createStraightPath(start, goal);
        }
    }

    private List<Vec3d> reconstructAStarPath(Map<BlockPos, BlockPos> cameFrom, BlockPos current, Vec3d start, Vec3d goal) {
        List<BlockPos> totalPath = new ArrayList<>();
        totalPath.add(current);

        while (cameFrom.containsKey(current)) {
            current = cameFrom.get(current);
            totalPath.add(0, current);
        }

        List<Vec3d> path = new ArrayList<>();
        for (BlockPos pos : totalPath) {
            path.add(new Vec3d(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5));
        }

        if (!path.isEmpty()) {
            path.set(0, start);
            path.add(goal);
        }

        return simplifyPath(path);
    }

    private List<Vec3d> simplifyPath(List<Vec3d> path) {
        if (path.size() <= 2) {
            return new ArrayList<>(path);
        }

        List<Vec3d> simplified = new ArrayList<>();
        simplified.add(path.get(0));

        for (int i = 1; i < path.size() - 1; i++) {
            Vec3d prev = simplified.get(simplified.size() - 1);
            Vec3d current = path.get(i);
            Vec3d next = path.get(i + 1);

            if (!hasDirectLineOfSight(prev, next)) {
                simplified.add(current);
            }
        }

        simplified.add(path.get(path.size() - 1));
        return simplified;
    }

    private List<Vec3d> createStraightPath(Vec3d start, Vec3d goal) {
        List<Vec3d> path = new ArrayList<>();
        path.add(start);

        Vec3d direction = goal.subtract(start);
        double distance = direction.length();

        if (distance > 3.0) {
            Vec3d mid1 = start.add(direction.multiply(1.0/3.0));
            mid1 = new Vec3d(mid1.x, Math.max(start.y, goal.y) - 0.5, mid1.z);
            path.add(mid1);

            Vec3d mid2 = start.add(direction.multiply(2.0/3.0));
            mid2 = new Vec3d(mid2.x, Math.max(start.y, goal.y) - 0.5, mid2.z);
            path.add(mid2);
        } else if (distance > 1.5) {
            Vec3d mid = start.add(direction.multiply(0.5));
            mid = new Vec3d(mid.x, Math.max(start.y, goal.y) - 0.5, mid.z);
            path.add(mid);
        }

        path.add(goal);
        return path;
    }

    private List<BlockPos> getAStarNeighbors(BlockPos pos) {
        List<BlockPos> neighbors = new ArrayList<>();
        int[][] directions = {{1,0,0}, {-1,0,0}, {0,0,1}, {0,0,-1}};

        for (int[] dir : directions) {
            int dx = dir[0];
            int dz = dir[2];

            BlockPos horizontal = pos.add(dx, 0, dz);
            if (isPositionWalkableForAStar(horizontal)) {
                neighbors.add(horizontal);
            }

            BlockPos above = pos.add(dx, 1, dz);
            if (isPositionWalkableForAStar(above)) {
                neighbors.add(above);
            }

            BlockPos below = pos.add(dx, -1, dz);
            if (isPositionWalkableForAStar(below)) {
                neighbors.add(below);
            }
        }
        return neighbors;
    }

    private boolean isPositionWalkableForAStar(BlockPos pos) {
        if (mc.world == null || mc.player == null) return false;

        Vec3d playerPos = mc.player.getPos();
        double distance = Math.sqrt(
                Math.pow(pos.getX() - playerPos.x, 2) +
                        Math.pow(pos.getY() - playerPos.y, 2) +
                        Math.pow(pos.getZ() - playerPos.z, 2)
        );

        if (distance > pathSearchRadius.getValue()) {
            return false;
        }

        BlockPos below = pos.down();
        if (mc.world.getBlockState(below).isAir() ||
                !mc.world.getBlockState(below).isSolidBlock(mc.world, below)) {
            return false;
        }

        if (!mc.world.getBlockState(pos).isAir()) {
            return false;
        }

        BlockPos headPos = pos.up();
        if (!mc.world.getBlockState(headPos).isAir()) {
            return false;
        }

        return true;
    }

    private boolean openSetContains(PriorityQueue<AStarNode> openSet, BlockPos pos) {
        for (AStarNode node : openSet) {
            if (node.pos.equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private double heuristic(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) +
                Math.abs(a.getY() - b.getY()) +
                Math.abs(a.getZ() - b.getZ());
    }

    private double distanceBetween(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx*dx + dy*dy + dz*dz);
    }

    private boolean hasDirectLineOfSight(Vec3d from, Vec3d to) {
        Vec3d direction = to.subtract(from);
        double distance = direction.length();
        direction = direction.normalize();

        int steps = (int) (distance / 0.5);
        for (int i = 0; i <= steps; i++) {
            Vec3d point = from.add(direction.multiply(i * 0.5));
            BlockPos blockPos = new BlockPosX(point.x, point.y, point.z);

            if (!isPositionWalkableForAStar(blockPos)) {
                return false;
            }
        }
        return true;
    }

    private void followPlannedPath() {
        if (currentPathIndex >= plannedPath.size() || plannedPath.isEmpty()) {
            return;
        }

        Vec3d nextWaypoint = plannedPath.get(currentPathIndex);
        Vec3d playerPos = mc.player.getPos();
        double distanceToWaypoint = playerPos.distanceTo(nextWaypoint);

        if (distanceToWaypoint < 0.3) {
            currentPathIndex++;
            if (currentPathIndex >= plannedPath.size()) {
                currentAction = "到达目标";
                return;
            }
            nextWaypoint = plannedPath.get(currentPathIndex);
        }

        if (distanceToWaypoint > 1.0 && stuckTimer.passedMs(3000)) {
            currentAction = "检测到卡顿，重新规划路径";
            plannedPath = findPath(playerPos, currentTacticalTarget);
            currentPathIndex = 0;
            stuckTimer.reset();
            return;
        }

        if (currentPathIndex + 2 < plannedPath.size()) {
            Vec3d skipWaypoint = plannedPath.get(currentPathIndex + 2);
            if (hasDirectLineOfSight(playerPos, skipWaypoint)) {
                currentPathIndex += 2;
                nextWaypoint = plannedPath.get(currentPathIndex);
                currentAction = "跳过中间点";
            }
        }

        navigateToPositionSmooth(nextWaypoint);
    }

    private void navigateToPositionSmooth(Vec3d target) {
        currentTacticalTarget = target;

        Vec3d playerPos = mc.player.getPos();
        Vec3d horizontalDiff = new Vec3d(target.x - playerPos.x, 0, target.z - playerPos.z);
        double horizontalDistance = horizontalDiff.length();

        if (target.y > playerPos.y + 0.5 && mc.player.isOnGround()) {
            shouldBeJumping = true;
            jumpEndTime = System.currentTimeMillis() + 250;
        }

        currentAction = String.format("移动中 | 距离: %.1f | 高度差: %.1f",
                playerPos.distanceTo(target), target.y - playerPos.y);
    }

    private void navigateToPosition(Vec3d target) {
        currentTacticalTarget = target;
    }

    private void updateInternalStates() {
        if (jumpCooldown > 0) jumpCooldown--;

        if (isInCriticalMode && System.currentTimeMillis() > criticalModeEndTime) {
            isInCriticalMode = false;
        }

        if (isRecoveringHealth && System.currentTimeMillis() > recoveryEndTime) {
            isRecoveringHealth = false;
            if (mc.options.useKey.isPressed()) {
                mc.options.useKey.setPressed(false);
            }
        }

        if (shouldBeJumping && System.currentTimeMillis() > jumpEndTime) {
            shouldBeJumping = false;
        }
    }

    private void updateInsideBlockDetection() {
        boolean currentlyInside = checkInsideObsidian();

        if (currentlyInside && !isInsideBlock) {
            isInsideBlock = true;
            insideBlockDetectionTime = System.currentTimeMillis();
        } else if (!currentlyInside && isInsideBlock) {
            if (System.currentTimeMillis() - insideBlockDetectionTime > 1000) {
                isInsideBlock = false;
            }
        }
    }

    private boolean checkInsideObsidian() {
        if (mc.player == null || mc.world == null) return false;

        Vec3d playerPos = mc.player.getPos();
        BlockPos centerBlock = new BlockPosX(playerPos.x, playerPos.y, playerPos.z);

        for (int x = -1; x <= 1; x++) {
            for (int y = 0; y <= 2; y++) {
                for (int z = -1; z <= 1; z++) {
                    BlockPos checkPos = centerBlock.add(x, y, z);
                    if (mc.world.getBlockState(checkPos).getBlock() == Blocks.OBSIDIAN) {
                        double distX = Math.abs(playerPos.x - (checkPos.getX() + 0.5));
                        double distZ = Math.abs(playerPos.z - (checkPos.getZ() + 0.5));
                        if (distX < 0.8 && distZ < 0.8) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private void updateJumpKeyState() {
        boolean wantToJump = shouldBeJumping && !isInsideBlock && mc.player.isOnGround();

        if (mc.options.jumpKey.isPressed() != wantToJump) {
            mc.options.jumpKey.setPressed(wantToJump);
        }
    }

    private void updateStepMovement() {
        if (!isStepping || stepPositions.isEmpty()) return;

        if (stepTimer.passedMs(50)) {
            if (stepIndex >= stepPositions.size()) {
                isStepping = false;
                stepPositions.clear();
                stepIndex = 0;
                return;
            }

            Vec3d stepPos = stepPositions.get(stepIndex);
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                    stepPos.x, stepPos.y, stepPos.z, false));

            stepIndex++;
            stepTimer.reset();
        }
    }

    private void updatePrimaryTarget() {
        PlayerEntity closest = null;
        double closestDist = Double.MAX_VALUE;

        for (PlayerEntity enemy : CombatUtil.getEnemies(50)) {
            if (enemy == null || !enemy.isAlive()) continue;

            double dist = mc.player.distanceTo(enemy);
            if (dist < closestDist) {
                closestDist = dist;
                closest = enemy;
            }
        }

        if (closest != primaryTarget && System.currentTimeMillis() - lastTargetSwitch > 1000) {
            primaryTarget = closest;
            lastTargetSwitch = System.currentTimeMillis();
        }
    }

    private Vec3d calculateOptimalPosition(PlayerEntity target) {
        Vec3d myPos = mc.player.getPos();
        Vec3d targetPos = target.getPos();
        double currentHeightDiff = myPos.y - targetPos.y;

        double desiredHeightDiff = optimalHeightDiff.getValue();
        if (Math.abs(currentHeightDiff - desiredHeightDiff) > 0.5) {
            Vec3d heightAdjustedPos = adjustPositionForHeight(targetPos, desiredHeightDiff);
            if (heightAdjustedPos != null && isValidPosition(heightAdjustedPos)) {
                return heightAdjustedPos;
            }
        }

        double currentDistance = myPos.distanceTo(targetPos);
        if (currentDistance < minCrystalRange.getValue() || currentDistance > maxCrystalRange.getValue()) {
            Vec3d distanceAdjustedPos = adjustPositionForDistance(targetPos,
                    (minCrystalRange.getValue() + maxCrystalRange.getValue()) / 2.0);
            if (isValidPosition(distanceAdjustedPos)) {
                return distanceAdjustedPos;
            }
        }

        if (dynamicCircling.getValue()) {
            Vec3d circlingPos = calculateCirclingPosition(targetPos, myPos);
            if (isValidPosition(circlingPos)) {
                return circlingPos;
            }
        }

        return addMicroMovement(myPos);
    }

    private Vec3d adjustPositionForHeight(Vec3d targetPos, double desiredHeightDiff) {
        Vec3d myPos = mc.player.getPos();
        double targetY = targetPos.y + desiredHeightDiff;

        for (int i = 0; i < 10; i++) {
            double angle = (i * Math.PI * 2) / 10;
            double radius = (minCrystalRange.getValue() + maxCrystalRange.getValue()) / 2.0;

            double x = targetPos.x + Math.cos(angle) * radius;
            double z = targetPos.z + Math.sin(angle) * radius;

            BlockPos testPos = new BlockPosX(x, targetY, z);
            if (isPositionWalkable(testPos)) {
                return new Vec3d(x, targetY, z);
            }
        }
        return new Vec3d(myPos.x, targetY, myPos.z);
    }

    private Vec3d adjustPositionForDistance(Vec3d targetPos, double desiredDistance) {
        Vec3d myPos = mc.player.getPos();
        Vec3d direction = myPos.subtract(targetPos).normalize();

        if (direction.lengthSquared() < 0.001) {
            direction = new Vec3d(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5).normalize();
        }
        return targetPos.add(direction.multiply(desiredDistance));
    }

    private Vec3d calculateCirclingPosition(Vec3d targetPos, Vec3d myPos) {
        double angle = System.currentTimeMillis() % 6283 / 1000.0;
        double radius = (minCrystalRange.getValue() + maxCrystalRange.getValue()) / 2.0;

        radius += (random.nextDouble() - 0.5) * 0.5;
        angle += (random.nextDouble() - 0.5) * 0.2;

        double x = targetPos.x + Math.cos(angle) * radius;
        double z = targetPos.z + Math.sin(angle) * radius;
        double y = myPos.y;

        return new Vec3d(x, y, z);
    }

    private Vec3d addMicroMovement(Vec3d basePos) {
        if (!useMicroMovements.getValue()) {
            return basePos;
        }

        double microX = (random.nextDouble() - 0.5) * 0.3;
        double microZ = (random.nextDouble() - 0.5) * 0.3;

        return new Vec3d(basePos.x + microX, basePos.y, basePos.z + microZ);
    }

    private boolean isValidPosition(Vec3d pos) {
        if (pos == null) return false;

        BlockPos blockPos = new BlockPosX(pos.x, pos.y, pos.z);
        if (mc.world.getBlockState(blockPos).getBlock() == Blocks.WATER ||
                mc.world.getBlockState(blockPos).getBlock() == Blocks.LAVA) {
            return false;
        }

        return isPositionWalkable(blockPos);
    }

    private boolean isPositionWalkable(BlockPos pos) {
        if (mc.world.getBlockState(pos.down()).isAir()) {
            return false;
        }

        if (!mc.world.getBlockState(pos).isAir() || !mc.world.getBlockState(pos.up()).isAir()) {
            return false;
        }

        return true;
    }

    private boolean shouldEmergencyDisengage() {
        if (mc.player.getHealth() <= 6.0f) return true;
        if (isTotemActivated()) return true;
        if (detectImmediateCrystalThreat()) return true;
        return false;
    }

    private void executeEmergencyDisengage() {
        isInCriticalMode = true;
        criticalModeEndTime = System.currentTimeMillis() + 5000;

        if (primaryTarget != null) {
            Vec3d awayDirection = mc.player.getPos().subtract(primaryTarget.getPos()).normalize();
            if (awayDirection.lengthSquared() < 0.001) {
                awayDirection = new Vec3d(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5).normalize();
            }

            currentTacticalTarget = mc.player.getPos().add(awayDirection.multiply(10));
            navigateToPosition(currentTacticalTarget);
        }
    }

    private boolean hasGoldenApple() {
        for (int i = 0; i < 36; i++) {
            net.minecraft.item.ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() == Items.GOLDEN_APPLE ||
                    stack.getItem() == Items.ENCHANTED_GOLDEN_APPLE) {
                return true;
            }
        }
        return false;
    }

    private void useGoldenApple() {
        for (int i = 0; i < 9; i++) {
            net.minecraft.item.ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() == Items.GOLDEN_APPLE ||
                    stack.getItem() == Items.ENCHANTED_GOLDEN_APPLE) {
                mc.player.getInventory().selectedSlot = i;
                mc.options.useKey.setPressed(true);
                return;
            }
        }
    }

    private void executeHealthRecoveryMovement() {
        if (primaryTarget != null) {
            Vec3d awayDir = mc.player.getPos().subtract(primaryTarget.getPos()).normalize();
            Vec3d retreatPos = mc.player.getPos().add(awayDir.multiply(5.0));
            navigateToPosition(retreatPos);
        }
    }

    private boolean isTotemActivated() {
        return mc.player.getActiveStatusEffects().size() > 0 &&
                mc.player.getHealth() <= 1.0f;
    }

    private boolean detectImmediateCrystalThreat() {
        Vec3d playerPos = mc.player.getPos();
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity) {
                if (entity.getPos().distanceTo(playerPos) < 6.0) {
                    return true;
                }
            }
        }
        return false;
    }

    private ObstacleInfo detectObstacleInPath(Vec3d from, Vec3d to) {
        Vec3d direction = to.subtract(from).normalize();
        double distance = from.distanceTo(to);
        int steps = (int) (distance / 0.5);

        for (int i = 1; i <= steps && i <= 20; i++) {
            Vec3d checkPos = from.add(direction.multiply(i * 0.5));
            BlockPos center = new BlockPosX(checkPos.x, checkPos.y, checkPos.z);

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 2; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos check = center.add(dx, dy, dz);
                        if (!mc.world.getBlockState(check).isAir()) {
                            int height = 1;
                            while (height < 3 && !mc.world.getBlockState(check.up(height)).isAir()) {
                                height++;
                            }
                            return new ObstacleInfo(checkPos, height, check);
                        }
                    }
                }
            }
        }
        return null;
    }

    private void performStepOverObstacle(ObstacleInfo obstacle) {
        isStepping = true;
        stepPositions.clear();
        stepIndex = 0;

        Vec3d playerPos = mc.player.getPos();

        if (obstacle.height == 1.0) {
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.42, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.753, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 1.0, playerPos.z));
        } else if (obstacle.height == 2.0) {
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.42, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.78, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.63, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.51, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 0.9, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 1.21, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 1.45, playerPos.z));
            stepPositions.add(new Vec3d(playerPos.x, playerPos.y + 1.43, playerPos.z));
        }

        stepTimer.reset();
    }

    private Vec3d calculateSmartAvoidanceDirection(Vec3d playerPos, ObstacleInfo obstacle) {
        Vec3d toObstacle = obstacle.position.subtract(playerPos).normalize();
        toObstacle = new Vec3d(toObstacle.x, 0, toObstacle.z).normalize();

        List<Vec3d> testDirections = new ArrayList<>();
        testDirections.add(new Vec3d(-toObstacle.z, 0, toObstacle.x));
        testDirections.add(new Vec3d(toObstacle.z, 0, -toObstacle.x));
        testDirections.add(new Vec3d(toObstacle.z * 0.7 + toObstacle.x * 0.7, 0, -toObstacle.x * 0.7 + toObstacle.z * 0.7));
        testDirections.add(new Vec3d(-toObstacle.z * 0.7 + toObstacle.x * 0.7, 0, toObstacle.x * 0.7 + toObstacle.z * 0.7));

        Vec3d bestDirection = testDirections.get(0);
        double bestScore = -Double.MAX_VALUE;

        for (Vec3d dir : testDirections) {
            double score = evaluateDirectionScore(dir, playerPos, obstacle);
            if (score > bestScore) {
                bestScore = score;
                bestDirection = dir;
            }
        }

        return bestDirection.normalize();
    }

    private double evaluateDirectionScore(Vec3d direction, Vec3d playerPos, ObstacleInfo obstacle) {
        Vec3d testPos = playerPos.add(direction.multiply(5.0));
        double score = 0;

        int playerCount = countNearbyPlayers(testPos, 8.0);
        score -= playerCount * 2.0;

        BlockPos testBlockPos = new BlockPosX(testPos.x, testPos.y, testPos.z);
        if (isPositionWalkable(testBlockPos)) {
            score += 5.0;
        }

        if (hasClearPathToTarget(testPos, currentTacticalTarget)) {
            score += 3.0;
        }

        double distanceToObstacle = testPos.distanceTo(obstacle.position);
        if (distanceToObstacle > 3.0) {
            score += 1.0;
        }

        return score;
    }

    private boolean hasClearPathToTarget(Vec3d from, Vec3d to) {
        if (to == null) return false;

        Vec3d direction = to.subtract(from).normalize();
        double distance = from.distanceTo(to);
        int steps = (int) (distance / 0.5);

        for (int i = 1; i <= steps && i <= 15; i++) {
            Vec3d checkPos = from.add(direction.multiply(i * 0.5));
            BlockPos blockPos = new BlockPosX(checkPos.x, checkPos.y, checkPos.z);

            if (!mc.world.getBlockState(blockPos).isAir()) {
                return false;
            }
        }
        return true;
    }

    private int countNearbyPlayers(Vec3d position, double radius) {
        int count = 0;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player != mc.player && player.getPos().distanceTo(position) < radius) {
                count++;
            }
        }
        return count;
    }

    private Vec2f getRotationTo(Vec3d from, Vec3d to) {
        double diffX = to.x - from.x;
        double diffY = to.y - from.y;
        double diffZ = to.z - from.z;

        double diffXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float yaw = (float) Math.toDegrees(Math.atan2(diffZ, diffX)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(diffY, diffXZ));

        return new Vec2f(yaw, pitch);
    }

    class AStarNode {
        BlockPos pos;
        double fCost;

        AStarNode(BlockPos pos, double fCost) {
            this.pos = pos;
            this.fCost = fCost;
        }
    }
}

class ObstacleInfo {
    public Vec3d position;
    public int height;
    public BlockPos blockPos;

    public ObstacleInfo(Vec3d pos, int h, BlockPos bp) {
        position = pos;
        height = h;
        blockPos = bp;
    }
}