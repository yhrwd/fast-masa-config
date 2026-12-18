package fastui.yure.client.gui;

import fastui.yure.config.FastMasaConfigs;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;

/**
 * 快捷面板视觉计算工具。
 * 共用的像素控件、颜色和动效。
 */
public final class HoloPanelVisuals {
    private HoloPanelVisuals() {
    }

    /**
     * 替换 ARGB 颜色中的 alpha 通道。
     * RGB 保持不变，alpha 会被限制在 8 bit 内，方便复用同一主题色绘制不同透明层级。
     */
    public static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    public static void drawBorder(GuiContext context, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        RenderUtils.drawRect(context, x, y, width, 1, color);
        if (height > 1) {
            RenderUtils.drawRect(context, x, y + height - 1, width, 1, color);
        }
        RenderUtils.drawRect(context, x, y, 1, height, color);
        if (width > 1) {
            RenderUtils.drawRect(context, x + width - 1, y, 1, height, color);
        }
    }

    static int mix(int from, int to, float amount) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 255;
            int b = (to >>> shift) & 255;
            result |= Math.round(a + (b - a) * amount) << shift;
        }
        return result;
    }

    static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    static final class Transition {
        private float from;
        private float target;
        private long start = -1;

        float update(boolean enabled, long now, int duration) {
            float end = enabled ? 1 : 0;
            if (start < 0 || !FastMasaConfigs.Generic.PANEL_ANIMATIONS.getBooleanValue()) {
                start = now;
                from = target = end;
                return end;
            }
            float remaining = Math.max(0, 1 - (now - start) / (float) duration);
            float value = target + (from - target) * remaining * remaining;
            if (target != end) {
                from = value;
                start = now;
                target = end;
            }
            return value;
        }
    }

    static void drawSwitch(GuiContext ctx, int x, int y, float position, int accent) {
        int color = mix(FastMasaMenuPalette.NEUTRAL, accent, position);
        RenderUtils.drawRect(ctx, x + 1, y, 16, 9, color);
        RenderUtils.drawRect(ctx, x, y + 1, 18, 7, color);
        int knobX = x + 2 + Math.round(position * 9);
        RenderUtils.drawRect(ctx, knobX, y + 2, 5, 5, FastMasaMenuPalette.TEXT);
    }

    static void chevron(GuiContext ctx, int centerX, int centerY, float open, int color) {
        double angle = open * Math.PI / 2;
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        for (int i = -3; i <= 3; i++) {
            int dx = 1 - Math.abs(i);
            int x = centerX + (int) Math.round(dx * cos - i * sin);
            int y = centerY + (int) Math.round(i * cos + dx * sin);
            RenderUtils.drawRect(ctx, x, y, 2, 2, color);
        }
    }

    static void check(GuiContext ctx, int x, int y, int color) {
        for (int i = -2; i <= 4; i++) {
            RenderUtils.drawRect(ctx, x + i - 2, y + 1 - Math.abs(i), 2, 2, color);
        }
    }

    static void messageIcon(GuiContext ctx, int x, int y, boolean command, int color) {
        if (command) {
            for (int i = 0; i < 8; i++) {
                RenderUtils.drawRect(ctx, x + 5 - i / 2, y + i, 2, 1, color);
            }
        } else {
            drawBorder(ctx, x, y, 9, 6, color);
            RenderUtils.drawRect(ctx, x + 2, y + 6, 2, 1, color);
            RenderUtils.drawRect(ctx, x + 2, y + 7, 1, 1, color);
        }
    }

    static void resetIcon(GuiContext ctx, int x, int y, int color) {
        RenderUtils.drawRect(ctx, x + 1, y + 2, 6, 1, color);
        RenderUtils.drawRect(ctx, x + 7, y + 3, 1, 4, color);
        RenderUtils.drawRect(ctx, x + 2, y + 7, 5, 1, color);
        for (int i = 0; i < 3; i++) {
            RenderUtils.drawRect(ctx, x + i, y + 2 - i, 1, 1 + 2 * i, color);
        }
    }
}
