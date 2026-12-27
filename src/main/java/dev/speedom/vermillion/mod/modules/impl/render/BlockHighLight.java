package dev.speedom.vermillion.mod.modules.impl.render;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.BlockOutlineEvent;
import dev.speedom.vermillion.api.utils.render.BoxInterpolator;
import dev.speedom.vermillion.api.utils.render.FadingBlockHighlight;
import dev.speedom.vermillion.api.utils.render.Render3DUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.player.SpeedMine;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;

/**
 * 方块描边高亮（移植自 Lalahack BlockHighlightModule）。
 */
public class BlockHighLight extends Module {
    public static BlockHighLight INSTANCE;

    private final ColorSetting box = this.add(new ColorSetting("Box", new Color(255, 255, 255, 16)));
    private final ColorSetting line = this.add(new ColorSetting("Line", new Color(248, 239, 239, 255)));
    private final SliderSetting width = this.add(new SliderSetting("Width", 1.2, 0.0, 2.0, 0.1));
    private final BooleanSetting depth = this.add(new BooleanSetting("Depth", false));
    private final BooleanSetting fade = this.add(new BooleanSetting("Fade", true));
    private final SliderSetting time = this.add(new SliderSetting("Time", 500.0, 0.0, 1000.0, 1.0,
            () -> this.fade.getValue()).setSuffix("ms"));
    private final BooleanSetting animation = this.add(new BooleanSetting("Animation", true));
    private final SliderSetting speed = this.add(new SliderSetting("Speed", 1.0, 0.0, 1.0, 0.01,
            () -> this.animation.getValue()));

    private final BoxInterpolator boxInterpolator = new BoxInterpolator();
    private final List<FadingBlockHighlight> highlights = new ArrayList<>();
    private Block highlightBlock;
    private long lastFrameTime;

    public BlockHighLight() {
        super("BlockHighLight", Module.Category.Render);
        this.setChinese("方块描边");
        INSTANCE = this;
    }

    @Override
    public String getInfo() {
        return this.highlightBlock != null ? this.highlightBlock.getName().getString() : null;
    }

    @Override
    public void onDisable() {
        this.highlightBlock = null;
        this.highlights.clear();
    }

    @EventListener
    public void onBlockOutline(BlockOutlineEvent event) {
        event.cancel();
    }

    @Override
    public void onRender3D(MatrixStack matrixStack) {
        if (nullCheck()) {
            return;
        }
        long nowNanos = System.nanoTime();
        float delta = this.lastFrameTime == 0L ? 0.0F : Math.min((float) (nowNanos - this.lastFrameTime) * 1.0E-9F, 0.25F);
        this.lastFrameTime = nowNanos;
        this.boxInterpolator.updateInterpolation(this.speed.getValueFloat() * 20.0F, delta);
        long now = System.currentTimeMillis();
        this.highlights.removeIf(highlight -> highlight.isExpired(now));

        BlockPos pos = this.getTargetBlockPos();
        if (pos == null) {
            this.highlightBlock = null;
            this.renderHighlights(matrixStack, now);
            return;
        }
        if (pos.equals(BlockPos.ofFloored(mc.getEntityRenderDispatcher().camera.getPos()))) {
            this.renderHighlights(matrixStack, now);
            return;
        }
        BlockPos speedMinePos = SpeedMine.getTargetBlockPos();
        if (speedMinePos != null && speedMinePos.equals(pos)) {
            this.renderHighlights(matrixStack, now);
            return;
        }
        BlockState state = mc.world.getBlockState(pos);
        VoxelShape shape = state.getOutlineShape(mc.world, pos);
        this.highlightBlock = state.getBlock();
        if (shape.isEmpty()) {
            this.renderHighlights(matrixStack, now);
            return;
        }
        Box box = shape.getBoundingBox().offset(pos.getX(), pos.getY(), pos.getZ());
        this.boxInterpolator.setTargetBox(box, false);
        if (this.fade.getValue()) {
            this.highlights.removeIf(highlight -> pos.equals(highlight.blockPos));
            Box renderBox = this.animation.getValue() ? this.boxInterpolator.createBox() : box;
            this.highlights.add(new FadingBlockHighlight(pos, renderBox, this.box.getValue(), this.line.getValue(),
                    this.width.getValueFloat(), this.depth.getValue(), now, (long) this.time.getValue()));
        } else if (this.animation.getValue()) {
            this.renderBox(matrixStack, this.boxInterpolator.createBox(), this.box.getValue(), this.line.getValue(),
                    this.width.getValueFloat(), this.depth.getValue());
        } else {
            this.renderBox(matrixStack, box, this.box.getValue(), this.line.getValue(),
                    this.width.getValueFloat(), this.depth.getValue());
        }
        this.renderHighlights(matrixStack, now);
    }

    private void renderHighlights(MatrixStack matrixStack, long now) {
        for (FadingBlockHighlight highlight : this.highlights) {
            Color fill = highlight.applyFade(highlight.color, now);
            Color outline = highlight.applyFade(highlight.lineColor, now);
            this.renderBox(matrixStack, highlight.box, fill, outline, highlight.amount, highlight.flagValue);
        }
    }

    private void renderBox(MatrixStack matrixStack, Box box, Color fill, Color outline, float lineWidth, boolean keepDepth) {
        Render3DUtil.drawFill(matrixStack, box, fill, keepDepth);
        Render3DUtil.drawBox(matrixStack, box, outline, lineWidth, keepDepth);
    }

    private BlockPos getTargetBlockPos() {
        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
            return mc.crosshairTarget instanceof BlockHitResult hit ? hit.getBlockPos() : null;
        }
        return null;
    }
}
