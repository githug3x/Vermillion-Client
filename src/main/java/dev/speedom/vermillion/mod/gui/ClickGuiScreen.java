/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  com.mojang.blaze3d.systems.RenderSystem
 *  net.minecraft.client.gui.DrawContext
 *  net.minecraft.client.gui.screen.Screen
 *  net.minecraft.client.util.InputUtil
 *  net.minecraft.text.Text
 */
package dev.speedom.vermillion.mod.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.utils.Wrapper;
import dev.speedom.vermillion.api.utils.render.Render2DUtil;
import dev.speedom.vermillion.mod.Mod;
import dev.speedom.vermillion.mod.gui.items.Component;
import dev.speedom.vermillion.mod.gui.items.Item;
import dev.speedom.vermillion.mod.gui.items.buttons.ModuleButton;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.ClickGui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

public class ClickGuiScreen
extends Screen {
    private static ClickGuiScreen INSTANCE = new ClickGuiScreen();
    private final ArrayList<Component> components = new ArrayList();

    /**
     * 淡出模式：关闭 GUI 后的渐隐动画期间只渲染面板组件本身，
     * 不再绘制全屏暗化层与模糊，避免出现"黑屏渐隐"。
     */
    public static boolean fadeRendering = false;

    /** 上次布局时的窗口逻辑宽度，用于窗口尺寸变化时重新排版。 */
    private int lastLayoutWidth = -1;

    public ClickGuiScreen() {
        super((Text)Text.literal((String)"Vermillion"));
        this.setInstance();
        this.load();
    }

    public static ClickGuiScreen getInstance() {
        if (INSTANCE == null) {
            INSTANCE = new ClickGuiScreen();
        }
        return INSTANCE;
    }

    private void setInstance() {
        INSTANCE = this;
    }

    private void load() {
        for (final Module.Category category : Module.Category.values()) {
            this.components.add(new Component(category.toString(), category, 0, 0, true){

                @Override
                public void setupItems() {
                    for (Module module : Vermillion.MODULE.getModules()) {
                        if (!module.getCategory().equals((Object)category)) continue;
                        if (module.hideInModuleList()) continue;
                        this.addButton(new ModuleButton(module));
                    }
                }
            });
        }
        this.components.forEach(components -> components.getItems().sort(Comparator.comparing(Mod::getName)));
    }

    /**
     * 自适应单行网格布局：
     * - 强制所有分类排成一排（11 列，不换行）
     * - 每列宽度按 screenWidth 精确均分，宽度 = (screenWidth - padding) / N
     * - 分类标题栏宽度 = step - 2，紧密排列
     * - 展开后的面板如果超出屏幕底部，整体上移
     */
    private void layout(int screenWidth) {
        if (screenWidth <= 0) return;
        if (screenWidth == this.lastLayoutWidth) return;
        this.lastLayoutWidth = screenWidth;

        int padding = 8;
        // 强制单行：columns 就是分类总数
        int columns = this.components.size();
        if (columns == 0) return;

        // step = 每列中心间距（均分窗口宽度）
        int step = (screenWidth - padding * 2) / columns;
        int headerWidth = step - 2;
        int headerHeight = 18;
        int gridTop = 6;

        for (int i = 0; i < columns; ++i) {
            Component component = this.components.get(i);
            component.setWidth(headerWidth);
            component.setHeight(headerHeight);
            // 整行水平居中：第一个 x = (screenWidth - columns * step) / 2
            int rowStartX = (screenWidth - columns * step) / 2;
            component.setX(rowStartX + i * step);
            component.setY(gridTop);
        }

        // 展开面板底部出屏 → 网格上移
        int maxExpandedY2 = 0;
        for (Component c : this.components) {
            if (!c.isOpen()) continue;
            float bottom = (float)c.getY() + (float)c.getHeight() - 5.0f + c.getTotalItemHeightSafe();
            if ((int)bottom > maxExpandedY2) maxExpandedY2 = (int)bottom;
        }
        if (maxExpandedY2 > this.height - 4) {
            int overflow = maxExpandedY2 - (this.height - 4);
            for (Component c : this.components) {
                c.setY(c.getY() - overflow);
            }
        }
    }

    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float glassFactor = ClickGui.getInstance().liquidGlass.getValue()
                ? ClickGui.getInstance().glassOpacity.getValueFloat() / 255.0f : 1.0f;
        float keyCodec = (float)ClickGui.getInstance().alphaValue * glassFactor;
        Item.context = context;
        if (!fadeRendering) {
            if (ClickGui.getInstance().liquidGlass.getValue()) {
                // 液体玻璃：背景做真实模糊、色彩增强与边缘折射，再叠加随透明度变化的暗幕
                if (Vermillion.BLUR != null) {
                    Vermillion.BLUR.applyLiquidGlass(ClickGui.getInstance().radius.getValueFloat(),
                            0.0f, 0.0f, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                            0.0f, glassFactor);
                }
                Render2DUtil.drawRect(context.getMatrices(), 0.0f, 0.0f,
                        context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                        new Color(8, 12, 18, Math.round(55.0f * glassFactor)).getRGB());
            } else {
                this.renderBackground(context, mouseX, mouseY, delta);
            }
        }
        this.layout(context.getScaledWindowWidth());
        RenderSystem.setShaderColor((float)1.0f, (float)1.0f, (float)1.0f, (float)keyCodec);
        this.orderedComponents().forEach(component -> component.drawScreen(context, mouseX, mouseY, delta));
        RenderSystem.setShaderColor((float)1.0f, (float)1.0f, (float)1.0f, (float)1.0f);
    }

    /** 收起的分类排前面，展开的按打开时间排后面，保证展开的面板浮在其他分类上方。 */
    private ArrayList<Component> orderedComponents() {
        ArrayList<Component> ordered = new ArrayList<Component>(this.components);
        ordered.sort(Comparator.comparingLong(component -> component.isOpen() ? component.openStamp : 0L));
        return ordered;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int clickedButton) {
        // 只把点击交给最上层命中的分类，避免展开的列表与下方分类的标题同时响应
        ArrayList<Component> ordered = this.orderedComponents();
        for (int i = ordered.size() - 1; i >= 0; --i) {
            Component component = ordered.get(i);
            if (component.containsPoint((int)mouseX, (int)mouseY)) {
                component.mouseClicked((int)mouseX, (int)mouseY, clickedButton);
                break;
            }
        }
        return super.mouseClicked(mouseX, mouseY, clickedButton);
    }

    public boolean mouseReleased(double mouseX, double mouseY, int releaseButton) {
        this.components.forEach(components -> components.mouseReleased((int)mouseX, (int)mouseY, releaseButton));
        return super.mouseReleased(mouseX, mouseY, releaseButton);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (InputUtil.isKeyPressed((long)Wrapper.mc.getWindow().getHandle(), (int)340)) {
            if (verticalAmount < 0.0) {
                this.components.forEach(component -> component.setX(component.getX() - 15));
            } else if (verticalAmount > 0.0) {
                this.components.forEach(component -> component.setX(component.getX() + 15));
            }
        } else if (verticalAmount < 0.0) {
            this.components.forEach(component -> component.setY(component.getY() - 15));
        } else if (verticalAmount > 0.0) {
            this.components.forEach(component -> component.setY(component.getY() + 15));
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        this.components.forEach(component -> component.onKeyPressed(keyCode));
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    public boolean charTyped(char chr, int modifiers) {
        this.components.forEach(component -> component.onKeyTyped(chr, modifiers));
        return super.charTyped(chr, modifiers);
    }

    public boolean shouldPause() {
        return false;
    }

    public final ArrayList<Component> getComponents() {
        return this.components;
    }

    public int getTextOffset() {
        return -ClickGui.getInstance().textOffset.getValueInt() - 6;
    }
}

