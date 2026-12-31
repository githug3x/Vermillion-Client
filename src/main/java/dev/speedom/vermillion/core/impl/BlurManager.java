/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.util.Identifier
 */
package dev.speedom.vermillion.core.impl;

import dev.speedom.vermillion.api.utils.Wrapper;
import net.minecraft.util.Identifier;
import org.ladysnake.satin.api.managed.ManagedShaderEffect;
import org.ladysnake.satin.api.managed.ShaderEffectManager;

public class BlurManager
implements Wrapper {
    public static final ManagedShaderEffect BLUR = ShaderEffectManager.getInstance().manage(Identifier.of((String)"shaders/post/blurarea.json"));
    public static final ManagedShaderEffect LIQUID_GLASS = ShaderEffectManager.getInstance().manage(Identifier.of((String)"shaders/post/liquidglass.json"));

    public void applyBlur(float radius, float startX, float startY, float width, float height) {
        float factor = (float)mc.getWindow().getScaleFactor() / 2.0f;
        BLUR.setUniformValue("Radius", radius);
        BLUR.setUniformValue("BlurXY", startX * factor, (float)mc.getWindow().getHeight() / 2.0f - (startY + height) * factor);
        BLUR.setUniformValue("BlurCoord", width * factor, height * factor);
        BLUR.render(mc.getRenderTickCounter().getTickDelta(true));
    }

    /**
     * 仿 iPhone 液体玻璃：圆角矩形范围内的真实模糊 + 边缘折射 + 高光边缘。
     * radius / cornerRadius 使用逻辑像素，内部按 GUI 缩放换算，保证不同分辨率表现一致。
     */
    public void applyLiquidGlass(float radius, float startX, float startY, float width, float height,
            float cornerRadius, float opacity) {
        float scaleFactor = (float)mc.getWindow().getScaleFactor();
        float factor = scaleFactor / 2.0f;
        LIQUID_GLASS.setUniformValue("Radius", radius * scaleFactor);
        LIQUID_GLASS.setUniformValue("BlurXY", startX * factor,
                (float)mc.getWindow().getHeight() / 2.0f - (startY + height) * factor);
        LIQUID_GLASS.setUniformValue("BlurCoord", width * factor, height * factor);
        LIQUID_GLASS.setUniformValue("CornerRadius", cornerRadius * factor);
        LIQUID_GLASS.setUniformValue("Opacity", Math.max(0.0f, Math.min(1.0f, opacity)));
        LIQUID_GLASS.render(mc.getRenderTickCounter().getTickDelta(true));
    }
}

