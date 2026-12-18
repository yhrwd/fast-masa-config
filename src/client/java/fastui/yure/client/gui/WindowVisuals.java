package fastui.yure.client.gui;

import fastui.yure.config.FastMasaConfigs;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import net.minecraft.client.gui.Font;

/** Transient state belongs to this screen, independent of config reloads. */
final class WindowVisuals {
    private final HoloPanelVisuals.Transition fold = new HoloPanelVisuals.Transition();
    private final HoloPanelVisuals.Transition drag = new HoloPanelVisuals.Transition();
    private long opened = -1;
    private float reveal;
    private int alpha;
    private int hoveredRow = -1;
    private long hoverStart;

    void update(boolean collapsed) {
        long now = HoloPanelVisuals.now();
        if (opened < 0) opened = now;
        reveal = fold.update(!collapsed, now, 120);
        float fade = FastMasaConfigs.Generic.PANEL_ANIMATIONS.getBooleanValue()
                ? Math.min(1, (now - opened + 16) / 100f) : 1;
        alpha = Math.round(FastMasaConfigs.Generic.FLOATING_BACKGROUND_ALPHA.getIntegerValue() * fade);
    }

    boolean collapsed() {
        return reveal == 0;
    }

    GroupWindowLayout visibleLayout(GroupWindowLayout full) {
        if (reveal == 1 || full.height() == full.headerHeight()) return full;
        int height = full.headerHeight() + Math.round((full.height() - full.headerHeight()) * reveal);
        return new GroupWindowLayout(full.x(), full.y(), full.width(), height, full.safeMargin(), full.headerHeight(),
                full.contentHeight(), full.maxScrollOffset(), full.rows());
    }

    int background(int color) {
        return HoloPanelVisuals.withAlpha(color, alpha);
    }

    void hover(int row) {
        if (hoveredRow != row) {
            hoveredRow = row;
            hoverStart = HoloPanelVisuals.now();
        }
    }

    int rowBackground(int row, int base) {
        if (row != hoveredRow) return background(base);
        float progress = FastMasaConfigs.Generic.PANEL_ANIMATIONS.getBooleanValue()
                ? Math.min(1, (HoloPanelVisuals.now() - hoverStart) / 80f) : 1;
        return background(HoloPanelVisuals.mix(base, FastMasaMenuPalette.ROW_HOVER, progress));
    }

    void drawScrollbar(GuiContext ctx, GroupWindowLayout layout, int scrollOffset) {
        int track = layout.height() - layout.headerHeight();
        if (layout.maxScrollOffset() <= 0 || track <= 0) return;
        int thumb = Math.min(track, Math.max(12, track * track / Math.max(track, layout.contentHeight())));
        int top = layout.y() + layout.headerHeight();
        int offset = (int) Math.round((track - thumb) * (scrollOffset / (double) layout.maxScrollOffset()));
        int x = layout.x() + layout.width() - 4;
        RenderUtils.drawRect(ctx, x, top, 2, track, 0x661A1A1D);
        RenderUtils.drawRect(ctx, x, top + offset, 2, thumb, FastMasaMenuPalette.accent());
    }

    void drawFrame(GuiContext ctx, Font font, GroupWindowLayout layout, String name, boolean focused, boolean dragging) {
        int x = layout.x();
        int y = layout.y();
        int w = layout.width();
        int h = layout.height();
        int header = layout.headerHeight();
        int accent = FastMasaMenuPalette.accent();
        float lift = drag.update(dragging, HoloPanelVisuals.now(), 80);
        int depth = 2 + Math.round(2 * lift);
        int shadow = HoloPanelVisuals.withAlpha(0, Math.round(alpha * (0.3f + lift * 0.3f)));
        RenderUtils.drawRect(ctx, x + w, y + depth, depth, h, shadow);
        RenderUtils.drawRect(ctx, x + depth, y + h, Math.max(0, w - depth), depth, shadow);
        RenderUtils.drawRect(ctx, x, y + header, w, h - header, background(FastMasaMenuPalette.WINDOW_BACKGROUND));
        RenderUtils.drawRect(ctx, x, y, w, header, background(0xFF292F38));
        HoloPanelVisuals.drawBorder(ctx, x, y, w, h, background(FastMasaMenuPalette.NEUTRAL));
        if (focused) RenderUtils.drawRect(ctx, x, y, w, 1, background(accent));
        if (header < 16 || w < 20) return;
        if (w >= 40) {
            for (int i = 0; i < 6; i++) {
                RenderUtils.drawRect(ctx, x + 5 + i % 2 * 3, y + 5 + i / 2 * 3, 1, 1, FastMasaMenuPalette.MUTED);
            }
            String title = FloatingGroupPanel.fitText(name, w - 34, font::width);
            ctx.drawString(font, title, x + 14, FloatingTextLayout.centeredTextY(y, header, font.lineHeight),
                    FastMasaMenuPalette.TEXT, false);
        }
        HoloPanelVisuals.chevron(ctx, x + w - 10, y + 7, reveal, FastMasaMenuPalette.TEXT);
    }
}
