
package dev.speedom.vermillion.mod.gui.items;

import dev.speedom.vermillion.api.utils.math.Easing;
import dev.speedom.vermillion.api.utils.render.ColorUtil;
import dev.speedom.vermillion.api.utils.render.Render2DUtil;
import dev.speedom.vermillion.core.impl.FontManager;
import dev.speedom.vermillion.mod.Mod;
import dev.speedom.vermillion.mod.gui.ClickGuiScreen;
import dev.speedom.vermillion.mod.gui.items.buttons.Button;
import dev.speedom.vermillion.mod.gui.items.buttons.ModuleButton;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.ClickGui;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;

public class Component
extends Mod {
    private final List<ModuleButton> items = new ArrayList<ModuleButton>();
    private final Module.Category category;
    public boolean drag;
    protected DrawContext context;
    private int x;
    private int y;
    private int x2;
    private int y2;
    private int width;
    private int height;
    private boolean open;
    private boolean hidden = false;
    /** 展开时间戳：让最后展开的分类面板绘制在最上层。 */
    public long openStamp;
    /** 上一帧展开列表的绘制高度，用于命中判定。 */
    private float drawnTotalItemHeight;

    public Component(String name, Module.Category category, int x, int y, boolean open) {
        super(name);
        this.category = category;
        this.setX(x);
        this.setY(y);
        this.setWidth(93);
        this.setHeight(18);
        this.open = open;
        this.setupItems();
    }

    public void setupItems() {
    }

    private void drag(int mouseX, int mouseY) {
        if (!this.drag) {
            return;
        }
        this.x = this.x2 + mouseX;
        this.y = this.y2 + mouseY;
    }

    public void drawScreen(DrawContext context, int mouseX, int mouseY, float partialTicks) {
        this.context = context;
        this.drag(mouseX, mouseY);
        float totalItemHeight = this.open ? this.getTotalItemHeight() - 2.0f : 0.0f;
        this.drawnTotalItemHeight = this.open ? totalItemHeight : 0.0f;
        Color topColor = ColorUtil.injectAlpha(ClickGui.getInstance().color.getValue(), ClickGui.getInstance().topAlpha.getValueInt());
        float r = ClickGui.getInstance().smooth.getValue() ? ClickGui.getInstance().mainDegree.getValueFloat() : 0.0f;
        if (r > 0.0f) {
            Render2DUtil.drawRoundedRect(context.getMatrices(), this.x, this.y, this.width, (float)this.height - 5.0f, r, topColor);
            Render2DUtil.drawRoundedStroke(context.getMatrices(), this.x, this.y, this.width, (float)this.height - 5.0f, r, new Color(ClickGui.getInstance().hoverColor.getValue().getRGB()), 48);
        } else {
            Render2DUtil.drawRect(context.getMatrices(), this.x, this.y, this.width, (float)this.height - 5.0f, topColor);
            Render2DUtil.drawRectWithOutline(context.getMatrices(), this.x, this.y, this.width, (float)this.height - 5.0f, new Color(0, 0, 0, 0), new Color(ClickGui.getInstance().hoverColor.getValue().getRGB()));
        }
        if (this.open) {
            if (ClickGui.getInstance().backGround.booleanValue) {
                float bgHeight = (float)(this.y + this.height) + totalItemHeight - ((float)this.y + (float)this.height - 5.0f);
                Color bgColor = ColorUtil.injectAlpha(ClickGui.getInstance().backGround.getValue(), ClickGui.getInstance().backgroundAlpha.getValueInt());
                if (r > 0.0f) {
                    Render2DUtil.drawRoundedRect(context.getMatrices(), this.x, (float)this.y + (float)this.height - 5.0f, this.width, bgHeight, r, bgColor);
                    Render2DUtil.drawRoundedStroke(context.getMatrices(), this.x, (float)this.y + (float)this.height - 5.0f, this.width, bgHeight, r, new Color(ClickGui.getInstance().hoverColor.getValue().getRGB()), 48);
                } else {
                    Render2DUtil.drawRect(context.getMatrices(), this.x, (float)this.y + (float)this.height - 5.0f, this.width, bgHeight, bgColor);
                    Render2DUtil.drawRectWithOutline(context.getMatrices(), this.x, (float)this.y + (float)this.height - 5.0f, this.width, bgHeight, new Color(0, 0, 0, 0), new Color(ClickGui.getInstance().hoverColor.getValue().getRGB()));
                }
            }
            if (ClickGui.getInstance().line.getValue()) {
                Render2DUtil.drawLine(context.getMatrices(), (float)this.x + 0.2f, (float)(this.y + this.height) + totalItemHeight, (float)this.x + 0.2f, (float)this.y + (float)this.height - 5.0f, ColorUtil.injectAlpha(ClickGui.getInstance().color.getValue().getRGB(), ClickGui.getInstance().topAlpha.getValueInt()));
                Render2DUtil.drawLine(context.getMatrices(), this.x + this.width, (float)(this.y + this.height) + totalItemHeight, this.x + this.width, (float)this.y + (float)this.height - 5.0f, ColorUtil.injectAlpha(ClickGui.getInstance().color.getValue().getRGB(), ClickGui.getInstance().topAlpha.getValueInt()));
                Render2DUtil.drawLine(context.getMatrices(), this.x, (float)(this.y + this.height) + totalItemHeight, this.x + this.width, (float)(this.y + this.height) + totalItemHeight, ColorUtil.injectAlpha(ClickGui.getInstance().color.getValue().getRGB(), ClickGui.getInstance().topAlpha.getValueInt()));
            }
        }
        FontManager.icon.drawString(context.getMatrices(), this.category.getIcon(), (double)((float)this.x + 6.0f), (double)((float)this.y + 4.0f), Button.enableTextColor);
        this.drawString(this.getName(), (double)((float)this.x + 20.0f), (double)((float)this.y - 1.0f - (float)(-ClickGui.getInstance().titleOffset.getValueInt() - 6)), Button.enableTextColor);
        if (this.open) {
            float y = (float)(this.getY() + this.getHeight()) - 3.0f;
            for (ModuleButton item : this.getItems()) {
                if (item.isHidden()) continue;
                item.setLocation((float)this.x + 2.0f, y);
                item.setWidth(this.getWidth() - 4);
                if (item.itemHeight > 0.0 || item.subOpen) {
                    int scissorLeft = (int)item.x;
                    int scissorTop = (int)item.y;
                    int scissorRight = (int)(item.x + (float)item.getWidth());
                    int scissorBottom = (int)Math.min((double)mc.getWindow().getScaledHeight(),
                            (double)y + (double)item.getButtonHeight() + 1.5 + (double)item.itemHeight);
                    context.enableScissor(scissorLeft, scissorTop, scissorRight, scissorBottom);
                    item.drawScreen(context, mouseX, mouseY, partialTicks);
                    context.disableScissor();
                } else {
                    item.drawScreen(context, mouseX, mouseY, partialTicks);
                }
                y += (float)item.getButtonHeight() + 1.5f + (float)item.itemHeight;
            }
        }
    }

    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && this.isHovering(mouseX, mouseY)) {
            this.x2 = this.x - mouseX;
            this.y2 = this.y - mouseY;
            ClickGuiScreen.getInstance().getComponents().forEach(component -> {
                if (component.drag) {
                    component.drag = false;
                }
            });
            this.drag = true;
            return;
        }
        if (mouseButton == 1 && this.isHovering(mouseX, mouseY)) {
            this.open = !this.open;
            if (this.open) {
                this.openStamp = System.nanoTime();
            }
            Item.sound();
            return;
        }
        if (!this.open) {
            return;
        }
        this.getItems().forEach(item -> item.mouseClicked(mouseX, mouseY, mouseButton));
    }

    public void mouseReleased(int mouseX, int mouseY, int releaseButton) {
        if (releaseButton == 0) {
            this.drag = false;
        }
        if (!this.open) {
            return;
        }
        this.getItems().forEach(item -> item.mouseReleased(mouseX, mouseY, releaseButton));
    }

    public void onKeyTyped(char typedChar, int keyCode) {
        if (!this.open) {
            return;
        }
        this.getItems().forEach(item -> item.onKeyTyped(typedChar, keyCode));
    }

    public void onKeyPressed(int key) {
        if (!this.open) {
            return;
        }
        this.getItems().forEach(item -> item.onKeyPressed(key));
    }

    public void addButton(ModuleButton button) {
        this.items.add(button);
    }

    public int getX() {
        return this.x;
    }

    public void setX(int x) {
        this.x = x;
    }

    public int getY() {
        return this.y;
    }

    public void setY(int y) {
        this.y = y;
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

    public boolean isOpen() {
        return this.open;
    }

    public final List<ModuleButton> getItems() {
        return this.items;
    }

    private boolean isHovering(int mouseX, int mouseY) {
        return mouseX >= this.getX() && mouseX <= this.getX() + this.getWidth() && mouseY >= this.getY() && mouseY <= this.getY() + this.getHeight() - 5;
    }

    /** 是否命中该分类（含展开的模块列表区域），用于多行布局下的层级点击判定。 */
    public boolean containsPoint(int mouseX, int mouseY) {
        float bottom = (float)this.getY() + (float)this.getHeight() - 5.0f + this.drawnTotalItemHeight;
        return mouseX >= this.getX() && mouseX <= this.getX() + this.getWidth()
                && mouseY >= this.getY() && mouseY <= bottom;
    }

    private float getTotalItemHeight() {
        float height = 0.0f;
        for (ModuleButton item : this.getItems()) {
            item.update();
            item.itemHeight = item.animation.get(item.subOpen ? (double)item.getItemHeight() : 0.0, 200L, Easing.CubicInOut);
            height += (float)item.getButtonHeight() + 1.5f + (float)item.itemHeight;
        }
        return height;
    }

    /** 安全版本：只读当前 itemHeight 动画值，不触发 item.update()。用于 layout 检测出屏。 */
    public float getTotalItemHeightSafe() {
        float height = 0.0f;
        for (ModuleButton item : this.getItems()) {
            height += (float)item.getButtonHeight() + 1.5f + (float)item.itemHeight;
        }
        return height;
    }

    protected void drawString(String text, double x, double y, Color color) {
        this.drawString(text, x, y, color.hashCode());
    }

    protected void drawString(String text, double x, double y, int color) {
        if (ClickGui.getInstance().font.getValue()) {
            FontManager.ui.drawString(this.context.getMatrices(), text, (double)((int)x), (double)((int)y), color, ClickGui.getInstance().shadow.getValue());
        } else {
            this.context.drawText(Component.mc.textRenderer, text, (int)x, (int)y, color, ClickGui.getInstance().shadow.getValue());
        }
    }
}

