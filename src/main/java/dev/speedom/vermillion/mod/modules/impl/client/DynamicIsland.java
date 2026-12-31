package dev.speedom.vermillion.mod.modules.impl.client;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.Render2DEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.render.Render2DUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.BrewingStandScreenHandler;
import net.minecraft.screen.FurnaceScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Identifier;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 灵动岛 HUD：完整移植自 AstronautReborn（去除 NanoVG 依赖，改用 DrawContext / Render2DUtil）。
 */
public class DynamicIsland extends Module {

    public static DynamicIsland INSTANCE;

    // ---------- General ----------
    private final StringSetting clientName = add(new StringSetting("ClientName", "Vermillion"));
    private final EnumSetting<Style> style = add(new EnumSetting<>("Style", Style.NewOpai));

    // ---------- Animation ----------
    private final SliderSetting bounceTension = add(new SliderSetting("BounceTension", 0.2, 0.01, 1.0, 0.01));
    private final SliderSetting bounceFriction = add(new SliderSetting("BounceFriction", 0.55, 0.01, 1.0, 0.01));
    private final SliderSetting animationSpeed = add(new SliderSetting("AnimationSpeed", 0.65, 0.2, 2.0, 0.05));

    // ---------- Identity ----------
    private final BooleanSetting customIp = add(new BooleanSetting("CustomIP", false));
    private final StringSetting ip = add(new StringSetting("IP", "hidden.ip", customIp::getValue));

    // ---------- Color ----------
    private final ColorSetting accentColor = add(new ColorSetting("Accent", new Color(255, 255, 255)));
    private final SliderSetting backgroundAlpha = add(new SliderSetting("BackgroundAlpha", 160, 0, 255));

    // ---------- Shadow ----------
    private final BooleanSetting shadow = add(new BooleanSetting("Shadow", true));
    private final SliderSetting shadowRadius = add(new SliderSetting("ShadowRadius", 14.0, 1.0, 50.0, 1.0, shadow::getValue));

    // ---------- Blur ----------
    private final BooleanSetting blur = add(new BooleanSetting("Blur", true));
    private final SliderSetting blurStrength = add(new SliderSetting("BlurStrength", 10.0, 1.0, 50.0, 1.0, blur::getValue));

    // ---------- Notifications ----------
    private final BooleanSetting moduleNotify = add(new BooleanSetting("ModuleToggleBanner", true));
    private final SliderSetting notifyDuration = add(new SliderSetting("NotifyTime(ms)", 2200, 500, 8000, 50, moduleNotify::getValue));
    private final ColorSetting buttonColor = add(new ColorSetting("ButtonColor", new Color(118, 185, 0, 255), moduleNotify::getValue));

    // ---------- Scaffold ----------
    private final BooleanSetting scaffoldMode = add(new BooleanSetting("ScaffoldPanel", true));
    private final ColorSetting scaffoldTheme = add(new ColorSetting("ScaffoldTheme", new Color(65, 130, 225), scaffoldMode::getValue));
    private final SliderSetting maxBlocks = add(new SliderSetting("MaxBlocks", 576, 64, 2304, 1, scaffoldMode::getValue));
    private final SliderSetting bpsUpdateInterval = add(new SliderSetting("BpsUpdate(ms)", 100, 50, 500, 10, scaffoldMode::getValue));

    // ---------- Container preview ----------
    private final BooleanSetting containerPanel = add(new BooleanSetting("ContainerPreview", true));

    // ---------- Tab list ----------
    private final BooleanSetting tabListPanel = add(new BooleanSetting("TabListPanel", true));
    private final BooleanSetting tabListHeads = add(new BooleanSetting("TabListHeads", true, tabListPanel::getValue));
    private final SliderSetting tabRows = add(new SliderSetting("TabRows", 20, 8, 30, 1, tabListPanel::getValue));

    // ---------- Layout constants ----------
    private static final float NOTIFY_HEIGHT = 38f;
    private static final float NORMAL_HEIGHT = 28f;
    private static final float ISLAND_TOP_MARGIN = 8f;

    // ---------- Animation state ----------
    private float animX = 0f;
    private float animWidth = 120f;
    private float animHeight = NORMAL_HEIGHT;
    private float velX = 0f;
    private float velWidth = 0f;
    private float velHeight = 0f;

    private float progressBarWidth = 0f;
    private float velProgressBar = 0f;
    private double animatedBps = 0.0;
    private float currentAnimationDeltaSeconds = 1f / 60f;
    private long lastAnimationTick = -1L;

    // ---------- BPS tracking ----------
    private double prevPosX;
    private double prevPosZ;
    private long lastBpsUpdate;
    private double displayedBps;

    // ---------- Container flash overlay ----------
    private float[] containerFlash;

    // ---------- Notification state ----------
    private final HashMap<Module, Boolean> prevModuleStates = new HashMap<>();
    private final CopyOnWriteArrayList<ToggleNotification> notifications = new CopyOnWriteArrayList<>();

    public DynamicIsland() {
        super("DynamicIsland", Module.Category.Client);
        this.setChinese("灵动岛");
        INSTANCE = this;
    }

    // =====================================================================================
    // 对外接口（模块切换横幅）
    // =====================================================================================

    public void addToggle(Module module, boolean enabled) {
        if (!moduleNotify.getValue() || module == this) return;
        showToggleNotification(module.getDisplayName(), enabled);
    }

    public void showToggleNotification(String moduleName, boolean enabled) {
        long duration = (long) notifyDuration.getValue();
        ToggleNotification existing = null;
        for (ToggleNotification n : notifications) {
            if (n.moduleName.equalsIgnoreCase(moduleName)) {
                existing = n;
                break;
            }
        }
        if (existing != null) {
            existing.update(enabled, duration);
        } else {
            notifications.add(new ToggleNotification(moduleName, enabled, duration));
        }
    }

    public boolean shouldSuppressVanillaTabList() {
        return isOn()
                && style.getValue() != Style.None
                && tabListPanel.getValue()
                && mc != null
                && mc.options != null
                && mc.options.playerListKey.isPressed();
    }

    @Override
    public void onDisable() {
        notifications.clear();
        prevModuleStates.clear();
        containerFlash = null;
        lastAnimationTick = -1L;
    }

    // =====================================================================================
    // Tick：BPS 采样 + 模块切换检测
    // =====================================================================================

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;

        double dx = mc.player.getX() - prevPosX;
        double dz = mc.player.getZ() - prevPosZ;
        double currentBps = Math.sqrt(dx * dx + dz * dz) * 20.0;

        long now = System.currentTimeMillis();
        if (now - lastBpsUpdate >= (long) bpsUpdateInterval.getValue()) {
            displayedBps = currentBps;
            lastBpsUpdate = now;
        }
        prevPosX = mc.player.getX();
        prevPosZ = mc.player.getZ();

        if (!moduleNotify.getValue() || Vermillion.MODULE == null) return;
        for (Module module : Vermillion.MODULE.getModules()) {
            Boolean prev = prevModuleStates.get(module);
            boolean current = module.isOn();
            if (prev == null) {
                prevModuleStates.put(module, current);
                continue;
            }
            if (prev != current) {
                prevModuleStates.put(module, current);
                if (module != this) {
                    showToggleNotification(module.getDisplayName(), current);
                }
            }
        }
    }

    // =====================================================================================
    // Render
    // =====================================================================================

    @EventListener
    public void onRender2D(Render2DEvent event) {
        if (mc.getWindow() == null || style.getValue() == Style.None) return;
        DrawContext ctx = event.drawContext;
        if (ctx == null) return;

        updateNotifications();

        int screenWidth = mc.getWindow().getScaledWidth();
        RenderRequest request = pickRenderTarget(screenWidth);
        if (request == null) return;

        currentAnimationDeltaSeconds = getAnimationDeltaSeconds();

        float[] xs = spring(animX, request.x, velX, currentAnimationDeltaSeconds);
        animX = xs[0];
        velX = xs[1];

        float[] ws = spring(animWidth, request.width, velWidth, currentAnimationDeltaSeconds);
        animWidth = Math.max(0f, ws[0]);
        velWidth = ws[1];

        float[] hs = spring(animHeight, request.height, velHeight, currentAnimationDeltaSeconds);
        animHeight = Math.max(0f, hs[0]);
        velHeight = hs[1];

        float radius = animHeight > 30f ? 14f : animHeight / 2f;
        float drawX = animX;
        float drawY = ISLAND_TOP_MARGIN;
        float drawW = animWidth;
        float drawH = animHeight;

        // 1) 液体玻璃背景：与 ClickGUI 使用同一后处理着色器，保持视觉统一
        if (blur.getValue() && Vermillion.BLUR != null && drawW > 1f && drawH > 1f) {
            try {
                Vermillion.BLUR.applyLiquidGlass(blurStrength.getValueFloat(), drawX, drawY, drawW, drawH, radius, 1.0f);
            } catch (Throwable ignored) {
            }
        }

        // 2) 阴影
        if (shadow.getValue()) {
            drawShadow(ctx, drawX, drawY, drawW, drawH, radius, shadowRadius.getValueFloat());
        }

        // 3) 背景胶囊 + 液体玻璃高光边缘
        int bgAlpha = (int) clamp((float) backgroundAlpha.getValue(), 0f, 255f);
        rrect(ctx, drawX, drawY, drawW, drawH, radius, new Color(0, 0, 0, bgAlpha).getRGB());
        if (bgAlpha > 8) {
            strokeSquircle(ctx, drawX, drawY, drawW, drawH, radius, 1f, new Color(255, 255, 255, 52).getRGB());
            if (drawW > radius * 2f + 2f && drawH > 6f) {
                strokeSquircle(ctx, drawX + 1f, drawY + 1f, drawW - 2f, drawH - 2f, Math.max(1f, radius - 1f), 1f,
                        new Color(255, 255, 255, 20).getRGB());
                Render2DUtil.drawLine(ctx.getMatrices(), drawX + radius, drawY + 1.2f,
                        drawX + drawW - radius, drawY + 1.2f, new Color(255, 255, 255, 68).getRGB());
                Render2DUtil.drawLine(ctx.getMatrices(), drawX + radius, drawY + drawH - 1.2f,
                        drawX + drawW - radius, drawY + drawH - 1.2f, new Color(176, 218, 255, 32).getRGB());
            }
        }

        // 4) 内容（裁剪到岛内）
        boolean scissored = false;
        try {
            ctx.enableScissor((int) drawX, (int) drawY, (int) (drawX + drawW), (int) (drawY + drawH));
            scissored = true;
        } catch (Throwable ignored) {
        }
        switch (request.mode) {
            case NORMAL -> renderWatermark(ctx, drawX, drawY, drawW, drawH);
            case TABLIST -> renderTabList(ctx, drawX, drawY, request);
            case SCAFFOLD -> renderScaffold(ctx, drawX, drawY, drawW, drawH);
            case CONTAINER -> renderContainerSlots(ctx, drawX, drawY, request);
            case NOTIFICATIONS -> renderNotificationStack(ctx, drawX, drawY);
        }
        if (scissored) {
            ctx.disableScissor();
        }

        // 5) 物品图标 / Tab 头像
        if (request.mode == Mode.CONTAINER && request.handler != null) {
            drawContainerItems(ctx, drawX, drawY, request);
        }
        if (request.mode == Mode.TABLIST && tabListHeads.getValue()) {
            drawTabListHeads(ctx, drawX, drawY, request);
        }
    }

    // =====================================================================================
    // 模式选择
    // =====================================================================================

    private RenderRequest pickRenderTarget(int screenWidth) {
        // 1. Tab 列表面板
        if (tabListPanel.getValue() && mc.options.playerListKey.isPressed() && mc.getNetworkHandler() != null) {
            TabListLayout layout = buildTabListLayout(getSortedTabPlayers());
            return new RenderRequest(Mode.TABLIST, (screenWidth - layout.width) / 2f, layout.width, layout.height, null, 0, layout);
        }

        // 2. Scaffold 面板
        if (scaffoldMode.getValue() && isModuleOn("Scaffold")) {
            float w = 200f;
            float h = 60f;
            return new RenderRequest(Mode.SCAFFOLD, (screenWidth - w) / 2f, w, h, null, 0, null);
        }

        // 3. 容器预览
        if (containerPanel.getValue() && mc.player != null && isPreviewHandler(mc.player.currentScreenHandler)) {
            ScreenHandler handler = mc.player.currentScreenHandler;
            int slots = getPreviewSlotCount(handler);
            if (slots > 0) {
                int columns = handler instanceof GenericContainerScreenHandler ? 9 : Math.max(1, slots);
                int rows = (slots + columns - 1) / columns;
                float w = Math.max(140f, columns * 18f + 16f);
                float h = rows * 18f + 16f;
                return new RenderRequest(Mode.CONTAINER, (screenWidth - w) / 2f, w, h, handler, slots, null);
            }
        }

        // 4. 模块切换堆叠（仅 NewOpai 折叠进岛内）
        if (moduleNotify.getValue() && !notifications.isEmpty() && style.getValue() == Style.NewOpai) {
            float w = Math.max(200f, calculateMaxNotificationWidth());
            float h = notifications.size() * NOTIFY_HEIGHT;
            return new RenderRequest(Mode.NOTIFICATIONS, (screenWidth - w) / 2f, w, h, null, 0, null);
        }

        // 5. 默认水印
        float w = calculateWatermarkWidth();
        return new RenderRequest(Mode.NORMAL, (screenWidth - w) / 2f, w, NORMAL_HEIGHT, null, 0, null);
    }

    // =====================================================================================
    // Tab 列表
    // =====================================================================================

    private static final class TabListLayout {
        final List<PlayerListEntry> players;
        final float width;
        final float height;
        final float columnWidth;
        final int rowsPerColumn;
        final int columns;
        final float titleHeight = 24f;
        final float rowHeight = 12f;

        TabListLayout(List<PlayerListEntry> players, float width, float height,
                      float columnWidth, int rowsPerColumn, int columns) {
            this.players = players;
            this.width = width;
            this.height = height;
            this.columnWidth = columnWidth;
            this.rowsPerColumn = rowsPerColumn;
            this.columns = columns;
        }
    }

    private List<PlayerListEntry> getSortedTabPlayers() {
        if (mc.getNetworkHandler() == null) return List.of();
        List<PlayerListEntry> players = new ArrayList<>(mc.getNetworkHandler().getListedPlayerListEntries());
        players.sort(Comparator.comparing(entry -> entry.getProfile().getName(), String.CASE_INSENSITIVE_ORDER));
        return players;
    }

    private TabListLayout buildTabListLayout(List<PlayerListEntry> players) {
        int rowsPerColumn = Math.max(1, tabRows.getValueInt());
        int columns = Math.max(1, (int) Math.ceil(players.size() / (double) rowsPerColumn));
        int rowsShown = players.isEmpty() ? 0 : Math.min(players.size(), rowsPerColumn);

        float widestSingle = 0f;
        for (PlayerListEntry player : players) {
            String name = player.getProfile().getName();
            String ping = player.getLatency() + "ms";
            float rowWidth = 12f + textWidth(name, 12f) + 6f + textWidth(ping, 12f);
            widestSingle = Math.max(widestSingle, rowWidth);
        }
        if (widestSingle <= 0f) widestSingle = 120f;

        float columnWidth = columns > 1 ? 140f : Math.max(90f, widestSingle);
        float titleWidth = textWidth("Player List (" + players.size() + ")", 20f);
        float listWidth = columns * columnWidth + Math.max(0, columns - 1) * 10f;
        float width = Math.max(listWidth, titleWidth) + 20f;
        float height = 24f + rowsShown * 12f + 22f;

        if (mc.getWindow() != null) {
            width = Math.min(width, mc.getWindow().getScaledWidth() * 0.9f);
            height = Math.min(height, mc.getWindow().getScaledHeight() * 0.9f);
        }
        return new TabListLayout(players, width, height, columnWidth, rowsPerColumn, columns);
    }

    private void renderTabList(DrawContext ctx, float x, float y, RenderRequest req) {
        TabListLayout layout = req.tabListLayout;
        if (layout == null) return;

        String title = "Player List (" + layout.players.size() + ")";
        text(ctx, title, x + layout.width / 2f - textWidth(title, 20f) / 2f, y + 14f, 20f,
                new Color(255, 255, 255, 255).getRGB());

        float rowsY = y + 10f + layout.titleHeight;
        for (int i = 0; i < layout.players.size(); i++) {
            int column = i / layout.rowsPerColumn;
            int row = i % layout.rowsPerColumn;
            float entryX = x + 10f + column * (layout.columnWidth + 10f);
            float entryY = rowsY + row * layout.rowHeight;
            PlayerListEntry player = layout.players.get(i);

            String ping = player.getLatency() + "ms";
            float pingWidth = textWidth(ping, 12f);
            float nameMaxWidth = layout.columnWidth - 12f - 6f - pingWidth;
            String name = trimTabText(player.getProfile().getName(), nameMaxWidth, 12f);

            text(ctx, name, entryX + 12f, entryY + 4f, 12f, new Color(255, 255, 255, 255).getRGB());
            text(ctx, ping, entryX + layout.columnWidth - pingWidth, entryY + 4f, 12f,
                    new Color(155, 165, 180, 255).getRGB());
        }
    }

    private void drawTabListHeads(DrawContext context, float x, float y, RenderRequest req) {
        TabListLayout layout = req.tabListLayout;
        if (layout == null) return;
        float rowsY = y + 10f + layout.titleHeight;
        for (int i = 0; i < layout.players.size(); i++) {
            int column = i / layout.rowsPerColumn;
            int row = i % layout.rowsPerColumn;
            float entryX = x + 10f + column * (layout.columnWidth + 10f);
            float entryY = rowsY + row * layout.rowHeight + 1f;
            Identifier texture = layout.players.get(i).getSkinTextures().texture();
            context.drawTexture(texture, (int) entryX, (int) entryY, 8f, 8f, 8, 8, 64, 64);
            context.drawTexture(texture, (int) entryX, (int) entryY, 40f, 8f, 8, 8, 64, 64);
        }
    }

    private String trimTabText(String text, float maxWidth, float size) {
        if (textWidth(text, size) <= maxWidth) return text;
        String value = text;
        while (!value.isEmpty() && textWidth(value, size) > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    // =====================================================================================
    // 水印
    // =====================================================================================

    private static final class WatermarkLayout {
        final String brand;
        final String username;
        final String pingStr;
        final String fpsStr;
        final String ipStr;
        final float width;
        final float padding = 13f;
        final float iconSize = 11f;
        final float gap = 5f;
        final float separatorGap = 8f;
        final float brandWidth;
        final float usernameWidth;
        final float pingTextWidth;
        final float ipTextWidth;
        final float fpsTextWidth;

        WatermarkLayout(String brand, String username, String ipStr, int fps, int ping,
                        float brandWidth, float usernameWidth, float pingTextWidth, float ipTextWidth, float fpsTextWidth) {
            this.brand = brand;
            this.username = username;
            this.ipStr = ipStr;
            this.pingStr = ping + "ms";
            this.fpsStr = fps + "fps";
            this.brandWidth = brandWidth;
            this.usernameWidth = usernameWidth;
            this.pingTextWidth = pingTextWidth;
            this.ipTextWidth = ipTextWidth;
            this.fpsTextWidth = fpsTextWidth;
            this.width = padding
                    + brandWidth
                    + separatorGap + iconSize + gap + usernameWidth
                    + separatorGap + iconSize + gap + pingTextWidth
                    + separatorGap + iconSize + gap + ipTextWidth
                    + separatorGap + iconSize + gap + fpsTextWidth
                    + padding;
        }
    }

    private float calculateWatermarkWidth() {
        return buildLayout().width;
    }

    private WatermarkLayout buildLayout() {
        String brand = clientName.getValue();
        String username = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        int fps = mc.getCurrentFps();
        int ping = getCurrentPing();
        String ipText = customIp.getValue() ? ip.getValue() : resolveServerAddress();
        return new WatermarkLayout(brand, username, ipText, fps, ping,
                textWidth(brand, 10f), textWidth(username, 9f), textWidth(ping + "ms", 9f),
                textWidth(ipText, 9f), textWidth(fps + "fps", 9f));
    }

    private void renderWatermark(DrawContext ctx, float x, float y, float w, float h) {
        WatermarkLayout l = buildLayout();
        float centerY = y + h / 2f;
        float baseline = centerY - 4.5f;

        int accentRgb = accentColor.getValue().getRGB();
        int whiteText = new Color(235, 235, 235, 255).getRGB();
        int mutedText = new Color(200, 200, 200, 235).getRGB();

        float contentX = x + (w - l.width) / 2f + l.padding;

        text(ctx, l.brand, contentX, baseline, 10f, accentRgb);
        contentX += l.brandWidth;

        contentX += l.separatorGap / 2f;
        drawDot(ctx, contentX, centerY);
        contentX += l.separatorGap / 2f;
        drawIcon(ctx, 0, contentX, centerY, l.iconSize, whiteText);
        contentX += l.iconSize + l.gap;
        text(ctx, l.username, contentX, baseline, 9f, whiteText);
        contentX += l.usernameWidth;

        contentX += l.separatorGap / 2f;
        drawDot(ctx, contentX, centerY);
        contentX += l.separatorGap / 2f;
        int pingColor = pingColor(getCurrentPing());
        drawIcon(ctx, 1, contentX, centerY, l.iconSize, pingColor);
        contentX += l.iconSize + l.gap;
        text(ctx, l.pingStr, contentX, baseline, 9f, pingColor);
        contentX += l.pingTextWidth;

        contentX += l.separatorGap / 2f;
        drawDot(ctx, contentX, centerY);
        contentX += l.separatorGap / 2f;
        drawIcon(ctx, 2, contentX, centerY, l.iconSize, mutedText);
        contentX += l.iconSize + l.gap;
        text(ctx, l.ipStr, contentX, baseline, 9f, mutedText);
        contentX += l.ipTextWidth;

        contentX += l.separatorGap / 2f;
        drawDot(ctx, contentX, centerY);
        contentX += l.separatorGap / 2f;
        drawIcon(ctx, 3, contentX, centerY, l.iconSize, whiteText);
        contentX += l.iconSize + l.gap;
        text(ctx, l.fpsStr, contentX, baseline, 9f, whiteText);
    }

    /**
     * 用简单矢量形状代替材质图标字体：0=人 1=速度 2=地球 3=内存。
     */
    private void drawIcon(DrawContext ctx, int kind, float x, float cy, float size, int color) {
        float s = size;
        switch (kind) {
            case 0 -> {
                ctx.fill((int) (x + s * 0.32f), (int) (cy - s * 0.5f), (int) (x + s * 0.68f), (int) (cy - s * 0.14f), color);
                ctx.fill((int) (x + s * 0.10f), (int) (cy - s * 0.05f), (int) (x + s * 0.90f), (int) (cy + s * 0.5f), color);
            }
            case 1 -> {
                float base = cy + s * 0.5f;
                for (int i = 0; i < 3; i++) {
                    float bw = s * 0.16f;
                    float bx = x + s * (0.08f + i * 0.30f);
                    float bh = s * (0.40f + i * 0.24f);
                    ctx.fill((int) bx, (int) (base - bh), (int) (bx + bw), (int) base, color);
                }
            }
            case 2 -> {
                float r = s * 0.42f;
                ctx.fill((int) (x + s * 0.5f - r), (int) (cy - r), (int) (x + s * 0.5f + r), (int) (cy + r), color);
                int hole = new Color(0, 0, 0, 0).getRGB();
                ctx.fill((int) (x + s * 0.5f - r * 0.55f), (int) (cy - r * 0.55f),
                        (int) (x + s * 0.5f + r * 0.55f), (int) (cy + r * 0.55f), hole);
            }
            default -> {
                ctx.fill((int) x, (int) (cy - s * 0.45f), (int) (x + s * 0.9f), (int) (cy + s * 0.45f), color);
                int inner = new Color(0, 0, 0, 0).getRGB();
                ctx.fill((int) (x + s * 0.2f), (int) (cy - s * 0.25f), (int) (x + s * 0.7f), (int) (cy + s * 0.25f), inner);
            }
        }
    }

    private void drawDot(DrawContext ctx, float cx, float cy) {
        int c = new Color(180, 180, 180, 200).getRGB();
        ctx.fill((int) (cx - 1f), (int) (cy - 1f), (int) (cx + 1f), (int) (cy + 1f), c);
    }

    private int pingColor(int ping) {
        if (ping <= 0) return new Color(180, 180, 180, 235).getRGB();
        if (ping < 80) return new Color(120, 220, 120, 240).getRGB();
        if (ping < 180) return new Color(230, 200, 80, 240).getRGB();
        return new Color(230, 90, 90, 240).getRGB();
    }

    // =====================================================================================
    // Scaffold 面板
    // =====================================================================================

    private void renderScaffold(DrawContext ctx, float x, float y, float w, float h) {
        if (mc.player == null) return;

        int totalBlocks = countBlocks();
        float percentage = clamp(totalBlocks / Math.max(1f, (float) maxBlocks.getValue()), 0f, 1f);
        animatedBps += (displayedBps - animatedBps) * 0.18;

        float padding = 10f;
        float iconSize = 32f;
        float cornerRadius = 7f;
        float iconX = x + padding;
        float iconY = y + padding;

        Color theme = scaffoldTheme.getValue();
        rrect(ctx, iconX, iconY, iconSize, iconSize, cornerRadius, applyOpacity(theme, 0.82f).getRGB());
        drawBlockIcon(ctx, iconX + iconSize / 2f, iconY + iconSize / 2f, iconSize * 0.45f);

        float textX = iconX + iconSize + 9f;
        text(ctx, "Scaffold Toggled", textX, y + padding + 1f, 10.5f, new Color(255, 255, 255).getRGB());

        String bpsText = String.format("%.2f", animatedBps < 0.01 ? 0.0 : animatedBps);
        String detail = totalBlocks + " blocks · " + bpsText + " block/s";
        text(ctx, detail, textX, y + padding + 15f, 8.8f, new Color(210, 210, 210, 235).getRGB());

        float barHeight = 5f;
        float barY = y + h - barHeight - padding + 2f;
        float maxBarWidth = w - padding * 2f;
        float targetBarWidth = maxBarWidth * percentage;

        float[] springed = spring(progressBarWidth, targetBarWidth, velProgressBar, currentAnimationDeltaSeconds);
        progressBarWidth = clamp(springed[0], 0f, maxBarWidth);
        velProgressBar = springed[1];

        rrect(ctx, x + padding, barY, maxBarWidth, barHeight, barHeight / 2f, new Color(60, 60, 70, 180).getRGB());
        Color accent = new Color(
                Math.min(255, theme.getRed() + 50),
                Math.min(255, theme.getGreen() + 50),
                Math.min(255, theme.getBlue() + 50),
                255);
        rrect(ctx, x + padding, barY, progressBarWidth, barHeight, barHeight / 2f, accent.getRGB());
    }

    private void drawBlockIcon(DrawContext ctx, float cx, float cy, float radius) {
        float top = cy - radius;
        float bottom = cy + radius;
        float left = cx - radius;
        float right = cx + radius;
        int topFace = new Color(255, 255, 255, 235).getRGB();
        int leftFace = new Color(170, 170, 175, 230).getRGB();
        int rightFace = new Color(140, 140, 150, 230).getRGB();
        // 顶面
        ctx.fill((int) (cx - radius * 0.55f), (int) top, (int) (cx + radius * 0.55f), (int) cy, topFace);
        // 左面
        ctx.fill((int) left, (int) (cy - radius * 0.1f), (int) (cx + 1), (int) (bottom - radius * 0.25f), leftFace);
        // 右面
        ctx.fill((int) (cx - 1), (int) (cy - radius * 0.1f), (int) right, (int) (bottom - radius * 0.25f), rightFace);
    }

    private int countBlocks() {
        int total = 0;
        if (mc.player == null) return 0;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) {
                total += stack.getCount();
            }
        }
        return total;
    }

    // =====================================================================================
    // 容器预览
    // =====================================================================================

    private void renderContainerSlots(DrawContext ctx, float x, float y, RenderRequest req) {
        if (mc.player == null || req.handler == null) return;
        boolean isChest = req.handler instanceof GenericContainerScreenHandler;
        int columns = isChest ? 9 : Math.max(1, req.slots);
        if (containerFlash == null || containerFlash.length != req.slots) {
            containerFlash = new float[req.slots];
        }
        float startX = x + 8f;
        float startY = y + 8f;
        for (int i = 0; i < req.slots; i++) {
            int col = i % columns;
            int row = i / columns;
            float slotX = startX + col * 18f;
            float slotY = startY + row * 18f;
            containerFlash[i] *= 0.85f;
            int slotAlpha = 42 + Math.round(110f * containerFlash[i]);
            rrect(ctx, slotX, slotY, 16f, 16f, 5f, new Color(220, 220, 220, slotAlpha).getRGB());
        }
    }

    private void drawContainerItems(DrawContext context, float x, float y, RenderRequest req) {
        if (mc.player == null || req.handler == null) return;
        boolean isChest = req.handler instanceof GenericContainerScreenHandler;
        int columns = isChest ? 9 : Math.max(1, req.slots);
        float startX = x + 8f;
        float startY = y + 8f;
        for (int i = 0; i < req.slots; i++) {
            Slot slot = req.handler.slots.get(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            int col = i % columns;
            int row = i / columns;
            int sx = Math.round(startX + col * 18f);
            int sy = Math.round(startY + row * 18f);
            context.drawItem(stack, sx, sy);
            context.drawItemInSlot(mc.textRenderer, stack, sx, sy);
        }
    }

    private boolean isPreviewHandler(ScreenHandler handler) {
        return handler instanceof GenericContainerScreenHandler
                || handler instanceof FurnaceScreenHandler
                || handler instanceof BrewingStandScreenHandler;
    }

    private int getPreviewSlotCount(ScreenHandler handler) {
        if (handler instanceof GenericContainerScreenHandler chest) {
            return chest.getRows() * 9;
        }
        if (handler instanceof FurnaceScreenHandler) {
            return 3;
        }
        if (handler instanceof BrewingStandScreenHandler) {
            return 5;
        }
        return Math.max(0, handler.slots.size() - 36);
    }

    // =====================================================================================
    // 通知堆叠
    // =====================================================================================

    private float calculateMaxNotificationWidth() {
        if (notifications.isEmpty()) return 200f;
        float max = 0f;
        for (ToggleNotification n : notifications) {
            String title = "Module Toggled";
            String body = formatNotificationBody(n);
            float w = 64f + Math.max(textWidth(title, 10f), textWidth(body, 8.5f));
            if (w > max) max = w;
        }
        return max;
    }

    private void renderNotificationStack(DrawContext ctx, float x, float y) {
        float currentY = y;
        for (ToggleNotification n : notifications) {
            renderNotificationRow(ctx, n, x, currentY);
            currentY += NOTIFY_HEIGHT;
        }
    }

    private void renderNotificationRow(DrawContext ctx, ToggleNotification n, float x, float y) {
        float padding = 10f;
        float btnW = 28f;
        float btnH = 16f;
        float btnY = y + (NOTIFY_HEIGHT - btnH) / 2f;
        float btnX = x + padding;

        n.tickAnim();
        float anim = n.getAnim();

        Color buttonOn = buttonColor.getValue();
        int trackOn = new Color(buttonOn.getRed(), buttonOn.getGreen(), buttonOn.getBlue(), 230).getRGB();
        int trackOff = new Color(60, 60, 60, 230).getRGB();
        int trackColor = lerpColor(trackOff, trackOn, anim);

        rrect(ctx, btnX, btnY, btnW, btnH, btnH / 2f, trackColor);
        float knobSize = btnH - 4f;
        float knobX = btnX + 2f + (btnW - 4f - knobSize) * anim;
        rrect(ctx, knobX, btnY + 2f, knobSize, knobSize, knobSize / 2f, new Color(255, 255, 255, 240).getRGB());

        String title = "Module Toggled";
        String body = formatNotificationBody(n);
        float textX = btnX + btnW + 9f;
        text(ctx, title, textX, y + 4f, 10f, new Color(255, 255, 255).getRGB());
        text(ctx, body, textX, y + 18f, 8.6f, new Color(205, 205, 205, 240).getRGB());
    }

    private String formatNotificationBody(ToggleNotification n) {
        return n.moduleName + (n.enabled ? " has been \u00a7aEnabled" : " has been \u00a7cDisabled");
    }

    private void updateNotifications() {
        long now = System.currentTimeMillis();
        Iterator<ToggleNotification> it = notifications.iterator();
        while (it.hasNext()) {
            ToggleNotification n = it.next();
            if (now > n.expireAt) {
                notifications.remove(n);
            }
        }
    }

    // =====================================================================================
    // 通用工具
    // =====================================================================================

    private float[] spring(float current, float target, float velocity, float deltaSeconds) {
        float tension = bounceTension.getValueFloat();
        float friction = bounceFriction.getValueFloat();
        float speed = animationSpeed.getValueFloat();
        float stiffness = 120f * Math.max(0.01f, tension) * speed;
        float damping = 2f * (float) Math.sqrt(stiffness) * Math.max(0.01f, friction);
        float accel = stiffness * (target - current) - damping * velocity;
        float newVel = velocity + accel * deltaSeconds;
        float newPos = current + newVel * deltaSeconds;
        return new float[]{newPos, newVel};
    }

    private float getAnimationDeltaSeconds() {
        long now = System.currentTimeMillis();
        if (lastAnimationTick < 0L) {
            lastAnimationTick = now;
            return 1f / 60f;
        }
        float deltaSeconds = (now - lastAnimationTick) / 1000f;
        lastAnimationTick = now;
        return clamp(deltaSeconds, 0f, 0.25f);
    }

    private boolean isModuleOn(String name) {
        if (Vermillion.MODULE == null) return false;
        Module m = Vermillion.MODULE.getModuleByName(name);
        return m != null && m.isOn();
    }

    private int getCurrentPing() {
        if (mc.player == null || mc.getNetworkHandler() == null) return 0;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry == null ? 0 : Math.max(0, entry.getLatency());
    }

    private String resolveServerAddress() {
        if (mc.isInSingleplayer()) return "SinglePlayer";
        ServerInfo info = mc.getCurrentServerEntry();
        if (info == null || info.address == null || info.address.isEmpty()) return "Unknown";
        return info.address;
    }

    private void text(DrawContext ctx, String s, float x, float y, float size, int color) {
        float k = size / 9f;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0.0);
        ctx.getMatrices().scale(k, k, 1f);
        ctx.drawText(mc.textRenderer, s, 0, 0, color, false);
        ctx.getMatrices().pop();
    }

    private float textWidth(String s, float size) {
        return mc.textRenderer.getWidth(s) * (size / 9f);
    }

    private void rrect(DrawContext ctx, float x, float y, float w, float h, float radius, int color) {
        fillSquircle(ctx, x, y, w, h, radius, color);
    }

    private void drawShadow(DrawContext ctx, float x, float y, float w, float h, float radius, float feather) {
        drawSquircleShadow(ctx, x, y, w, h, radius, feather);
    }

    /**
     * 源项目 drawRoundedShadow 的 DrawContext 等价实现：多层递减 alpha 的圆角矩形叠加。
     */
    private void drawRoundedShadow(DrawContext ctx, float x, float y, float w, float h, float radius, float feather) {
        int passes = 3;
        for (int i = passes; i >= 1; i--) {
            float spread = feather * (i / (float) passes);
            int alpha = Math.round(70f * (i / (float) passes) / passes);
            fillSquircle(ctx, x - spread * 0.5f, y - spread * 0.5f, w + spread, h + spread,
                    radius + spread * 0.5f, new Color(0, 0, 0, alpha).getRGB());
        }
    }

    /**
     * 源项目 drawSquircleShadow 的等价实现：在圆角阴影基础上按 squircle 系数放大圆角。
     */
    private void drawSquircleShadow(DrawContext ctx, float x, float y, float w, float h, float radius, float feather) {
        drawRoundedShadow(ctx, x, y, w, h, radius * 1.1f, feather);
    }

    /**
     * 源项目 squirclePath 的取值逻辑：把半径收敛到 squircle 近似比例，并限制不超过短边一半。
     */
    private float squirclePath(float w, float h, float radius) {
        float limit = Math.min(w, h) * 0.5f;
        return Math.min(radius * 0.72f, limit);
    }

    /**
     * 源项目 fillSquircle 的等价实现：DrawContext 无任意路径 API，用 squircle 半径的圆角矩形近似。
     */
    private void fillSquircle(DrawContext ctx, float x, float y, float w, float h, float radius, int color) {
        Render2DUtil.drawRoundedRect(ctx.getMatrices(), x, y, w, h, squirclePath(w, h, radius), new Color(color, true));
    }

    /**
     * 源项目 strokeSquircle 的等价实现：用四条边框矩形模拟 squircle 描边。
     */
    private void strokeSquircle(DrawContext ctx, float x, float y, float w, float h, float radius, float thickness, int color) {
        float r = squirclePath(w, h, radius);
        rrect(ctx, x, y, w, thickness, r, color);
        rrect(ctx, x, y + h - thickness, w, thickness, r, color);
        rrect(ctx, x, y, thickness, h, r, color);
        rrect(ctx, x + w - thickness, y, thickness, h, r, color);
    }

    private static Color applyOpacity(Color color, float factor) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, Math.round(color.getAlpha() * factor))));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int lerpColor(int from, int to, float t) {
        t = clamp(t, 0f, 1f);
        int a1 = (from >> 24) & 0xFF, r1 = (from >> 16) & 0xFF, g1 = (from >> 8) & 0xFF, b1 = from & 0xFF;
        int a2 = (to >> 24) & 0xFF, r2 = (to >> 16) & 0xFF, g2 = (to >> 8) & 0xFF, b2 = to & 0xFF;
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        int a = (int) (a1 + (a2 - a1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // =====================================================================================
    // 内部数据类型
    // =====================================================================================

    private enum Mode {
        NORMAL,
        TABLIST,
        SCAFFOLD,
        CONTAINER,
        NOTIFICATIONS
    }

    public enum Style {
        None,
        Normal,
        Opal,
        NewOpai
    }

    private record RenderRequest(Mode mode, float x, float width, float height,
                                 ScreenHandler handler, int slots, TabListLayout tabListLayout) {
    }

    private static final class ToggleNotification {
        final String moduleName;
        boolean enabled;
        long createdAt;
        long expireAt;
        float anim;
        long lastAnimTick;

        ToggleNotification(String moduleName, boolean enabled, long duration) {
            this.moduleName = moduleName;
            this.enabled = enabled;
            this.createdAt = System.currentTimeMillis();
            this.expireAt = this.createdAt + duration;
            this.anim = enabled ? 0f : 1f;
            this.lastAnimTick = this.createdAt;
        }

        void update(boolean enabled, long duration) {
            this.enabled = enabled;
            this.createdAt = System.currentTimeMillis();
            this.expireAt = this.createdAt + duration;
        }

        void tickAnim() {
            long now = System.currentTimeMillis();
            float dt = Math.min(0.1f, (now - lastAnimTick) / 1000f);
            lastAnimTick = now;
            float target = enabled ? 1f : 0f;
            float speed = 12f;
            float factor = 1f - (float) Math.exp(-speed * dt);
            anim += (target - anim) * factor;
        }

        float getAnim() {
            return clamp(anim, 0f, 1f);
        }
    }
}
