package dev.speedom.vermillion.mod.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.utils.render.ColorUtil;
import dev.speedom.vermillion.api.utils.render.Render2DUtil;
import dev.speedom.vermillion.api.utils.render.TextUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.core.impl.FontManager;
import dev.speedom.vermillion.mod.gui.items.Item;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.ClickGui;
import dev.speedom.vermillion.mod.modules.settings.Setting;
import dev.speedom.vermillion.mod.modules.settings.impl.BindSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;
import java.awt.Color;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.SelectionManager;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * 全新 Modern 风格 ClickGUI。
 * 视觉：深色分层、圆角、强调色渐变、开关/展开/切换动画。
 * 功能：分类浏览、模块开关、全部设置类型、模块搜索（模糊匹配 + 高亮）。
 */
public class ModernClickGuiScreen extends Screen {
    private static final ModernClickGuiScreen INSTANCE = new ModernClickGuiScreen();
    private final MinecraftClient mc = MinecraftClient.getInstance();

    // 基础色板
    private static final int C_BACKDROP_TOP = new Color(4, 6, 10, 165).getRGB();
    private static final int C_BACKDROP_BOTTOM = new Color(2, 3, 6, 205).getRGB();
    private static final Color C_WINDOW = new Color(13, 17, 23, 244);
    private static final Color C_SIDEBAR = new Color(9, 12, 17, 248);
    private static final Color C_CARD = new Color(20, 25, 34, 255);
    private static final Color C_CARD_HOVER = new Color(27, 34, 46, 255);
    private static final Color C_CARD_ENABLED = new Color(23, 31, 43, 255);
    private static final Color C_BORDER = new Color(255, 255, 255, 22);
    private static final Color C_BORDER_SOFT = new Color(255, 255, 255, 12);
    private static final Color C_TEXT = new Color(232, 237, 246);
    private static final Color C_TEXT_MUTED = new Color(138, 147, 166);
    private static final Color C_TEXT_DIM = new Color(96, 105, 124);
    private static final Color C_FIELD = new Color(17, 22, 30, 255);
    private static final Color C_ROW = new Color(255, 255, 255, 8);

    private static final int ROW_H = 24;
    private static final int OPTION_H = 18;
    /** 折叠状态模块行高度：名称字号按该高度垂直居中并尽量填满。 */
    private static final float HEADER_H = 24.0F;
    /** 模块名称字号相对设置文本的缩放：8px → 12px，保持 4px 层级差。 */
    private static final float NAME_SCALE = 1.5F;
    private static final float PICKER_SV_H = 64.0F;
    private static final float PICKER_BAR_H = 7.0F;

    private final List<CardGeo> cards = new ArrayList<>();
    private final List<RowGeo> rows = new ArrayList<>();

    private Module.Category category = Module.Category.Combat;
    private String query = "";
    private boolean searchFocused;
    private boolean closing;
    private float openAnim;
    private long lastFrameTime;

    private float scroll;
    private float scrollTarget;
    private float contentHeight;
    private float viewportHeight;
    private int winX;
    private int winY;
    private int winW;
    private int winH;
    private int sideW;

    private final Set<Module> expanded = new HashSet<>();
    private final Map<Module, Float> expandAnim = new HashMap<>();
    private final Set<Setting> colorOpen = new HashSet<>();
    private final Set<EnumSetting<?>> enumOpen = new HashSet<>();
    private final Map<ColorSetting, float[]> hsbCache = new HashMap<>();
    private final Map<Object, Float> switchAnim = new HashMap<>();
    private float frameDt = 0.016F;

    private Setting editingSetting;
    private String editBuffer = "";
    private BindSetting listeningBind;
    /** 绑定按键后消费紧随其后的 charTyped，避免误触发搜索框输入。 */
    private boolean suppressNextChar;

    private SliderSetting draggingSlider;
    private float dragTrackX;
    private float dragTrackW;
    private ColorSetting draggingColor;
    private int colorDragMode;
    private ColorSetting activePicker;
    private PicGeo activePickerGeo;

    private ModernClickGuiScreen() {
        super(Text.literal("Vermillion Modern"));
    }

    public static ModernClickGuiScreen getInstance() {
        return INSTANCE;
    }

    public void prepareOpen() {
        this.closing = false;
        this.openAnim = 0.0F;
        this.lastFrameTime = System.nanoTime();
        this.searchFocused = false;
        this.editingSetting = null;
        this.listeningBind = null;
        this.suppressNextChar = false;
        this.draggingSlider = null;
        this.draggingColor = null;
        this.scroll = 0.0F;
        this.scrollTarget = 0.0F;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private ClickGui gui() {
        return ClickGui.getInstance();
    }

    private Color accent() {
        return this.gui() != null ? this.gui().color.getValue() : new Color(91, 140, 255);
    }

    private Color accent(int alpha) {
        return ColorUtil.injectAlpha(this.accent(), alpha);
    }

    private boolean useFont() {
        return this.gui() == null || this.gui().font.getValue();
    }

    private boolean useShadow() {
        return this.gui() == null || this.gui().shadow.getValue();
    }

    // ================= 渲染 =================

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, (now - this.lastFrameTime) / 1_000_000_000.0F);
        this.lastFrameTime = now;

        float target = this.closing ? 0.0F : 1.0F;
        this.openAnim += (target - this.openAnim) * Math.min(1.0F, dt * 14.0F);
        if (this.closing && this.openAnim < 0.03F) {
            this.openAnim = 0.0F;
            mc.execute(() -> {
                if (mc.currentScreen == this) {
                    mc.setScreen(null);
                }
            });
            return;
        }

        this.scroll += (this.scrollTarget - this.scroll) * Math.min(1.0F, dt * 16.0F);
        this.buildLayout();
        this.frameDt = dt;
        for (Module module : Vermillion.MODULE.getModules()) {
            float expandTarget = this.expanded.contains(module) ? 1.0F : 0.0F;
            float current = this.expandAnim.getOrDefault(module, 0.0F);
            this.expandAnim.put(module, current + (expandTarget - current) * Math.min(1.0F, dt * 14.0F));
        }

        boolean liquidGlass = this.gui() != null && this.gui().liquidGlass.getValue();
        float glassFactor = liquidGlass ? this.gui().glassOpacity.getValueFloat() / 255.0F : 1.0F;
        int backdropTopAlpha = liquidGlass ? (int) (58 * this.openAnim) : (int) (165 * this.openAnim);
        int backdropBottomAlpha = liquidGlass ? (int) (88 * this.openAnim) : (int) (205 * this.openAnim);
        Render2DUtil.verticalGradient(context.getMatrices(), 0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                ColorUtil.injectAlpha(new Color(C_BACKDROP_TOP), backdropTopAlpha),
                ColorUtil.injectAlpha(new Color(C_BACKDROP_BOTTOM), backdropBottomAlpha));

        float cx = this.winX + this.winW / 2.0F;
        float cy = this.winY + this.winH / 2.0F;
        float scale = 0.96F + 0.04F * this.openAnim;
        if (liquidGlass && this.openAnim > 0.04F && Vermillion.BLUR != null) {
            float blurWidth = this.winW * scale;
            float blurHeight = this.winH * scale;
            // 圆角窗口整体作为一块液体玻璃：边缘折射 + 模糊 + 高光
            Vermillion.BLUR.applyLiquidGlass(this.gui().radius.getValueFloat(),
                    cx - blurWidth / 2.0F, cy - blurHeight / 2.0F, blurWidth, blurHeight,
                    14.0F, glassFactor * this.openAnim);
        }

        RenderSystem.enableBlend();
        RenderSystem.lineWidth(1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, this.openAnim * glassFactor);
        context.getMatrices().push();
        context.getMatrices().translate(cx, cy, 0.0F);
        context.getMatrices().scale(scale, scale, 1.0F);
        context.getMatrices().translate(-cx, -cy, 0.0F);

        this.drawWindow(context, mouseX, mouseY);
        context.getMatrices().pop();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private void drawWindow(DrawContext context, int mouseX, int mouseY) {
        float r = 14.0F;
        ClickGui gui = this.gui();
        boolean liquidGlass = gui != null && gui.liquidGlass.getValue();
        Render2DUtil.drawGlow(context.getMatrices(), this.winX - 6, this.winY - 6, this.winW + 12, this.winH + 12, new Color(0, 0, 0, 90).getRGB());
        Render2DUtil.drawRoundedRect(context.getMatrices(), this.winX, this.winY, this.winW, this.winH, r, C_WINDOW);
        Render2DUtil.drawRoundedStroke(context.getMatrices(), this.winX, this.winY, this.winW, this.winH, r, C_BORDER, 40);
        if (liquidGlass) {
            Render2DUtil.drawRoundedStroke(context.getMatrices(), this.winX, this.winY, this.winW, this.winH, r,
                    new Color(255, 255, 255, 42), 48);
            Render2DUtil.drawLine(context.getMatrices(), this.winX + r, this.winY + 1.0F,
                    this.winX + this.winW - r, this.winY + 1.0F, new Color(255, 255, 255, 52).getRGB());
        }

        // 侧边栏
        Render2DUtil.drawRoundedRect(context.getMatrices(), this.winX + 1, this.winY + 1, this.sideW - 2, this.winH - 2, r - 1, C_SIDEBAR);
        Render2DUtil.drawLine(context.getMatrices(), this.winX + this.sideW, this.winY + 10, this.winX + this.sideW, this.winY + this.winH - 10, C_BORDER_SOFT.getRGB());

        this.drawSidebar(context, mouseX, mouseY);
        this.drawContent(context, mouseX, mouseY);

        // 关闭按钮
        float closeX = this.winX + this.winW - 26;
        float closeY = this.winY + 14;
        boolean closeHover = this.inside(mouseX, mouseY, closeX - 4, closeY - 4, 18, 18);
        Render2DUtil.drawRoundedRect(context.getMatrices(), closeX - 4, closeY - 4, 18, 18, 6,
                closeHover ? new Color(255, 80, 80, 70) : new Color(255, 255, 255, 10));
        Render2DUtil.drawLine(context.getMatrices(), closeX, closeY, closeX + 8, closeY + 8,
                closeHover ? new Color(255, 110, 110).getRGB() : C_TEXT_MUTED.getRGB());
        Render2DUtil.drawLine(context.getMatrices(), closeX + 8, closeY, closeX, closeY + 8,
                closeHover ? new Color(255, 110, 110).getRGB() : C_TEXT_MUTED.getRGB());
    }

    private void drawSidebar(DrawContext context, int mouseX, int mouseY) {
        context.enableScissor(this.winX, this.winY, this.winX + this.sideW, this.winY + this.winH);
        int pad = 14;
        int x = this.winX + pad;
        int y = this.winY + 18;

        // Logo
        Render2DUtil.drawRoundedRect(context.getMatrices(), x, y, 22, 22, 7, this.accent(255));
        this.text(context, "I", x + 7, y + 4, Color.WHITE.getRGB(), true);
        this.textScaled(context, "Vermillion", x + 30, y + 1, C_TEXT.getRGB(), 1.75F);
        this.text(context, "MODERN  ·  v" + Vermillion.VERSION, x + 30, y + 15, C_TEXT_DIM.getRGB(), false);

        // 搜索框
        int searchY = y + 40;
        int searchH = 30;
        boolean focus = this.searchFocused;
        Color field = focus ? new Color(22, 29, 40, 255) : C_FIELD;
        Render2DUtil.drawRoundedRect(context.getMatrices(), x, searchY, this.sideW - pad * 2, searchH, 8, field);
        Render2DUtil.drawRoundedStroke(context.getMatrices(), x, searchY, this.sideW - pad * 2, searchH, 8, C_BORDER, 24);
        if (focus) {
            // 仅用底部强调线表示聚焦，避免出现突兀的蓝色描边框
            Render2DUtil.drawLine(context.getMatrices(), x + 8, searchY + searchH - 1, x + this.sideW - pad * 2 - 8, searchY + searchH - 1, this.accent(170).getRGB());
        }
        // 放大镜
        int iconX = x + 10;
        int iconY = searchY + 12;
        Render2DUtil.drawCircle(context.getMatrices(), iconX + 4, iconY + 4, 4.2F, C_TEXT_MUTED, 14);
        Render2DUtil.drawLine(context.getMatrices(), iconX + 7, iconY + 7, iconX + 11, iconY + 11, C_TEXT_MUTED.getRGB());
        String shown = this.query.isEmpty() && !focus ? "Search modules..." : this.trim(this.query, this.sideW - 60);
        int textColor = this.query.isEmpty() && !focus ? C_TEXT_DIM.getRGB() : C_TEXT.getRGB();
        this.text(context, shown, x + 27, searchY + 11, textColor, false);
        if (focus && (System.currentTimeMillis() / 500L) % 2 == 0) {
            float caretWidth = Math.min(this.width(this.query), Math.max(0.0F, this.sideW - pad * 2 - 34));
            int caretX = x + 27 + (int) caretWidth;
            Render2DUtil.drawRect(context.getMatrices(), caretX + 1, searchY + 10, 1.0F, 11.0F, this.accent(255).getRGB());
        }

        // 分类
        int catY = this.categoryStartY();
        int catH = this.categoryItemHeight();
        int catStep = this.categoryStep();
        for (Module.Category cat : Module.Category.values()) {
            int count = this.countModules(cat);
            boolean selected = cat == this.category && this.query.isEmpty();
            boolean hovered = this.inside(mouseX, mouseY, x, catY, this.sideW - pad * 2, catH);
            Color bg = selected ? new Color(this.accent().getRed(), this.accent().getGreen(), this.accent().getBlue(), 42)
                    : hovered ? new Color(255, 255, 255, 10) : new Color(0, 0, 0, 0);
            if (bg.getAlpha() > 0) {
                Render2DUtil.drawRoundedRect(context.getMatrices(), x, catY, this.sideW - pad * 2, catH, 8, bg);
            }
            if (selected) {
                Render2DUtil.drawRoundedRect(context.getMatrices(), x + 3, catY + (catH - 16) / 2.0F, 3, 16, 2, this.accent(255));
            }
            FontManager.icon.drawString(context.getMatrices(), cat.getIcon(), x + 12, catY + (catH - 8) / 2.0F,
                    selected ? this.accent(255).getRGB() : C_TEXT_MUTED.getRGB());
            this.text(context, this.categoryName(cat), x + 30, catY + (catH - 8) / 2.0F, selected ? C_TEXT.getRGB() : C_TEXT_MUTED.getRGB(), selected);
            String countText = String.valueOf(count);
            this.text(context, countText, x + this.sideW - pad * 2 - 10 - (int) this.width(countText), catY + (catH - 8) / 2.0F, C_TEXT_DIM.getRGB(), false);
            catY += catStep;
        }

        // 底部信息
        int enabled = 0;
        for (Module module : Vermillion.MODULE.getModules()) {
            if (module.isOn()) {
                enabled++;
            }
        }
        if (catY + 26 < this.winY + this.winH - 6) {
            this.text(context, "ClickGUI · Modern", x, this.winY + this.winH - 34, C_TEXT_DIM.getRGB(), false);
            this.text(context, enabled + " modules enabled", x, this.winY + this.winH - 24, C_TEXT_MUTED.getRGB(), false);
        }
        context.disableScissor();
    }

    private int categoryStartY() {
        return this.winY + 100;
    }

    private int categoryItemHeight() {
        int count = Module.Category.values().length;
        int available = (this.winY + this.winH - 56) - this.categoryStartY();
        return Math.max(20, Math.min(32, available / Math.max(1, count) - 3));
    }

    private int categoryStep() {
        return this.categoryItemHeight() + 3;
    }

    private void drawContent(DrawContext context, int mouseX, int mouseY) {
        int headerH = 58;
        int contentX = this.winX + this.sideW;
        int contentW = this.winW - this.sideW;
        int headerY = this.winY + 0;

        String title = this.query.isEmpty() ? this.categoryName(this.category) : "Search results";
        String subtitle = this.query.isEmpty()
                ? this.categoryDescription(this.category)
                : "\"" + this.query + "\" · " + this.cards.size() + " matches";
        subtitle = this.trim(subtitle, contentW - 44);
        this.textScaled(context, title, contentX + 20, headerY + 9, C_TEXT.getRGB(), 2.0F);
        this.text(context, subtitle, contentX + 20, headerY + 31, C_TEXT_MUTED.getRGB(), false);
        String hint = this.query.isEmpty() ? "LMB toggle  ·  RMB settings" : "Click a category to clear search";
        if (contentW > 430) {
            this.text(context, hint, contentX + contentW - 42 - (int) this.width(hint), headerY + 22, C_TEXT_DIM.getRGB(), false);
        }
        Render2DUtil.drawLine(context.getMatrices(), contentX + 16, headerY + headerH - 1, contentX + contentW - 16, headerY + headerH - 1, C_BORDER_SOFT.getRGB());

        int viewportX = contentX + 16;
        int viewportY = headerY + headerH;
        int viewportW = contentW - 32;
        this.viewportHeight = this.winH - headerH - 16;

        context.enableScissor(viewportX, viewportY, viewportX + viewportW, viewportY + (int) this.viewportHeight);
        if (this.cards.isEmpty()) {
            String message = this.query.isEmpty() ? "No modules in this category." : "No modules match your search.";
            this.text(context, message, viewportX + (viewportW - (int) this.width(message)) / 2.0F, viewportY + 40, C_TEXT_MUTED.getRGB(), false);
            context.disableScissor();
            return;
        }
        for (CardGeo card : this.cards) {
            if (card.y + card.h < viewportY - 4 || card.y > viewportY + this.viewportHeight + 4) {
                continue;
            }
            this.drawCard(context, card, mouseX, mouseY);
        }
        context.disableScissor();

        // 滚动条
        if (this.contentHeight > this.viewportHeight) {
            float trackX = viewportX + viewportW + 3;
            float thumbH = Math.max(24.0F, this.viewportHeight * (this.viewportHeight / this.contentHeight));
            float maxScroll = Math.max(1.0F, this.contentHeight - this.viewportHeight);
            float thumbY = viewportY + (this.viewportHeight - thumbH) * (this.scroll / maxScroll);
            Render2DUtil.drawRoundedRect(context.getMatrices(), trackX, viewportY + 4, 2, this.viewportHeight - 8, 1, new Color(255, 255, 255, 12));
            Render2DUtil.drawRoundedRect(context.getMatrices(), trackX, thumbY, 2, thumbH, 1, this.accent(140));
        }
    }

    private void drawCard(DrawContext context, CardGeo card, int mouseX, int mouseY) {
        Module module = card.module;
        boolean hovered = this.inside(mouseX, mouseY, card.x, card.y, card.w, card.h);
        boolean enabled = module.isOn();
        Color base = enabled ? C_CARD_ENABLED : (hovered ? C_CARD_HOVER : C_CARD);
        Render2DUtil.drawRoundedRect(context.getMatrices(), card.x, card.y, card.w, card.h, 10, base);
        Render2DUtil.drawRoundedStroke(context.getMatrices(), card.x, card.y, card.w, card.h, 10,
                enabled ? this.accent(70) : C_BORDER, 32);
        if (enabled) {
            Render2DUtil.drawRoundedRect(context.getMatrices(), card.x, card.y + 6, 3, Math.max(8.0F, card.h - 12), 1.5F, this.accent(255));
        }

        // 标题：垂直居中，尽量填满行高
        MatchData match = this.matchOf(module);
        float nameX = card.x + 14;
        String info = this.query.isEmpty() ? module.getInfo() : null;
        float infoW = info != null && !info.isEmpty() ? this.width(info) + 10 : 0.0F;
        String tag = this.query.isEmpty() ? null : this.categoryName(module.getCategory());
        float tagW = tag != null ? this.width(tag) + 10 : 0.0F;
        float rightReserve = 62 + Math.max(infoW, tagW);
        float nameMax = Math.max(36.0F, card.w - 14 - rightReserve);
        float nameY = card.y + (HEADER_H - this.textHeight(NAME_SCALE)) / 2.0F;
        int nameColor = enabled ? Color.WHITE.getRGB() : C_TEXT.getRGB();
        String displayName = module.getDisplayName();
        if (this.width(displayName) * NAME_SCALE > nameMax) {
            displayName = this.trim(displayName, nameMax / NAME_SCALE);
        }
        List<Integer> displayNameIndices = match != null ? MatchData.fuzzy(displayName, this.query.trim().toLowerCase(Locale.ROOT)) : null;
        List<Integer> nameIndices = displayNameIndices != null ? displayNameIndices : List.of();
        if (!nameIndices.isEmpty()) {
            this.drawHighlighted(context, displayName, nameIndices, nameX, nameY, nameColor, this.accent(255).getRGB(), NAME_SCALE);
        } else {
            this.textScaled(context, displayName, nameX, nameY, nameColor, NAME_SCALE);
        }
        if (info != null && !info.isEmpty()) {
            float pillX = card.x + card.w - 60 - infoW;
            float pillY = card.y + (HEADER_H - 13) / 2.0F;
            Render2DUtil.drawRoundedRect(context.getMatrices(), pillX, pillY, infoW, 13, 4, new Color(255, 255, 255, 10));
            this.text(context, info, pillX + 5, pillY + 2.5F, C_TEXT_DIM.getRGB(), false);
        }
        if (tag != null) {
            float pillX = card.x + card.w - 60 - tagW;
            float pillY = card.y + (HEADER_H - 13) / 2.0F;
            Render2DUtil.drawRoundedRect(context.getMatrices(), pillX, pillY, tagW, 13, 4, new Color(255, 255, 255, 10));
            this.text(context, tag, pillX + 5, pillY + 2.5F, C_TEXT_DIM.getRGB(), false);
        }

        // 开关与展开箭头
        this.drawSwitch(context, module, card.x + card.w - 52, card.y + (HEADER_H - 14) / 2.0F, 28, 14, enabled, hovered);
        float chevronX = card.x + card.w - 18;
        float chevronY = card.y + HEADER_H / 2.0F;
        float expand = this.expandAnim.getOrDefault(module, 0.0F);
        if (expand > 0.5F) {
            Render2DUtil.drawLine(context.getMatrices(), chevronX - 3, chevronY + 1.5F, chevronX, chevronY - 1.5F, C_TEXT_MUTED.getRGB());
            Render2DUtil.drawLine(context.getMatrices(), chevronX, chevronY - 1.5F, chevronX + 3, chevronY + 1.5F, C_TEXT_MUTED.getRGB());
        } else {
            Render2DUtil.drawLine(context.getMatrices(), chevronX - 3, chevronY - 1.5F, chevronX, chevronY + 1.5F, C_TEXT_MUTED.getRGB());
            Render2DUtil.drawLine(context.getMatrices(), chevronX, chevronY + 1.5F, chevronX + 3, chevronY - 1.5F, C_TEXT_MUTED.getRGB());
        }

        if (expand > 0.02F) {
            float panelY = card.y + HEADER_H;
            Render2DUtil.drawLine(context.getMatrices(), card.x + 12, panelY, card.x + card.w - 12, panelY, C_BORDER_SOFT.getRGB());
            context.enableScissor((int) card.x, (int) card.y, (int) (card.x + card.w), (int) (card.y + card.h));
            for (RowGeo row : card.rows) {
                this.drawRow(context, row, mouseX, mouseY);
            }
            context.disableScissor();
        }
    }

    private void drawSwitch(DrawContext context, Object key, float x, float y, float w, float h, boolean enabled, boolean hovered) {
        float current = this.switchAnim.getOrDefault(key, enabled ? 1.0F : 0.0F);
        float target = enabled ? 1.0F : 0.0F;
        current += (target - current) * Math.min(1.0F, this.frameDt * 16.0F);
        this.switchAnim.put(key, current);
        Color off = new Color(hovered ? 72 : 52, hovered ? 82 : 60, hovered ? 100 : 74, 255);
        Color track = blend(off, this.accent(220), current);
        Render2DUtil.drawRoundedRect(context.getMatrices(), x, y, w, h, h / 2.0F, track);
        float knob = h - 4;
        float knobX = x + 2 + (w - knob - 4) * current;
        Render2DUtil.drawRoundedRect(context.getMatrices(), knobX, y + 2, knob, knob, knob / 2.0F,
                blend(new Color(200, 205, 214), Color.WHITE, current));
    }

    private static Color blend(Color from, Color to, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        return new Color(
                (int) (from.getRed() + (to.getRed() - from.getRed()) * t),
                (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * t),
                (int) (from.getBlue() + (to.getBlue() - from.getBlue()) * t),
                (int) (from.getAlpha() + (to.getAlpha() - from.getAlpha()) * t)
        );
    }

    private void drawRow(DrawContext context, RowGeo row, int mouseX, int mouseY) {
        Setting setting = row.setting;
        boolean hovered = this.inside(mouseX, mouseY, row.x, row.y, row.w, row.h);
        Render2DUtil.drawRoundedRect(context.getMatrices(), row.x, row.y, row.w, row.h - 2, 5, hovered ? new Color(255, 255, 255, 12) : C_ROW);
        float labelY = row.y + 7;
        this.text(context, setting.getName(), row.x + 8, labelY, C_TEXT.getRGB(), false);

        if (setting instanceof BooleanSetting bool) {
            boolean value = bool.getValue();
            this.drawSwitch(context, bool, row.x + row.w - 40, row.y + 5, 28, 13, value, hovered);
            if (bool.hasParent()) {
                this.text(context, bool.isOpen() ? "-" : "+", row.x + row.w - 50, labelY, C_TEXT_DIM.getRGB(), false);
            }
            return;
        }
        if (setting instanceof SliderSetting slider) {
            String valueText = this.editingSetting == slider ? this.editBuffer + "_" : this.formatSlider(slider);
            this.text(context, valueText, row.x + row.w - 8 - this.width(valueText), labelY - 2, this.accent(230).getRGB(), false);
            float trackX = row.x + 8;
            float trackW = row.w - 16;
            float trackY = row.y + row.h - 7;
            Render2DUtil.drawRoundedRect(context.getMatrices(), trackX, trackY, trackW, 3, 1.5F, new Color(255, 255, 255, 24));
            float percent = (float) ((slider.getValue() - slider.getMin()) / Math.max(1.0E-9, slider.getMax() - slider.getMin()));
            percent = Math.max(0.0F, Math.min(1.0F, percent));
            Render2DUtil.drawRoundedRect(context.getMatrices(), trackX, trackY, trackW * percent, 3, 1.5F, this.accent(235));
            Render2DUtil.drawCircle(context.getMatrices(), trackX + trackW * percent, trackY + 1.5F, 4.0F, this.accent(255), 12);
            return;
        }
        if (setting instanceof EnumSetting<?> enumSetting) {
            String valueText = enumSetting.getValue().name();
            float pillW = Math.min(row.w * 0.52F, this.width(valueText) + 24);
            float pillX = row.x + row.w - pillW - 8;
            boolean open = this.enumOpen.contains(enumSetting);
            Render2DUtil.drawRoundedRect(context.getMatrices(), pillX, row.y + 3, pillW, 16, 5, new Color(255, 255, 255, 12));
            this.text(context, valueText, pillX + 7, row.y + 7, C_TEXT.getRGB(), false);
            this.text(context, open ? "-" : "+", pillX + pillW - 11, row.y + 7, C_TEXT_DIM.getRGB(), false);
            if (open) {
                for (int i = 0; i < row.options.size(); i++) {
                    OptionGeo option = row.options.get(i);
                    boolean optionHover = this.inside(mouseX, mouseY, option.x, option.y, option.w, option.h);
                    boolean selected = enumSetting.getValue().name().equals(option.value.name());
                    if (optionHover) {
                        Render2DUtil.drawRoundedRect(context.getMatrices(), option.x, option.y, option.w, option.h - 2, 4, new Color(255, 255, 255, 12));
                    }
                    this.text(context, option.value.name(), option.x + 8, option.y + 4,
                            selected ? this.accent(255).getRGB() : C_TEXT_MUTED.getRGB(), selected);
                }
            }
            return;
        }
        if (setting instanceof ColorSetting colorSetting) {
            boolean injected = colorSetting.injectBoolean;
            if (injected) {
                this.drawSwitch(context, colorSetting, row.x + row.w - 88, row.y + 5, 24, 12, colorSetting.booleanValue, hovered);
            }
            Color value = colorSetting.getValue();
            Render2DUtil.drawRoundedRect(context.getMatrices(), row.x + row.w - 52, row.y + 5, 20, 12, 4, value);
            Render2DUtil.drawRoundedStroke(context.getMatrices(), row.x + row.w - 52, row.y + 5, 20, 12, 4, C_BORDER, 20);
            this.text(context, "Edit", row.x + row.w - 28, labelY, this.colorOpen.contains(colorSetting) ? this.accent(255).getRGB() : C_TEXT_DIM.getRGB(), false);
            if (this.colorOpen.contains(colorSetting) && row.picker != null) {
                this.drawPicker(context, colorSetting, row.picker, mouseX, mouseY);
            }
            return;
        }
        if (setting instanceof BindSetting bind) {
            String key = this.listeningBind == bind ? "Press key..." : bind.getKeyString();
            float pillW = this.width(key) + 16;
            float pillX = row.x + row.w - pillW - 8;
            Render2DUtil.drawRoundedRect(context.getMatrices(), pillX, row.y + 3, pillW, 16, 5,
                    this.listeningBind == bind ? this.accent(70) : new Color(255, 255, 255, 12));
            this.text(context, key, pillX + 8, row.y + 7, this.listeningBind == bind ? this.accent(255).getRGB() : C_TEXT.getRGB(), false);
            return;
        }
        if (setting instanceof StringSetting stringSetting) {
            String value = this.editingSetting == stringSetting ? this.editBuffer + "_" : stringSetting.getValue();
            String shown = this.trim(value, row.w * 0.6F);
            this.text(context, shown, row.x + row.w - 8 - this.width(shown), labelY, C_TEXT_MUTED.getRGB(), false);
        }
    }

    private void drawPicker(DrawContext context, ColorSetting setting, PicGeo geo, int mouseX, int mouseY) {
        Render2DUtil.drawRoundedRect(context.getMatrices(), geo.svX - 6, geo.svY - 6, geo.svW + 12, geo.height + 10, 6, new Color(0, 0, 0, 46));
        float[] hsb = this.hsb(setting);
        if (this.draggingColor != setting) {
            hsb = Color.RGBtoHSB(setting.getValue().getRed(), setting.getValue().getGreen(), setting.getValue().getBlue(), null);
            this.hsbCache.put(setting, hsb);
        }
        Color current = setting.getValue();
        int hueColor = Color.HSBtoRGB(hsb[0], 1.0F, 1.0F);
        Render2DUtil.horizontalGradient(context.getMatrices(), geo.svX, geo.svY, geo.svX + geo.svW, geo.svY + geo.svH,
                Color.WHITE, new Color(hueColor));
        Render2DUtil.verticalGradient(context.getMatrices(), geo.svX, geo.svY, geo.svX + geo.svW, geo.svY + geo.svH,
                new Color(0, 0, 0, 0), new Color(0, 0, 0, 255));
        float markerX = geo.svX + hsb[1] * geo.svW;
        float markerY = geo.svY + (1.0F - hsb[2]) * geo.svH;
        Render2DUtil.drawCircle(context.getMatrices(), markerX, markerY, 3.2F, Color.WHITE, 10);
        Render2DUtil.drawCircle(context.getMatrices(), markerX, markerY, 2.0F, new Color(hueColor), 10);

        // Hue
        for (int i = 0; i < 6; i++) {
            int c1 = Color.HSBtoRGB(i / 6.0F, 1.0F, 1.0F);
            int c2 = Color.HSBtoRGB((i + 1) / 6.0F, 1.0F, 1.0F);
            Render2DUtil.horizontalGradient(context.getMatrices(), geo.hueX + geo.hueW * i / 6.0F, geo.hueY,
                    geo.hueX + geo.hueW * (i + 1) / 6.0F, geo.hueY + geo.hueH, new Color(c1), new Color(c2));
        }
        Render2DUtil.drawRect(context.getMatrices(), geo.hueX + geo.hueW * hsb[0] - 1, geo.hueY - 1, 2.0F, geo.hueH + 2.0F, Color.WHITE.getRGB());

        // Alpha
        Render2DUtil.horizontalGradient(context.getMatrices(), geo.alphaX, geo.alphaY, geo.alphaX + geo.alphaW, geo.alphaY + geo.alphaH,
                new Color(current.getRed(), current.getGreen(), current.getBlue(), 255),
                new Color(current.getRed(), current.getGreen(), current.getBlue(), 0));
        float alphaPercent = current.getAlpha() / 255.0F;
        Render2DUtil.drawRect(context.getMatrices(), geo.alphaX + geo.alphaW * alphaPercent - 1, geo.alphaY - 1, 2.0F, geo.alphaH + 2.0F, Color.WHITE.getRGB());

        // 控制按钮
        this.drawChip(context, geo.copyRect, "Copy", this.inside(mouseX, mouseY, geo.copyRect));
        this.drawChip(context, geo.pasteRect, "Paste", this.inside(mouseX, mouseY, geo.pasteRect));
        this.drawChip(context, geo.syncRect, setting.sync ? "Sync: ON" : "Sync: OFF", this.inside(mouseX, mouseY, geo.syncRect), setting.sync);
        if (setting.injectBoolean) {
            this.drawChip(context, geo.powerRect, setting.booleanValue ? "Enabled" : "Disabled", this.inside(mouseX, mouseY, geo.powerRect), setting.booleanValue);
        }
        String hex = String.format("#%02X%02X%02X%02X", current.getAlpha(), current.getRed(), current.getGreen(), current.getBlue());
        this.text(context, hex, geo.svX, geo.copyRect.y - 15, C_TEXT_MUTED.getRGB(), false);
    }

    private void drawChip(DrawContext context, Rect rect, String label, boolean hovered) {
        this.drawChip(context, rect, label, hovered, false);
    }

    private void drawChip(DrawContext context, Rect rect, String label, boolean hovered, boolean active) {
        Render2DUtil.drawRoundedRect(context.getMatrices(), rect.x, rect.y, rect.w, rect.h, 4,
                active ? this.accent(70) : (hovered ? new Color(255, 255, 255, 20) : new Color(255, 255, 255, 10)));
        this.text(context, label, rect.x + 6, rect.y + 3, active ? this.accent(255).getRGB() : C_TEXT_MUTED.getRGB(), false);
    }

    // ================= 布局 =================

    private void buildLayout() {
        this.cards.clear();
        this.rows.clear();
        int sw = Math.max(1, mc.getWindow().getScaledWidth());
        int sh = Math.max(1, mc.getWindow().getScaledHeight());
        int margin = sw < 600 || sh < 400 ? 6 : 18;
        this.winW = Math.min(920, sw - margin * 2);
        this.winH = Math.min(620, sh - margin * 2);
        this.winX = (sw - this.winW) / 2;
        this.winY = (sh - this.winH) / 2;
        this.sideW = this.winW < 760 ? 150 : 210;

        float contentX = this.winX + this.sideW + 16;
        float contentW = this.winW - this.sideW - 32;
        float startY = this.winY + 58 + 8 - this.scroll;
        float y = startY;
        List<Module> modules = this.filteredModules();
        for (Module module : modules) {
            float expand = this.expandAnim.getOrDefault(module, 0.0F);
            List<RowGeo> cardRows = new ArrayList<>();
            float expandedHeight = this.buildRows(module, contentX, y + HEADER_H, contentW, cardRows);
            float extra = expandedHeight * expand;
            CardGeo card = new CardGeo(module, contentX, y, contentW, HEADER_H + extra, cardRows);
            this.cards.add(card);
            if (expand > 0.02F) {
                this.rows.addAll(cardRows);
            }
            y += card.h + 8;
        }
        this.contentHeight = Math.max(0.0F, y - startY + 8);
        float maxScroll = Math.max(0.0F, this.contentHeight - (this.winH - 58 - 16));
        this.scrollTarget = Math.max(0.0F, Math.min(this.scrollTarget, maxScroll));
        this.scroll = Math.max(0.0F, Math.min(this.scroll, maxScroll));
    }

    /** 计算模块设置行并返回展开后的总高度。 */
    private float buildRows(Module module, float x, float startY, float width, List<RowGeo> out) {
        float y = startY + 6;
        for (Setting setting : module.getSettings()) {
            if (setting.isHidden() || !setting.isVisible()) {
                continue;
            }
            float rowH = ROW_H;
            RowGeo row = new RowGeo(setting, x + 8, y, width - 16);
            if (setting instanceof EnumSetting<?> enumSetting) {
                rowH += 2;
                if (this.enumOpen.contains(enumSetting)) {
                    Enum<?>[] values = enumSetting.getValue().getDeclaringClass().getEnumConstants();
                    for (int i = 0; i < values.length; i++) {
                        row.options.add(new OptionGeo(values[i], row.x + 4, row.y + ROW_H + i * OPTION_H, row.w - 8, OPTION_H));
                    }
                    rowH += values.length * OPTION_H + 2;
                }
            } else if (setting instanceof ColorSetting colorSetting) {
                rowH += 2;
                if (this.colorOpen.contains(colorSetting)) {
                    PicGeo geo = this.buildPicker(colorSetting, row.x + 8, row.y + ROW_H + 2, row.w - 16);
                    row.picker = geo;
                    rowH += geo.height + 4;
                }
            }
            row.h = rowH;
            out.add(row);
            y += rowH + 2;
        }
        return Math.max(0.0F, y - startY + 4);
    }

    private PicGeo buildPicker(ColorSetting setting, float x, float y, float width) {
        float gap = 8;
        float svW = Math.min(150.0F, width);
        float svH = Math.min(PICKER_SV_H, Math.max(36.0F, width * 0.35F));
        PicGeo geo = new PicGeo();
        geo.svX = x;
        geo.svY = y;
        geo.svW = svW;
        geo.svH = svH;
        geo.hueX = x;
        geo.hueY = y + svH + 5;
        geo.hueW = svW;
        geo.hueH = PICKER_BAR_H;
        geo.alphaX = x;
        geo.alphaY = geo.hueY + PICKER_BAR_H + 5;
        geo.alphaW = svW;
        geo.alphaH = PICKER_BAR_H;
        float buttonY = geo.alphaY + PICKER_BAR_H + 24;
        float chipW = Math.max(52.0F, (width - gap) / 2.0F);
        geo.copyRect = new Rect(x, buttonY, chipW, 15);
        geo.pasteRect = new Rect(x + chipW + gap, buttonY, chipW, 15);
        float secondY = buttonY + 19;
        geo.syncRect = new Rect(x, secondY, chipW, 15);
        geo.powerRect = new Rect(x + chipW + gap, secondY, chipW, 15);
        geo.height = (secondY + 15) - y;
        return geo;
    }

    private List<Module> filteredModules() {
        String q = this.query.trim().toLowerCase(Locale.ROOT);
        List<Module> list = new ArrayList<>();
        if (q.isEmpty()) {
            for (Module module : Vermillion.MODULE.getModules()) {
                if (module.getCategory() == this.category && !module.hideInModuleList()) {
                    list.add(module);
                }
            }
            list.sort(Comparator.comparing(Module::getName));
            return list;
        }
        for (Module module : Vermillion.MODULE.getModules()) {
            if (module.hideInModuleList()) {
                continue;
            }
            MatchData data = MatchData.of(module, q);
            if (data != null) {
                this.matchCache.put(module, data);
                list.add(module);
            }
        }
        list.sort(Comparator.comparingInt((Module module) -> {
            MatchData data = this.matchCache.get(module);
            return data == null ? Integer.MAX_VALUE : -data.score;
        }).thenComparing(Module::getName));
        return list;
    }

    private final Map<Module, MatchData> matchCache = new HashMap<>();

    private MatchData matchOf(Module module) {
        if (this.query.trim().isEmpty()) {
            return null;
        }
        return this.matchCache.get(module);
    }

    private int countModules(Module.Category category) {
        int count = 0;
        for (Module module : Vermillion.MODULE.getModules()) {
            if (module.getCategory() == category && !module.hideInModuleList()) {
                count++;
            }
        }
        return count;
    }

    // ================= 交互 =================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.buildLayout();
        int mx = (int) mouseX;
        int my = (int) mouseY;

        if (!this.inside(mx, my, this.winX, this.winY, this.winW, this.winH)) {
            this.beginClose();
            return true;
        }

        // 先处理正在监听/编辑的状态
        if (this.listeningBind != null) {
            this.listeningBind.setValue(button == 0 ? -2 : -button - 2);
            this.listeningBind = null;
            this.suppressNextChar = false;
            Item.sound();
            return true;
        }
        if (this.editingSetting != null) {
            this.commitEditing();
        }

        // 关闭按钮
        if (this.inside(mx, my, this.winX + this.winW - 30, this.winY + 10, 22, 22)) {
            this.beginClose();
            return true;
        }

        // 搜索框
        int searchY = this.winY + 18 + 40;
        if (this.inside(mx, my, this.winX + 14, searchY, this.sideW - 28, 30)) {
            this.searchFocused = true;
            return true;
        }
        this.searchFocused = false;

        // 分类
        int catY = this.categoryStartY();
        int catH = this.categoryItemHeight();
        int catStep = this.categoryStep();
        for (Module.Category cat : Module.Category.values()) {
            if (this.inside(mx, my, this.winX + 14, catY, this.sideW - 28, catH)) {
                this.category = cat;
                this.query = "";
                this.scroll = 0.0F;
                this.scrollTarget = 0.0F;
                Item.sound();
                return true;
            }
            catY += catStep;
        }

        int viewportTop = this.winY + 58;
        int viewportBottom = this.winY + this.winH - 16;
        if (my >= viewportTop && my <= viewportBottom) {
            // 设置行（优先于卡片主体）
            for (RowGeo row : this.rows) {
                if (!this.inside(mx, my, row.x, row.y, row.w, row.h)) {
                    continue;
                }
                if (this.handleRowClick(row, mx, my, button)) {
                    return true;
                }
            }

            // 卡片
            for (int i = this.cards.size() - 1; i >= 0; i--) {
                CardGeo card = this.cards.get(i);
                if (!this.inside(mx, my, card.x, card.y, card.w, card.h)) {
                    continue;
                }
                if (this.inside(mx, my, card.x + card.w - 26, card.y, 26, HEADER_H)) {
                    this.toggleExpand(card.module);
                    Item.sound();
                    return true;
                }
                if (this.inside(mx, my, card.x + card.w - 56, card.y + 4, 28, HEADER_H - 8)) {
                    card.module.toggle();
                    Item.sound();
                    return true;
                }
                if (button == 0) {
                    card.module.toggle();
                    Item.sound();
                } else if (button == 1) {
                    this.toggleExpand(card.module);
                    Item.sound();
                }
                return true;
            }
        }
        return true;
    }

    private boolean handleRowClick(RowGeo row, int mx, int my, int button) {
        Setting setting = row.setting;
        if (setting instanceof BooleanSetting bool) {
            if (button == 1 && bool.hasParent()) {
                bool.setOpen(!bool.isOpen());
            } else if (button == 0) {
                bool.setValue(!bool.getValue());
            }
            Item.sound();
            return true;
        }
        if (setting instanceof SliderSetting slider) {
            if (button == 1) {
                this.editingSetting = slider;
                this.editBuffer = this.formatSlider(slider).replaceAll("[^0-9.\\-]", "");
            } else {
                this.draggingSlider = slider;
                this.dragTrackX = row.x + 8;
                this.dragTrackW = row.w - 16;
                this.applySlider(slider, mx);
                Item.sound();
            }
            return true;
        }
        if (setting instanceof EnumSetting<?> enumSetting) {
            if (button == 1) {
                if (!this.enumOpen.remove(enumSetting)) {
                    this.enumOpen.add(enumSetting);
                }
            } else if (button == 0) {
                if (this.enumOpen.contains(enumSetting)) {
                    for (OptionGeo option : row.options) {
                        if (this.inside(mx, my, option.x, option.y, option.w, option.h)) {
                            enumSetting.setEnumValue(option.value.name());
                            this.enumOpen.remove(enumSetting);
                            Item.sound();
                            return true;
                        }
                    }
                }
                enumSetting.increaseEnum();
            }
            Item.sound();
            return true;
        }
        if (setting instanceof ColorSetting colorSetting) {
            if (row.picker != null) {
                PicGeo geo = row.picker;
                if (button == 0) {
                    if (this.inside(mx, my, geo.svX, geo.svY, geo.svW, geo.svH)) {
                        this.draggingColor = colorSetting;
                        this.colorDragMode = 0;
                        this.applyColorDrag(colorSetting, geo, mx, my);
                        return true;
                    }
                    if (this.inside(mx, my, geo.hueX, geo.hueY, geo.hueW, geo.hueH)) {
                        this.draggingColor = colorSetting;
                        this.colorDragMode = 1;
                        this.applyColorDrag(colorSetting, geo, mx, my);
                        return true;
                    }
                    if (this.inside(mx, my, geo.alphaX, geo.alphaY, geo.alphaW, geo.alphaH)) {
                        this.draggingColor = colorSetting;
                        this.colorDragMode = 2;
                        this.applyColorDrag(colorSetting, geo, mx, my);
                        return true;
                    }
                    if (this.inside(mx, my, geo.copyRect)) {
                        this.copyColor(colorSetting);
                        Item.sound();
                        return true;
                    }
                    if (this.inside(mx, my, geo.pasteRect)) {
                        this.pasteColor(colorSetting);
                        Item.sound();
                        return true;
                    }
                    if (this.inside(mx, my, geo.syncRect)) {
                        colorSetting.sync = !colorSetting.sync;
                        Item.sound();
                        return true;
                    }
                    if (colorSetting.injectBoolean && this.inside(mx, my, geo.powerRect)) {
                        colorSetting.booleanValue = !colorSetting.booleanValue;
                        Item.sound();
                        return true;
                    }
                }
            }
            if (button == 1) {
                if (!this.colorOpen.remove(colorSetting)) {
                    this.colorOpen.add(colorSetting);
                }
                Item.sound();
                return true;
            }
            if (button == 0 && colorSetting.injectBoolean) {
                colorSetting.booleanValue = !colorSetting.booleanValue;
                Item.sound();
                return true;
            }
            return true;
        }
        if (setting instanceof BindSetting bind) {
            if (button == 1) {
                bind.setValue(-1);
                Item.sound();
            } else {
                this.listeningBind = bind;
                Item.sound();
            }
            return true;
        }
        if (setting instanceof StringSetting stringSetting) {
            this.editingSetting = stringSetting;
            this.editBuffer = stringSetting.getValue();
            return true;
        }
        return false;
    }

    private void toggleExpand(Module module) {
        if (!this.expanded.remove(module)) {
            this.expanded.add(module);
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.draggingSlider = null;
        this.draggingColor = null;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (this.draggingSlider != null) {
            this.applySlider(this.draggingSlider, (float) mouseX);
            return true;
        }
        if (this.draggingColor != null && this.activePickerGeo != null) {
            this.applyColorDrag(this.draggingColor, this.activePickerGeo, (float) mouseX, (float) mouseY);
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.inside((int) mouseX, (int) mouseY, this.winX + this.sideW, this.winY, this.winW - this.sideW, this.winH)) {
            this.scrollTarget -= verticalAmount * 32.0F;
            float max = Math.max(0.0F, this.contentHeight - this.viewportHeight);
            this.scrollTarget = Math.max(0.0F, Math.min(this.scrollTarget, max));
            return true;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 正在编辑数值/文本
        if (this.editingSetting != null) {
            boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.editingSetting = null;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                this.commitEditing();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!this.editBuffer.isEmpty()) {
                    this.editBuffer = this.editBuffer.substring(0, this.editBuffer.length() - 1);
                }
                return true;
            }
            if (ctrl && keyCode == GLFW.GLFW_KEY_V) {
                this.editBuffer += SelectionManager.getClipboard(mc);
                return true;
            }
            return true;
        }
        // 绑定监听
        if (this.listeningBind != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.listeningBind.setValue(-1);
            } else if (keyCode == GLFW.GLFW_KEY_DELETE) {
                this.listeningBind.setValue(-1);
            } else {
                this.listeningBind.setValue(keyCode);
                // 可打印字符会在 keyPressed 后继续触发 charTyped，需要吞掉这一次事件
                if (keyCode >= GLFW.GLFW_KEY_SPACE && keyCode <= GLFW.GLFW_KEY_GRAVE_ACCENT) {
                    this.suppressNextChar = true;
                }
            }
            this.listeningBind = null;
            Item.sound();
            return true;
        }
        // 搜索
        if (this.searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (this.query.isEmpty()) {
                    this.searchFocused = false;
                } else {
                    this.query = "";
                    this.scroll = 0.0F;
                    this.scrollTarget = 0.0F;
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER) {
                this.searchFocused = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!this.query.isEmpty()) {
                    this.query = this.query.substring(0, this.query.length() - 1);
                    this.scroll = 0.0F;
                    this.scrollTarget = 0.0F;
                }
                return true;
            }
            if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && keyCode == GLFW.GLFW_KEY_V) {
                this.query += SelectionManager.getClipboard(mc);
                return true;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.beginClose();
            return true;
        }
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && keyCode == GLFW.GLFW_KEY_F) {
            this.searchFocused = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (Character.isISOControl(chr)) {
            return true;
        }
        if (this.suppressNextChar) {
            this.suppressNextChar = false;
            return true;
        }
        if (this.editingSetting != null) {
            if (this.editingSetting instanceof SliderSetting) {
                if ((chr >= '0' && chr <= '9') || chr == '.' || chr == '-') {
                    this.editBuffer += chr;
                }
            } else {
                this.editBuffer += chr;
            }
            return true;
        }
        if (this.searchFocused) {
            this.query += chr;
            this.scroll = 0.0F;
            this.scrollTarget = 0.0F;
            return true;
        }
        // 直接键入时聚焦搜索
        this.searchFocused = true;
        this.query += chr;
        return true;
    }

    private void beginClose() {
        if (!this.closing) {
            this.closing = true;
            if (this.gui() != null && this.gui().guiSound.getValue()) {
                Item.sound();
            }
        }
    }

    private void commitEditing() {
        Setting setting = this.editingSetting;
        this.editingSetting = null;
        if (setting instanceof SliderSetting slider) {
            try {
                double value = Double.parseDouble(this.editBuffer);
                slider.setValue(Math.max(slider.getMin(), Math.min(slider.getMax(), value)));
            } catch (NumberFormatException ignored) {
            }
        } else if (setting instanceof StringSetting stringSetting) {
            stringSetting.setValue(this.editBuffer);
        }
        Item.sound();
    }

    private void applySlider(SliderSetting slider, float mouseX) {
        float percent = (mouseX - this.dragTrackX) / Math.max(1.0F, this.dragTrackW);
        percent = Math.max(0.0F, Math.min(1.0F, percent));
        double value = slider.getMin() + (slider.getMax() - slider.getMin()) * percent;
        slider.setValue(value);
    }

    private float[] hsb(ColorSetting setting) {
        return this.hsbCache.computeIfAbsent(setting, key -> Color.RGBtoHSB(
                key.getValue().getRed(), key.getValue().getGreen(), key.getValue().getBlue(), null));
    }

    private void applyColorDrag(ColorSetting setting, PicGeo geo, float mouseX, float mouseY) {
        this.activePickerGeo = geo;
        float[] hsb = this.hsb(setting);
        if (this.colorDragMode == 0) {
            hsb[1] = Math.max(0.0F, Math.min(1.0F, (mouseX - geo.svX) / geo.svW));
            hsb[2] = 1.0F - Math.max(0.0F, Math.min(1.0F, (mouseY - geo.svY) / geo.svH));
        } else if (this.colorDragMode == 1) {
            hsb[0] = Math.max(0.0F, Math.min(1.0F, (mouseX - geo.hueX) / geo.hueW));
        } else if (this.colorDragMode == 2) {
            int alpha = (int) (255.0F * (1.0F - Math.max(0.0F, Math.min(1.0F, (mouseX - geo.alphaX) / geo.alphaW))));
            Color color = setting.getValue();
            setting.setValue(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
            return;
        }
        Color rgb = new Color(Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]));
        setting.setValue(new Color(rgb.getRed(), rgb.getGreen(), rgb.getBlue(), setting.getValue().getAlpha()));
    }

    private void copyColor(ColorSetting setting) {
        Color color = setting.getValue();
        String hex = String.format("#%02X%02X%02X%02X", color.getAlpha(), color.getRed(), color.getGreen(), color.getBlue());
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(hex), null);
        CommandManager.sendMessage("§a[ModernGUI] §f颜色已复制: " + hex);
    }

    private void pasteColor(ColorSetting setting) {
        try {
            String text = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if (text == null) {
                return;
            }
            text = text.trim();
            if (text.startsWith("#") && text.length() >= 7) {
                int a = text.length() >= 9 ? Integer.parseInt(text.substring(1, 3), 16) : 255;
                int r = Integer.parseInt(text.substring(3, 5), 16);
                int g = Integer.parseInt(text.substring(5, 7), 16);
                int b = Integer.parseInt(text.substring(7, 9), 16);
                setting.setValue(new Color(r, g, b, a));
            } else {
                String[] parts = text.split(",");
                if (parts.length >= 3) {
                    setting.setValue(new Color(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim())));
                }
            }
            CommandManager.sendMessage("§a[ModernGUI] §f颜色已粘贴");
        } catch (Throwable throwable) {
            CommandManager.sendMessage("§c[ModernGUI] §f颜色格式错误，请使用 #AARRGGBB");
        }
    }

    // ================= 工具 =================

    private void text(DrawContext context, String value, float x, float y, int color, boolean bold) {
        TextUtil.drawString(context, value, x, y, color, this.useFont(), this.useShadow());
    }

    /** 按比例绘制文本，用于建立模块名称与设置文字的字号层级。 */
    private void textScaled(DrawContext context, String value, float x, float y, int color, float scale) {
        context.getMatrices().push();
        context.getMatrices().translate(x, y, 0.0F);
        context.getMatrices().scale(scale, scale, 1.0F);
        TextUtil.drawString(context, value, 0.0, 0.0, color, this.useFont(), this.useShadow());
        context.getMatrices().pop();
    }

    private float width(String value) {
        return this.useFont() ? FontManager.ui.getWidth(value) : mc.textRenderer.getWidth(value);
    }

    private float textHeight(float scale) {
        float height = this.useFont() ? FontManager.getFontHeight() : mc.textRenderer.fontHeight;
        return height * scale;
    }

    private String trim(String value, float maxWidth) {
        if (value == null) {
            return "";
        }
        if (this.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int low = 0;
        int high = value.length();
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (this.width(value.substring(0, mid) + ellipsis) <= maxWidth) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return value.substring(0, low) + ellipsis;
    }

    private void drawHighlighted(DrawContext context, String value, List<Integer> indices, float x, float y, int base, int highlight, float scale) {
        if (value == null || value.isEmpty()) {
            return;
        }
        Set<Integer> marked = new HashSet<>(indices);
        float cursor = x;
        int i = 0;
        while (i < value.length()) {
            boolean matched = marked.contains(i);
            int start = i;
            while (i < value.length() && marked.contains(i) == matched) {
                i++;
            }
            String part = value.substring(start, i);
            int color = matched ? highlight : base;
            if (scale == 1.0F) {
                this.text(context, part, cursor, y, color, matched);
            } else {
                this.textScaled(context, part, cursor, y, color, scale);
            }
            cursor += this.width(part) * scale;
        }
    }

    private boolean inside(int mouseX, int mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private boolean inside(int mouseX, int mouseY, Rect rect) {
        return this.inside(mouseX, mouseY, rect.x, rect.y, rect.w, rect.h);
    }

    private String formatSlider(SliderSetting slider) {
        double value = slider.getValue();
        String number = slider.getIncrement() >= 1.0 ? String.valueOf((int) value) : String.format(Locale.ROOT, "%.2f", value);
        return number + slider.getSuffix();
    }

    private String categoryName(Module.Category category) {
        return switch (category) {
            case Combat -> "Combat";
            case Misc -> "Misc";
            case Render -> "Render";
            case Movement -> "Movement";
            case Player -> "Player";
            case Exploit -> "Exploit";
            case Client -> "Client";
            case Mace -> "Mace";
            case Spear -> "Spear";
        };
    }

    private String categoryDescription(Module.Category category) {
        return switch (category) {
            case Combat -> "战斗与对拼";
            case Misc -> "杂项功能";
            case Render -> "视觉与渲染";
            case Movement -> "移动与位移";
            case Player -> "玩家辅助";
            case Exploit -> "漏洞利用";
            case Client -> "客户端设置";
            case Mace -> "重锤相关";
            case Spear -> "长矛相关";
        };
    }

    // ================= 数据类 =================

    private static final class Rect {
        float x;
        float y;
        float w;
        float h;

        Rect(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static final class PicGeo {
        float svX;
        float svY;
        float svW;
        float svH;
        float hueX;
        float hueY;
        float hueW;
        float hueH;
        float alphaX;
        float alphaY;
        float alphaW;
        float alphaH;
        float height;
        Rect copyRect;
        Rect pasteRect;
        Rect syncRect;
        Rect powerRect;
    }

    private static final class OptionGeo {
        final Enum<?> value;
        final float x;
        final float y;
        final float w;
        final float h;

        OptionGeo(Enum<?> value, float x, float y, float w, float h) {
            this.value = value;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static final class RowGeo {
        final Setting setting;
        final float x;
        final float y;
        final float w;
        float h;
        final List<OptionGeo> options = new ArrayList<>();
        PicGeo picker;

        RowGeo(Setting setting, float x, float y, float w) {
            this.setting = setting;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = ROW_H;
        }
    }

    private static final class CardGeo {
        final Module module;
        final float x;
        final float y;
        final float w;
        final float h;
        final List<RowGeo> rows;

        CardGeo(Module module, float x, float y, float w, float h, List<RowGeo> rows) {
            this.module = module;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.rows = rows;
        }
    }

    private static final class MatchData {
        final int score;
        final List<Integer> nameIndices;
        final List<Integer> descIndices;

        MatchData(int score, List<Integer> nameIndices, List<Integer> descIndices) {
            this.score = score;
            this.nameIndices = nameIndices;
            this.descIndices = descIndices;
        }

        static MatchData of(Module module, String query) {
            List<Integer> nameBest = null;
            int nameScore = -1;
            for (String candidate : new String[]{module.getDisplayName(), module.getName(), module.getChinese()}) {
                if (candidate == null) {
                    continue;
                }
                List<Integer> indices = fuzzy(candidate, query);
                if (indices != null) {
                    int score = score(candidate, indices, query);
                    if (score > nameScore) {
                        nameScore = score;
                        nameBest = indices;
                    }
                }
            }
            List<Integer> descBest = null;
            int descScore = -1;
            String description = module.getDescription();
            if (description != null) {
                List<Integer> indices = fuzzy(description, query);
                if (indices != null) {
                    descScore = score(description, indices, query);
                    descBest = indices;
                }
            }
            if (nameBest == null && descBest == null) {
                return null;
            }
            int total = Math.max(nameScore, descScore);
            return new MatchData(total, nameBest == null ? List.of() : nameBest, descBest == null ? List.of() : descBest);
        }

        private static int score(String text, List<Integer> indices, String query) {
            int score = 0;
            for (int i = 0; i < indices.size(); i++) {
                score += 8;
                if (i > 0 && indices.get(i) == indices.get(i - 1) + 1) {
                    score += 14;
                }
                if (indices.get(i) == 0) {
                    score += 18;
                }
            }
            score -= Math.max(0, text.length() - query.length()) / 3;
            return score;
        }

        private static List<Integer> fuzzy(String text, String query) {
            String source = text.toLowerCase(Locale.ROOT);
            String needle = query.toLowerCase(Locale.ROOT);
            List<Integer> indices = new ArrayList<>();
            int index = 0;
            for (int i = 0; i < needle.length(); i++) {
                char c = needle.charAt(i);
                int found = source.indexOf(c, index);
                if (found < 0) {
                    return null;
                }
                indices.add(found);
                index = found + 1;
            }
            return indices;
        }
    }
}
