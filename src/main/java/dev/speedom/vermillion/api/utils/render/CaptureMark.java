package dev.speedom.vermillion.api.utils.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.speedom.vermillion.api.utils.Wrapper;
import java.awt.Color;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public class CaptureMark implements Wrapper {
    private static float espValue = 1.0f;
    private static float prevEspValue;
    private static float espSpeed;
    private static boolean flipSpeed;
    private static final Identifier capture = Identifier.of("vermillion", "textures/hud/elements/capture.png");
    private static float hue;

    public static void render(Entity target) {
        render(target, new Color(255, 255, 255, 255));
    }

    public static void render(Entity target, Color color) {
        render(target, color, false);
    }

    public static void render(Entity target, Color color, boolean useRainbow) {
        if (mc.world == null || mc.player == null || mc.getEntityRenderDispatcher() == null || target == null) {
            return;
        }
        try {
            float tickDelta = Render3DUtil.getTickDelta();
            Vec3d cameraPos = mc.getEntityRenderDispatcher().camera.getPos();
            double tPosX = MathHelper.lerp(tickDelta, target.prevX, target.getX()) - cameraPos.x;
            double tPosY = MathHelper.lerp(tickDelta, target.prevY, target.getY()) - cameraPos.y;
            double tPosZ = MathHelper.lerp(tickDelta, target.prevZ, target.getZ()) - cameraPos.z;
            MatrixStack matrices = new MatrixStack();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.getEntityRenderDispatcher().camera.getPitch()));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(mc.getEntityRenderDispatcher().camera.getYaw() + 180.0f));
            matrices.translate(tPosX, tPosY + (double) (target.getHeight() / 2.0f), tPosZ);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mc.getEntityRenderDispatcher().camera.getYaw()));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.getEntityRenderDispatcher().camera.getPitch()));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.lerp(tickDelta, prevEspValue, espValue)));
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            RenderSystem.setShaderTexture(0, capture);
            matrices.translate(-0.75, -0.75, -0.01);
            float alpha = (float) color.getAlpha() / 255.0f;
            if (useRainbow) {
                float[] color1 = getRainbowColor(hue);
                float[] color2 = getRainbowColor((hue + 0.25f) % 1.0f);
                float[] color3 = getRainbowColor((hue + 0.5f) % 1.0f);
                float[] color4 = getRainbowColor((hue + 0.75f) % 1.0f);
                Matrix4f matrix = matrices.peek().getPositionMatrix();
                RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
                BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
                buffer.vertex(matrix, 0.0f, 1.5f, 0.0f).texture(0.0f, 1.0f).color(color1[0], color1[1], color1[2], alpha);
                buffer.vertex(matrix, 1.5f, 1.5f, 0.0f).texture(1.0f, 1.0f).color(color2[0], color2[1], color2[2], alpha);
                buffer.vertex(matrix, 1.5f, 0.0f, 0.0f).texture(1.0f, 0.0f).color(color3[0], color3[1], color3[2], alpha);
                buffer.vertex(matrix, 0.0f, 0.0f, 0.0f).texture(0.0f, 0.0f).color(color4[0], color4[1], color4[2], alpha);
                BufferRenderer.drawWithGlobalProgram(buffer.end());
            } else {
                float red = (float) color.getRed() / 255.0f;
                float green = (float) color.getGreen() / 255.0f;
                float blue = (float) color.getBlue() / 255.0f;
                RenderSystem.setShaderColor(red, green, blue, alpha);
                Matrix4f matrix = matrices.peek().getPositionMatrix();
                RenderSystem.setShader(GameRenderer::getPositionTexProgram);
                BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
                buffer.vertex(matrix, 0.0f, 1.5f, 0.0f).texture(0.0f, 1.0f);
                buffer.vertex(matrix, 1.5f, 1.5f, 0.0f).texture(1.0f, 1.0f);
                buffer.vertex(matrix, 1.5f, 0.0f, 0.0f).texture(1.0f, 0.0f);
                buffer.vertex(matrix, 0.0f, 0.0f, 0.0f).texture(0.0f, 0.0f);
                BufferRenderer.drawWithGlobalProgram(buffer.end());
            }
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void tick() {
        prevEspValue = espValue;
        espValue += espSpeed;
        if (espSpeed > 25.0f) {
            flipSpeed = true;
        }
        if (espSpeed < -25.0f) {
            flipSpeed = false;
        }
        espSpeed = flipSpeed ? espSpeed - 0.5f : espSpeed + 0.5f;
        hue = (hue + 0.01f) % 1.0f;
    }

    private static float[] getRainbowColor(float hue) {
        float h = hue * 6.0f;
        int i = (int) h;
        float f = h - (float) i;
        float q = 1.0f - f;
        float r;
        float g;
        float b;
        switch (i % 6) {
            case 0 -> {
                r = 1.0f;
                g = f;
                b = 0.0f;
            }
            case 1 -> {
                r = q;
                g = 1.0f;
                b = 0.0f;
            }
            case 2 -> {
                r = 0.0f;
                g = 1.0f;
                b = f;
            }
            case 3 -> {
                r = 0.0f;
                g = q;
                b = 1.0f;
            }
            case 4 -> {
                r = f;
                g = 0.0f;
                b = 1.0f;
            }
            case 5 -> {
                r = 1.0f;
                g = 0.0f;
                b = q;
            }
            default -> {
                r = 1.0f;
                g = 0.0f;
                b = 0.0f;
            }
        }
        return new float[]{r, g, b};
    }
}
