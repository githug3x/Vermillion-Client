package dev.speedom.vermillion.api.utils.render;

import dev.speedom.vermillion.Vermillion;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.Window;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * 客户端品牌资源：Logo 与窗口图标。
 */
public final class Branding {
    public static final Identifier LOGO = Identifier.of("vermillion", "textures/gui/logo.png");
    private static final String ICON_PATH = "/assets/vermillion/icon/icon_64x64.png";

    private Branding() {
    }

    /**
     * 将 Vermillion Logo 设置为 GLFW 窗口图标（任务栏 / 窗口标题栏）。
     */
    public static void applyWindowIcon(Window window) {
        if (window == null) {
            return;
        }
        ByteBuffer pixels = null;
        GLFWImage.Buffer icons = null;
        try (InputStream in = Branding.class.getResourceAsStream(ICON_PATH)) {
            if (in == null) {
                return;
            }
            try (NativeImage image = NativeImage.read(in)) {
                int width = image.getWidth();
                int height = image.getHeight();
                pixels = MemoryUtil.memAlloc(width * height * 4);
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        pixels.put(image.getRed(x, y));
                        pixels.put(image.getGreen(x, y));
                        pixels.put(image.getBlue(x, y));
                        pixels.put(image.getOpacity(x, y));
                    }
                }
                pixels.flip();

                icons = GLFWImage.malloc(1);
                GLFWImage icon = icons.get(0);
                icon.set(width, height, pixels);
                GLFW.glfwSetWindowIcon(window.getHandle(), icons);
            }
        } catch (Throwable ignored) {
        } finally {
            if (icons != null) {
                icons.free();
            }
            if (pixels != null) {
                MemoryUtil.memFree(pixels);
            }
        }
    }
}
