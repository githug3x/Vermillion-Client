package dev.speedom.vermillion.api.utils.render;

import java.awt.Color;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/**
 * 带淡出效果的方块高亮记录（移植自 Lalahack）。
 */
public class FadingBlockHighlight {
    public final BlockPos blockPos;
    public final Box box;
    public final Color color;
    public final Color lineColor;
    public final float amount;
    public final boolean flagValue;
    private final long timeValue;
    private final long fadeDuration;

    public FadingBlockHighlight(BlockPos blockPos, Box box, Color color, Color lineColor, float amount, boolean flagValue, long time, long fadeDuration) {
        this.blockPos = blockPos;
        this.box = box;
        this.color = color;
        this.lineColor = lineColor;
        this.amount = amount;
        this.flagValue = flagValue;
        this.timeValue = time;
        this.fadeDuration = fadeDuration;
    }

    public boolean isExpired(long time) {
        return this.fadeDuration <= 0L || this.timeValue + this.fadeDuration < time;
    }

    public Color applyFade(Color source, long time) {
        if (this.fadeDuration <= 0L) {
            return source;
        }
        float alpha = (float) source.getAlpha();
        int newAlpha = (int) Math.max(0.0F, Math.min(alpha, alpha / (float) this.fadeDuration * (float) (this.timeValue + this.fadeDuration - time)));
        return new Color(source.getRed(), source.getGreen(), source.getBlue(), newAlpha);
    }
}
