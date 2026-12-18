package fastui.yure.client.gui;

import fastui.yure.config.FastMasaConfigs;

/** 快捷面板与完整配置页共用的颜色 token。 */
final class FastMasaMenuPalette {
    static final int DEFAULT_ACCENT = 0xFF488796;
    static final int SCREEN_BACKGROUND = 0xF0141414;
    static final int SCREEN_HEADER = 0xEE1E1E1E;
    static final int SURFACE = 0xFF1C1C22;
    static final int SURFACE_TRANSLUCENT = 0xC8141414;
    static final int ROW = 0xFF20242B;
    static final int ROW_HOVER = 0xFF303740;
    static final int ROW_HOVER_TRANSLUCENT = 0xC8323232;
    static final int BORDER = 0xFF141414;
    static final int BORDER_HOVER = 0xFF202020;
    static final int NEUTRAL = 0xFF495260;
    static final int TRACK = 0xFF363D47;
    static final int MODULE_BACKGROUND = 0xFF363636;
    static final int WINDOW_BACKGROUND = 0xFF171A1F;
    static final int SLIDER_LEFT = 0xFF6423AA;
    static final int SLIDER_RIGHT = 0xFF363D47;
    static final int ACTION_ADD = 0xFF3B2861;
    static final int ACTION_REMOVE = 0xFF7A313B;
    static final int SYSTEM_ROW = 0xFF363D47;
    static final int UNAVAILABLE_TEXT = 0xFFB49DA6;
    static final int UNAVAILABLE_MUTED = 0xFF6F5B64;
    static final int CONTROL_DARK = 0xFF303030;
    static final int SCROLLBAR = 0x552C2C2C;
    static final int BUTTON = 0xFF161616;
    static final int NUMERIC_TRACK = 0xFF2A2A2A;
    static final int NUMERIC_TRACK_HOVER = 0xFF404040;
    static final int RESET_MODIFIED = 0xFF303030;
    static final int RESET_DEFAULT = 0xFF202020;
    static final int KEYBIND_MODIFIED = 0xFFFFBB33;
    static final int KEYBIND_DEFAULT = 0xFFFFFFFF;
    static final int BLACK = 0xFF000000;
    static final int TEXT = 0xFFF0F3F6;
    static final int MUTED = 0xFFB0BAC6;

    private FastMasaMenuPalette() {
    }

    static int accent() {
        return FastMasaConfigs.Generic.FLOATING_ACCENT.getColor().toVanillaArgb();
    }
}
