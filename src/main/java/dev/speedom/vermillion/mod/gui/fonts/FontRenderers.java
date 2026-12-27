package dev.speedom.vermillion.mod.gui.fonts;

import dev.speedom.vermillion.core.impl.FontManager;

/**
 * 兼容桩：AstronautReborn 模块（AutoElytraTrack/AutoElytraTrack2）用的 FontRenderers.ui。
 * 底层走 Vermillion 已有的 FontManager。
 */
public class FontRenderers {
    public static FontRenderer ui;

    static {
        try {
            ui = FontManager.get(8.0f);
        } catch (Throwable t) {
            ui = null;
        }
    }
}
