/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.gui.DrawContext
 *  net.minecraft.client.sound.PositionedSoundInstance
 *  net.minecraft.client.sound.SoundInstance
 *  net.minecraft.registry.entry.RegistryEntry
 *  net.minecraft.sound.SoundEvents
 */
package dev.speedom.vermillion.mod.gui.items;

import dev.speedom.vermillion.core.impl.FontManager;
import dev.speedom.vermillion.mod.Mod;
import dev.speedom.vermillion.mod.modules.impl.client.ClickGui;
import java.awt.Color;
import java.util.Objects;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvents;

public class Item
extends Mod {
    public static DrawContext context;
    protected float x;
    protected float y;
    protected int width;
    protected int height;
    private boolean hidden;

    public Item(String name) {
        super(name);
    }

    public void setLocation(float x, float y) {
        this.x = x;
        this.y = y;
    }

    public static void sound() {
        if (ClickGui.getInstance().sound.getValue()) {
            mc.getSoundManager().play((SoundInstance)PositionedSoundInstance.master((RegistryEntry)SoundEvents.UI_BUTTON_CLICK, (float)ClickGui.getInstance().soundPitch.getValueFloat()));
        }
    }

    public void drawScreen(DrawContext context, int mouseX, int mouseY, float partialTicks) {
    }

    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
    }

    public void mouseReleased(int mouseX, int mouseY, int releaseButton) {
    }

    public void update() {
    }

    public void onKeyTyped(char typedChar, int keyCode) {
    }

    public void onKeyPressed(int key) {
    }

    public float getX() {
        return this.x;
    }

    public float getY() {
        return this.y;
    }

    public int getWidth() {
        return this.width;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public int getHeight() {
        return this.height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    public boolean isHidden() {
        return this.hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    protected void drawString(String text, double x, double y, Color color) {
        this.drawString(text, x, y, color.hashCode());
    }

    protected void drawString(String text, double x, double y, int color) {
        if (ClickGui.getInstance().font.getValue()) {
            FontManager.ui.drawString(context.getMatrices(), text, (double)((int)x), (double)((int)y), color, ClickGui.getInstance().shadow.getValue());
        } else {
            float scale = getVanillaFontScale();
            if (Math.abs(scale - 1.0f) > 0.001f) {
                context.getMatrices().push();
                context.getMatrices().translate(x, y, 0.0);
                context.getMatrices().scale(scale, scale, 1.0f);
                context.drawText(Item.mc.textRenderer, text, 0, 0, color, ClickGui.getInstance().shadow.getValue());
                context.getMatrices().pop();
            } else {
                context.drawText(Item.mc.textRenderer, text, (int)x, (int)y, color, ClickGui.getInstance().shadow.getValue());
            }
        }
    }

    /** 原版字体与自定义字体当前字号保持同步的比例。 */
    public static float getVanillaFontScale() {
        if (FontManager.ui == null) {
            return 1.0f;
        }
        float customHeight = FontManager.ui.getFontHeight();
        if (customHeight <= 0.0f) {
            return 1.0f;
        }
        return customHeight / 9.0f;
    }

    /** 按比例绘制文本，用于模块名称与设置文字的字号层级区分。 */
    protected void drawScaledString(String text, double x, double y, int color, float scale) {
        context.getMatrices().push();
        context.getMatrices().translate(x, y, 0.0);
        context.getMatrices().scale(scale, scale, 1.0f);
        this.drawString(text, 0, 0, color);
        context.getMatrices().pop();
    }

    protected int getFontHeight() {
        if (ClickGui.getInstance().font.getValue()) {
            return (int)FontManager.ui.getFontHeight();
        }
        Objects.requireNonNull(Item.mc.textRenderer);
        return Math.max(1, Math.round(9.0f * getVanillaFontScale()));
    }

    protected int getWidth(String s) {
        return getRawTextWidth(s);
    }

    /** 不依赖具体按钮实例的原始文本宽度，用于统一计算模块名缩放。 */
    public static int getRawTextWidth(String s) {
        if (s == null) {
            return 0;
        }
        if (ClickGui.getInstance().font.getValue()) {
            return (int)FontManager.ui.getWidth(s);
        }
        return Math.round(Item.mc.textRenderer.getWidth(s) * getVanillaFontScale());
    }
}

