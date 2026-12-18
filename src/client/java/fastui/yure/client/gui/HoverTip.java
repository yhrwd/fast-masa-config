package fastui.yure.client.gui;

import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** Only construct and wrap descriptions after the pointer has settled. */
final class HoverTip {
    private Object target;
    private long since;

    boolean ready(Object item) {
        if (target != item) {
            target = item;
            since = HoloPanelVisuals.now();
        }
        return item != null && HoloPanelVisuals.now() - since >= 350;
    }

    void draw(GuiContext ctx, Font font, int width, int height, int mx, int my, String description) {
        if (description == null || description.isBlank() || width < 40 || height < 28) return;
        var lines = font.split(Component.literal(description), Math.min(260, width - 28));
        int count = Math.min(lines.size(), (height - 16) / 12);
        int w = lines.stream().limit(count).mapToInt(font::width).max().orElse(0) + 16;
        int h = count * 12 + 10;
        int x = Math.max(4, Math.min(width - w - 4, mx + 10));
        int y = my + h + 14 <= height ? my + 10 : Math.max(4, my - h - 6);
        ctx.nextStratum();
        RenderUtils.drawRect(ctx, x, y, w, h, 0xFC14191F);
        HoloPanelVisuals.drawBorder(ctx, x, y, w, h, FullConfigPalette.BORDER);
        RenderUtils.drawRect(ctx, x, y, w, 1, FullConfigPalette.ACCENT);
        for (int i = 0; i < count; i++) {
            ctx.drawString(font, lines.get(i), x + 8, y + 6 + 12 * i,
                    i == 0 ? FullConfigPalette.TEXT : FullConfigPalette.MUTED, false);
        }
    }
}
