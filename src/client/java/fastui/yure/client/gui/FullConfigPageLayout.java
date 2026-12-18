package fastui.yure.client.gui;

/** Pure geometry for navigation and the quick message editor. */
final class FullConfigPageLayout {
    static final int TAB_Y = 28;
    static final int BUTTON_HEIGHT = 20;
    static final int GAP = 4;
    private FullConfigPageLayout() {
    }

    static int sidebarWidth(int screenWidth) {
        if (screenWidth < 380) return 0;
        return screenWidth < 520 ? 86 : Math.min(152, screenWidth / 5);
    }

    static final int NAV_TOP = 34;
    static final int NAV_STEP = 22;

    static int navIndex(int x, int y, int width, int top, int count) {
        if (x < 6 || x >= width - 6 || y < top || (y - top) % NAV_STEP >= BUTTON_HEIGHT) return -1;
        int index = (y - top) / NAV_STEP;
        return index < count ? index : -1;
    }

    record MessageEditor(int labelWidth, int contentX, int contentY, int contentWidth) {
        int previewY() {
            return contentY + BUTTON_HEIGHT + 6;
        }

        int actionY() {
            return previewY() + 14;
        }

        int listTop() {
            return actionY() + BUTTON_HEIGHT + 6;
        }
    }

    static MessageEditor messageEditor(int x, int y, int width, int screenHeight) {
        MessageEditor stacked = new MessageEditor(width, x, y + BUTTON_HEIGHT + GAP, width);
        if (FullConfigListLayout.visibleRows(screenHeight, stacked.listTop()) >= 2) {
            return stacked;
        }
        int label = Math.min(120, width / 3);
        return new MessageEditor(label, x + label + GAP, y, width - label - GAP);
    }

    static TabStrip calculateTabStrip(int screenWidth, int[] buttonWidths, boolean compactLabels) {
        if (buttonWidths.length == 0) {
            return new TabStrip(new int[0], new int[0], new int[0], TAB_Y + GAP, compactLabels);
        }
        int availableWidth = Math.max(1, screenWidth - FullConfigListLayout.MARGIN * 2);
        int[] x = new int[buttonWidths.length];
        int[] y = new int[buttonWidths.length];
        int rowX = FullConfigListLayout.MARGIN;
        int rowY = TAB_Y;
        for (int index = 0; index < buttonWidths.length; index++) {
            int width = Math.min(availableWidth, Math.max(1, buttonWidths[index]));
            if (rowX > FullConfigListLayout.MARGIN && rowX + width > screenWidth - FullConfigListLayout.MARGIN) {
                rowX = FullConfigListLayout.MARGIN;
                rowY += BUTTON_HEIGHT + GAP;
            }
            x[index] = rowX;
            y[index] = rowY;
            rowX += width + GAP;
        }
        return new TabStrip(buttonWidths.clone(), x, y, rowY + BUTTON_HEIGHT + 6, compactLabels);
    }

    static record TabStrip(int[] buttonWidths, int[] xPositions, int[] yPositions, int contentTop,
            boolean usesCompactLabels) {
        int xFor(int index) {
            return xPositions[index];
        }

        int yFor(int index) {
            return yPositions[index];
        }

        int buttonWidth(int index) {
            return buttonWidths[index];
        }
    }
}
