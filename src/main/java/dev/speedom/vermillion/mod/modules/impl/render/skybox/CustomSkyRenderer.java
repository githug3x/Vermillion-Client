package dev.speedom.vermillion.mod.modules.impl.render.skybox;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class CustomSkyRenderer {
    private static final Identifier NEBULA_1 = Identifier.of("better_sky", "textures/sky/nebula_2.png");
    private static final Identifier NEBULA_2 = Identifier.of("better_sky", "textures/sky/nebula_3.png");
    private static final Identifier HORIZON = Identifier.of("better_sky", "textures/sky/nebula_1.png");
    private static final Identifier STARS = Identifier.of("better_sky", "textures/sky/stars.png");
    private static final Identifier FOG = Identifier.of("better_sky", "textures/sky/fog.png");
    private VertexBuffer nebula1;
    private VertexBuffer nebula2;
    private VertexBuffer horizon;
    private VertexBuffer stars1;
    private VertexBuffer stars2;
    private VertexBuffer stars3;
    private VertexBuffer stars4;
    private VertexBuffer fog;
    private Vector3f axis1;
    private Vector3f axis2;
    private Vector3f axis3;
    private Vector3f axis4;
    private boolean initialised;

    private void initialise() {
        if (!this.initialised) {
            this.initStars();
            Random random = Random.create(131L);
            this.axis1 = new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat());
            this.axis2 = new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat());
            this.axis3 = new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat());
            this.axis4 = new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat());
            this.axis1.normalize();
            this.axis2.normalize();
            this.axis3.normalize();
            this.axis4.normalize();
            this.initialised = true;
        }
    }

    public void render(World world, float f, Matrix4f matrix4f, Matrix4f matrix4f2) {
        this.render(world, f, null, matrix4f, matrix4f2);
    }

    private void render(World world, float f, MatrixStack matrixStack, Matrix4f matrix4f, Matrix4f matrix4f2) {
        float f2 = 1.0f;
        Skybox skybox = Skybox.INSTANCE;
        if (skybox == null || !skybox.isOn()) {
            return;
        }
        this.initialise();
        MatrixStack matrices = matrixStack;
        if (matrices == null) {
            matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(matrix4f);
        }
        float f3 = ((float) world.getTimeOfDay() + f) % 360000.0f * 1.7453292E-5f;
        float f4 = f3 * 2.0f;
        float f5 = f3 * 3.0f;
        BackgroundRenderer.applyFogColor();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
        float f6 = 1.0f - BackgroundInfo.blindness;
        float f7 = f6 * 0.2f;
        float f8 = f6 * 0.6f;
        Color color = skybox.horizonColor.getValue();
        Color color2 = skybox.nebula1Color.getValue();
        Color color3 = skybox.nebula2Color.getValue();
        Color color4 = skybox.uvStars1Color.getValue();
        Color color5 = skybox.uvStars2Color.getValue();
        Color color6 = skybox.stars1Color.getValue();
        Color color7 = skybox.stars2Color.getValue();
        if (f6 > 0.0f) {
            matrices.push();
            matrices.multiply(new Quaternionf().rotationXYZ(0.0f, f3, 0.0f));
            RenderSystem.setShaderTexture(0, HORIZON);
            this.renderBuffer(matrices, matrix4f2, this.horizon, VertexFormats.POSITION_TEXTURE, (float) color.getRed() / 255.0f, (float) color.getGreen() / 255.0f, (float) color.getBlue() / 255.0f, 0.7f * f6);
            matrices.pop();
            matrices.push();
            matrices.multiply(new Quaternionf().rotationXYZ(0.0f, -f3, 0.0f));
            RenderSystem.setShaderTexture(0, NEBULA_1);
            this.renderBuffer(matrices, matrix4f2, this.nebula1, VertexFormats.POSITION_TEXTURE, (float) color2.getRed() / 255.0f, (float) color2.getGreen() / 255.0f, (float) color2.getBlue() / 255.0f, f7);
            matrices.pop();
            matrices.push();
            matrices.multiply(new Quaternionf().rotationXYZ(0.0f, f4, 0.0f));
            RenderSystem.setShaderTexture(0, NEBULA_2);
            this.renderBuffer(matrices, matrix4f2, this.nebula2, VertexFormats.POSITION_TEXTURE, (float) color3.getRed() / 255.0f, (float) color3.getGreen() / 255.0f, (float) color3.getBlue() / 255.0f, f7);
            matrices.pop();
            if (skybox.stars.getValue()) {
                RenderSystem.setShaderTexture(0, STARS);
                matrices.push();
                matrices.multiply(new Quaternionf().setAngleAxis(f3, this.axis3.x, this.axis3.y, this.axis3.z));
                this.renderBuffer(matrices, matrix4f2, this.stars3, VertexFormats.POSITION_TEXTURE, (float) color4.getRed() / 255.0f, (float) color4.getGreen() / 255.0f, (float) color4.getBlue() / 255.0f, f8);
                matrices.pop();
                matrices.push();
                matrices.multiply(new Quaternionf().setAngleAxis(f4, this.axis4.x, this.axis4.y, this.axis4.z));
                this.renderBuffer(matrices, matrix4f2, this.stars4, VertexFormats.POSITION_TEXTURE, (float) color5.getRed() / 255.0f, (float) color5.getGreen() / 255.0f, (float) color5.getBlue() / 255.0f, f8);
                matrices.pop();
            }
        }
        float f9 = BackgroundInfo.fogDensity - 1.0f;
        if (f2 > 0.0f) {
            if (f9 > 1.0f) {
                f9 = 1.0f;
            }
            RenderSystem.setShaderTexture(0, FOG);
            this.renderBuffer(matrices, matrix4f2, this.fog, VertexFormats.POSITION_TEXTURE, BackgroundInfo.fogColorRed, BackgroundInfo.fogColorGreen, BackgroundInfo.fogColorBlue, f9);
        }
        if (f6 > 0.0f && skybox.stars.getValue()) {
            matrices.push();
            matrices.multiply(new Quaternionf().setAngleAxis(f5, this.axis1.x, this.axis1.y, this.axis1.z));
            this.renderBuffer(matrices, matrix4f2, this.stars1, VertexFormats.POSITION, (float) color6.getRed() / 255.0f, (float) color6.getGreen() / 255.0f, (float) color6.getBlue() / 255.0f, f8);
            matrices.pop();
            matrices.push();
            matrices.multiply(new Quaternionf().setAngleAxis(f4, this.axis2.x, this.axis2.y, this.axis2.z));
            this.renderBuffer(matrices, matrix4f2, this.stars2, VertexFormats.POSITION, (float) color7.getRed() / 255.0f, (float) color7.getGreen() / 255.0f, (float) color7.getBlue() / 255.0f, f8);
            matrices.pop();
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void renderBuffer(MatrixStack matrices, Matrix4f matrix4f, VertexBuffer vertexBuffer, VertexFormat vertexFormat, float f, float f2, float f3, float f4) {
        RenderSystem.setShaderColor(f, f2, f3, f4);
        vertexBuffer.bind();
        if (vertexFormat == VertexFormats.POSITION) {
            vertexBuffer.draw(matrices.peek().getPositionMatrix(), matrix4f, GameRenderer.getPositionProgram());
        } else {
            vertexBuffer.draw(matrices.peek().getPositionMatrix(), matrix4f, GameRenderer.getPositionTexProgram());
        }
        VertexBuffer.unbind();
    }

    private void initStars() {
        Tessellator tessellator = Tessellator.getInstance();
        this.stars1 = this.buildBuffer(tessellator, this.stars1, 0.1f, 0.3f, 3500, 41315L, this::makeStars);
        this.stars2 = this.buildBuffer(tessellator, this.stars2, 0.1f, 0.35f, 2000, 35151L, this::makeStars);
        this.stars3 = this.buildBuffer(tessellator, this.stars3, 0.4f, 1.2f, 1000, 61354L, this::makeUVStars);
        this.stars4 = this.buildBuffer(tessellator, this.stars4, 0.4f, 1.2f, 1000, 61355L, this::makeUVStars);
        this.nebula1 = this.buildBuffer(tessellator, this.nebula1, 40.0f, 60.0f, 30, 11515L, this::makeFarFog);
        this.nebula2 = this.buildBuffer(tessellator, this.nebula2, 40.0f, 60.0f, 10, 14151L, this::makeFarFog);
        this.horizon = this.buildBufferHorizon(tessellator, this.horizon);
        this.fog = this.buildBufferFog(tessellator, this.fog);
    }

    private VertexBuffer buildBuffer(Tessellator tessellator, VertexBuffer vertexBuffer, float f, float f2, int n, long l, BufferFunction bufferFunction) {
        if (vertexBuffer != null) {
            vertexBuffer.close();
        }
        vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder bufferBuilder = bufferFunction.make(tessellator, f, f2, n, l);
        BuiltBuffer builtBuffer = bufferBuilder.end();
        vertexBuffer.bind();
        vertexBuffer.upload(builtBuffer);
        return vertexBuffer;
    }

    private VertexBuffer buildBufferHorizon(Tessellator tessellator, VertexBuffer vertexBuffer) {
        return this.buildBuffer(tessellator, vertexBuffer, 0.0f, 0.0f, 0, 0L, (tess, f, f2, n, l) -> this.makeCylinder(tess, 16, 50.0f, 100.0f));
    }

    private VertexBuffer buildBufferFog(Tessellator tessellator, VertexBuffer vertexBuffer) {
        return this.buildBuffer(tessellator, vertexBuffer, 0.0f, 0.0f, 0, 0L, (tess, f, f2, n, l) -> this.makeCylinder(tess, 16, 50.0f, 70.0f));
    }

    private BufferBuilder makeStars(Tessellator tessellator, float f, float f2, int n, long l) {
        Random random = Random.create(l);
        RenderSystem.setShader(GameRenderer::getPositionProgram);
        BufferBuilder bufferBuilder = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
        for (int i = 0; i < n; ++i) {
            float f3 = random.nextFloat() * 2.0f - 1.0f;
            float f4 = random.nextFloat() * 2.0f - 1.0f;
            float f5 = random.nextFloat() * 2.0f - 1.0f;
            float f6 = this.randRange(f, f2, random);
            float f7 = f3 * f3 + f4 * f4 + f5 * f5;
            if (!(f7 < 1.0f) || !(f7 > 0.001f)) continue;
            f7 = 1.0f / (float) Math.sqrt(f7);
            float f8 = (f3 *= f7) * 100.0f;
            float f9 = (f4 *= f7) * 100.0f;
            float f10 = (f5 *= f7) * 100.0f;
            float f11 = (float) Math.atan2(f3, f5);
            float f12 = (float) Math.sin(f11);
            float f13 = (float) Math.cos(f11);
            f11 = (float) Math.atan2((float) Math.sqrt(f3 * f3 + f5 * f5), f4);
            float f14 = (float) Math.sin(f11);
            float f15 = (float) Math.cos(f11);
            f11 = random.nextFloat() * (float) Math.PI * 2.0f;
            float f16 = (float) Math.sin(f11);
            float f17 = (float) Math.cos(f11);
            for (int j = 0; j < 4; ++j) {
                float f18 = (float) ((j & 2) - 1) * f6;
                float f19 = (float) ((j + 1 & 2) - 1) * f6;
                float f20 = f18 * f17 - f19 * f16;
                float f21 = f19 * f17 + f18 * f16;
                float f22 = f20 * f14 + 0.0f * f15;
                float f23 = 0.0f * f14 - f20 * f15;
                float f24 = f23 * f12 - f21 * f13;
                float f25 = f21 * f12 + f23 * f13;
                bufferBuilder.vertex(f8 + f24, f9 + f22, f10 + f25);
            }
        }
        return bufferBuilder;
    }

    private BufferBuilder makeUVStars(Tessellator tessellator, float f, float f2, int n, long l) {
        Random random = Random.create(l);
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        BufferBuilder bufferBuilder = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        for (int i = 0; i < n; ++i) {
            float f3 = random.nextFloat() * 2.0f - 1.0f;
            float f4 = random.nextFloat() * 2.0f - 1.0f;
            float f5 = random.nextFloat() * 2.0f - 1.0f;
            float f6 = this.randRange(f, f2, random);
            float f7 = f3 * f3 + f4 * f4 + f5 * f5;
            if (!(f7 < 1.0f) || !(f7 > 0.001f)) continue;
            f7 = 1.0f / (float) Math.sqrt(f7);
            float f8 = (f3 *= f7) * 100.0f;
            float f9 = (f4 *= f7) * 100.0f;
            float f10 = (f5 *= f7) * 100.0f;
            float f11 = (float) Math.atan2(f3, f5);
            float f12 = (float) Math.sin(f11);
            float f13 = (float) Math.cos(f11);
            f11 = (float) Math.atan2((float) Math.sqrt(f3 * f3 + f5 * f5), f4);
            float f14 = (float) Math.sin(f11);
            float f15 = (float) Math.cos(f11);
            f11 = random.nextFloat() * (float) Math.PI * 2.0f;
            float f16 = (float) Math.sin(f11);
            float f17 = (float) Math.cos(f11);
            float f18 = (float) random.nextInt(4) / 4.0f;
            for (int j = 0; j < 4; ++j) {
                float f19 = (float) ((j & 2) - 1) * f6;
                float f20 = (float) ((j + 1 & 2) - 1) * f6;
                float f21 = f19 * f17 - f20 * f16;
                float f22 = f20 * f17 + f19 * f16;
                float f23 = f21 * f14 + 0.0f * f15;
                float f24 = 0.0f * f14 - f21 * f15;
                float f25 = f24 * f12 - f22 * f13;
                float f26 = f22 * f12 + f24 * f13;
                float f27 = j >> 1 & 1;
                float f28 = (float) (j + 1 >> 1 & 1) / 4.0f + f18;
                bufferBuilder.vertex(f8 + f25, f9 + f23, f10 + f26).texture(f27, f28);
            }
        }
        return bufferBuilder;
    }

    private BufferBuilder makeFarFog(Tessellator tessellator, float f, float f2, int n, long l) {
        Random random = Random.create(l);
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        BufferBuilder bufferBuilder = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        for (int i = 0; i < n; ++i) {
            float f3 = random.nextFloat() * 2.0f - 1.0f;
            float f4 = random.nextFloat() - 0.5f;
            float f5 = random.nextFloat() * 2.0f - 1.0f;
            float f6 = this.randRange(f, f2, random);
            float f7 = f3 * f3 + f4 * f4 + f5 * f5;
            float f8 = 2.0f;
            if (!(f7 < 1.0f) || !(f7 > 0.001f)) continue;
            f7 = f8 / (float) Math.sqrt(f7);
            f6 *= f8;
            float f9 = (f3 *= f7) * 100.0f;
            float f10 = (f4 *= f7) * 100.0f;
            float f11 = (f5 *= f7) * 100.0f;
            float f12 = (float) Math.atan2(f3, f5);
            float f13 = (float) Math.sin(f12);
            float f14 = (float) Math.cos(f12);
            f12 = (float) Math.atan2((float) Math.sqrt(f3 * f3 + f5 * f5), f4);
            float f15 = (float) Math.sin(f12);
            float f16 = (float) Math.cos(f12);
            f12 = random.nextFloat() * (float) Math.PI * 2.0f;
            float f17 = (float) Math.sin(f12);
            float f18 = (float) Math.cos(f12);
            for (int j = 0; j < 4; ++j) {
                float f19 = (float) ((j & 2) - 1) * f6;
                float f20 = (float) ((j + 1 & 2) - 1) * f6;
                float f21 = f19 * f18 - f20 * f17;
                float f22 = f20 * f18 + f19 * f17;
                float f23 = f21 * f15 + 0.0f * f16;
                float f24 = 0.0f * f15 - f21 * f16;
                float f25 = f24 * f13 - f22 * f14;
                float f26 = f22 * f13 + f24 * f14;
                float f27 = j >> 1 & 1;
                float f28 = j + 1 >> 1 & 1;
                bufferBuilder.vertex(f9 + f25, f10 + f23, f11 + f26).texture(f27, f28);
            }
        }
        return bufferBuilder;
    }

    private BufferBuilder makeCylinder(Tessellator tessellator, int n, float f, float f2) {
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        BufferBuilder bufferBuilder = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        for (int i = 0; i < n; ++i) {
            float f3 = (float) i * (float) Math.PI * 2.0f / (float) n;
            float f4 = (float) (i + 1) * (float) Math.PI * 2.0f / (float) n;
            float f5 = (float) Math.sin(f3) * f2;
            float f6 = (float) Math.cos(f3) * f2;
            float f7 = (float) Math.sin(f4) * f2;
            float f8 = (float) Math.cos(f4) * f2;
            float f9 = (float) i / (float) n;
            float f10 = (float) (i + 1) / (float) n;
            bufferBuilder.vertex(f5, -f, f6).texture(f9, 0.0f);
            bufferBuilder.vertex(f5, f, f6).texture(f9, 1.0f);
            bufferBuilder.vertex(f7, f, f8).texture(f10, 1.0f);
            bufferBuilder.vertex(f7, -f, f8).texture(f10, 0.0f);
        }
        return bufferBuilder;
    }

    private float randRange(float f, float f2, Random random) {
        return f + random.nextFloat() * (f2 - f);
    }

    @FunctionalInterface
    static interface BufferFunction {
        BufferBuilder make(Tessellator tessellator, float var2, float var3, int var4, long var5);
    }
}
