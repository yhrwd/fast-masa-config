package fastui.yure.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FullConfigPageLayoutTest {
    @Test
    void switchesNavigationAtGuiWidthsAndExcludesGaps() {
        assertEquals(0, FullConfigPageLayout.sidebarWidth(379));
        assertEquals(86, FullConfigPageLayout.sidebarWidth(380));
        assertEquals(104, FullConfigPageLayout.sidebarWidth(520));
        assertEquals(1, FullConfigPageLayout.navIndex(12, 56, 86, 34, 4));
        assertEquals(-1, FullConfigPageLayout.navIndex(12, 55, 86, 34, 4));
        assertEquals(-1, FullConfigPageLayout.navIndex(80, 56, 86, 34, 4));
    }

    @Test
    void keepsTheFirstMessageFullyClickableOnShortScreens() {
        var compact = FullConfigPageLayout.messageEditor(12, 126, 296, 240);
        assertEquals(126, compact.contentY());
        assertEquals(12 + compact.labelWidth() + 4, compact.contentX());
        assertEquals(308, compact.contentX() + compact.contentWidth());
        assertEquals(0, FullConfigListLayout.rowIndexAt(20, compact.listTop() + 29, 320, 240,
                compact.listTop(), 0, 1));
        var tall = FullConfigPageLayout.messageEditor(12, 126, 296, 360);
        assertEquals(150, tall.contentY());
        assertEquals(296, tall.contentWidth());
    }

    @Test
    void keepsAllTabsInsideTheViewportAtNarrowWidths() {
        FullConfigPageLayout.TabStrip layout = FullConfigPageLayout.calculateTabStrip(260,
                new int[] { 64, 72, 84, 56 }, true);

        assertEquals(12, layout.xFor(0));
        assertEquals(12, layout.xFor(3));
        assertTrue(layout.xFor(3) + layout.buttonWidth(3) <= 260 - FullConfigListLayout.MARGIN);
        assertTrue(layout.yFor(3) < layout.contentTop());
        assertTrue(layout.usesCompactLabels());
    }

}
