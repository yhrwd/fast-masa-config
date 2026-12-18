package fastui.yure.client.gui;

import fastui.yure.config.QuickMessage;
import fastui.yure.config.QuickMessageGroup;
import fastui.yure.config.QuickMessageStore;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import net.minecraft.client.gui.Font;

import java.util.List;

import static fastui.yure.client.gui.GroupWindowLayout.ROW_HEIGHT;
import static fastui.yure.client.gui.GroupWindowLayout.ROW_PADDING;

/** 快捷消息专用悬浮窗口。消息行仅负责发送，不参与配置项的控件逻辑。 */
public final class FloatingMessagePanel {
    private static final int MIN_CONTENT_WIDTH = 96;
    private static final int MAX_CONTENT_WIDTH = 158;
    private static final int[] EMPTY_ROW_HEIGHTS = new int[0];

    private final Font font;
    private final String groupId;
    private final WindowVisuals visuals = new WindowVisuals();
    private GroupWindowLayout fullLayout;
    private GroupWindowLayout layout;
    private long contentRevision = -1;
    private int contentWidth;
    private int[] rowHeights = EMPTY_ROW_HEIGHTS;
    private List<String> renderedNames = List.of();
    private long textRevision = -1;
    private int textWidth = -1;
    private boolean textCollapsed;
    private int layoutScreenWidth = -1;
    private int layoutScreenHeight = -1;
    private int layoutRequestedX;
    private int layoutRequestedY;
    private int layoutContentWidth = -1;
    private boolean layoutCollapsed;
    private int scrollOffset;
    private String sentId;
    private long sentUntil;

    void markSent(QuickMessage message) {
        sentId = message.id();
        sentUntil = HoloPanelVisuals.now() + 850;
    }

    public FloatingMessagePanel(Font font, String groupId) {
        this.font = font;
        this.groupId = groupId;
    }

    public String groupId() {
        return this.groupId;
    }

    public int x() {
        return this.layout == null ? 0 : this.layout.x();
    }

    public int y() {
        return this.layout == null ? 0 : this.layout.y();
    }

    public boolean isCollapseHit(int mouseX, int mouseY) {
        return this.layout != null && this.layout.headerHeight() >= 16 && this.layout.width() >= 20
                && GuiHitTest.isInside(mouseX, mouseY, this.layout.x() + this.layout.width() - 20,
                this.layout.y(), 20, this.layout.headerHeight());
    }

    public boolean contains(int mouseX, int mouseY) {
        return GroupWindowResize.contains(this.layout, mouseX, mouseY);
    }

    public int width() {
        return this.layout == null ? 0 : this.layout.width();
    }

    public GroupWindowResize.Edge resizeEdgeAt(int mouseX, int mouseY) {
        return GroupWindowResize.edgeAt(this.layout, mouseX, mouseY);
    }

    public void renderResizeHandle(GuiContext context, GroupWindowResize.Edge edge) {
        if (this.layout == null || edge == GroupWindowResize.Edge.NONE) {
            return;
        }
        GroupWindowHitTest.Bounds bounds = GroupWindowResize.edgeBounds(this.layout, edge);
        RenderUtils.drawRect(context, bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                HoloPanelVisuals.withAlpha(FastMasaMenuPalette.accent(), 160));
    }

    public boolean resizeFrom(int startX, int startWidth, int deltaX, GroupWindowResize.Edge edge,
            int screenWidth, int screenHeight) {
        if (this.layout == null) {
            return false;
        }
        GroupWindowResize.Bounds bounds = GroupWindowResize.resize(startX, startWidth, deltaX, edge, screenWidth);
        boolean changed = QuickMessageStore.setWindowBounds(this.groupId, bounds.x(), this.layout.y(), bounds.width());
        QuickMessageStore.get(this.groupId).ifPresent(group -> refreshLayout(group, screenWidth, screenHeight));
        return changed;
    }

    public void toggleCollapsed() {
        QuickMessageStore.get(this.groupId).ifPresent(group -> QuickMessageStore.setWindowState(group.id(),
                !group.collapsed(), group.x(), group.y()));
    }

    public boolean moveTo(int requestedX, int requestedY, int screenWidth, int screenHeight) {
        if (this.layout == null) {
            return false;
        }
        int[] position = FloatingGroupPanel.clampPosition(requestedX, requestedY, screenWidth, screenHeight,
                this.layout.width(), this.layout.height(), this.layout.safeMargin());
        return QuickMessageStore.get(this.groupId).map(group -> QuickMessageStore.setWindowState(group.id(),
                group.collapsed(), position[0], position[1])).filter(updated ->
                position[0] != this.layout.x() || position[1] != this.layout.y()).orElse(false);
    }

    public void render(GuiContext context, int screenWidth, int screenHeight, int mouseX, int mouseY,
            boolean focused, boolean dragging) {
        QuickMessageGroup group = QuickMessageStore.get(this.groupId).orElse(null);
        if (group == null) {
            this.layout = null;
            return;
        }
        this.refreshContent(group);
        this.visuals.update(group.collapsed());
        this.refreshLayout(group, screenWidth, screenHeight);
        this.layout = visuals.visibleLayout(fullLayout);
        this.refreshText(group);
        this.scrollOffset = this.layout.clampScrollOffset(this.scrollOffset);
        if (this.layout.width() <= 0 || this.layout.height() <= 0) {
            return;
        }

        visuals.drawFrame(context, font, layout, group.name(), focused, dragging);
        visuals.hover(hitTest(mouseX, mouseY).itemIndex());
        if (visuals.collapsed()) {
            return;
        }

        List<QuickMessage> messages = group.messages();
        for (GroupWindowLayout.Row row : this.layout.rows()) {
            if (!this.layout.isRowFullyVisible(row, this.scrollOffset) || row.itemIndex() >= messages.size()) {
                continue;
            }
            int y = row.y() - this.scrollOffset;
            QuickMessage message = messages.get(row.itemIndex());
            RenderUtils.drawRect(context, row.x(), y, row.width(), row.height(),
                    visuals.rowBackground(row.itemIndex(), FastMasaMenuPalette.ROW));
            if (message.id().equals(sentId) && HoloPanelVisuals.now() < sentUntil) {
                HoloPanelVisuals.check(context, row.x() + ROW_PADDING + 4, y + ROW_HEIGHT / 2, FastMasaMenuPalette.accent());
            } else {
                HoloPanelVisuals.messageIcon(context, row.x() + ROW_PADDING, y + 3, message.isCommand(),
                        message.isCommand() ? FastMasaMenuPalette.accent() : FastMasaMenuPalette.MUTED);
            }
            context.drawString(this.font, this.renderedNames.get(row.itemIndex()),
                    row.x() + ROW_PADDING + 14,
                    FloatingTextLayout.centeredTextY(y, row.height(), this.font.lineHeight), FastMasaMenuPalette.TEXT,
                    false);
        }

        visuals.drawScrollbar(context, layout, scrollOffset);
    }

    public GroupWindowHitTest.Result hitTest(int mouseX, int mouseY) {
        if (this.layout == null) {
            return new GroupWindowHitTest.Result(GroupWindowHitTest.Target.NONE, -1);
        }
        GroupWindowHitTest.Bounds scrollbar = this.layout.maxScrollOffset() > 0
                ? new GroupWindowHitTest.Bounds(this.layout.x() + this.layout.width() - 7,
                this.layout.y() + this.layout.headerHeight(), 8, this.layout.height() - this.layout.headerHeight()) : null;
        return GroupWindowHitTest.hitTest(this.layout, this.scrollOffset, mouseX, mouseY, scrollbar, List.of());
    }

    public QuickMessage messageAt(int index) {
        return QuickMessageStore.get(this.groupId).filter(group -> index >= 0 && index < group.messages().size())
                .map(group -> group.messages().get(index)).orElse(null);
    }

    public void scroll(double verticalAmount) {
        if (this.layout != null) {
            this.scrollOffset = this.layout.clampScrollOffset(this.scrollOffset + (verticalAmount < 0 ? ROW_HEIGHT : -ROW_HEIGHT));
        }
    }

    private void refreshContent(QuickMessageGroup group) {
        if (this.contentRevision == QuickMessageStore.contentRevision()) {
            return;
        }
        this.rowHeights = new int[group.messages().size()];
        java.util.Arrays.fill(this.rowHeights, ROW_HEIGHT);
        int width = this.font.width(group.name()) + 34;
        for (QuickMessage message : group.messages()) {
            width = Math.max(width, this.font.width(message.displayName()) + ROW_PADDING * 2 + 15);
        }
        this.contentWidth = Math.max(MIN_CONTENT_WIDTH, Math.min(MAX_CONTENT_WIDTH, width));
        this.contentRevision = QuickMessageStore.contentRevision();
        this.layout = null;
        this.textRevision = -1;
    }

    private void refreshLayout(QuickMessageGroup group, int screenWidth, int screenHeight) {
        int effectiveContentWidth = group.width() > 0
                ? Math.max(0, Math.min(group.width(), Math.max(0, screenWidth)) - GroupWindowLayout.WINDOW_PADDING * 2)
                : this.contentWidth;
        if (this.layout != null && this.layoutScreenWidth == screenWidth && this.layoutScreenHeight == screenHeight
                && this.layoutRequestedX == group.x() && this.layoutRequestedY == group.y()
                && this.layoutCollapsed == visuals.collapsed() && this.layoutContentWidth == effectiveContentWidth) {
            return;
        }
        this.fullLayout = GroupWindowLayout.calculate(screenWidth, screenHeight, group.x(), group.y(), visuals.collapsed(),
                visuals.collapsed() ? EMPTY_ROW_HEIGHTS : this.rowHeights, effectiveContentWidth);
        this.layout = fullLayout;
        this.layoutScreenWidth = screenWidth;
        this.layoutScreenHeight = screenHeight;
        this.layoutRequestedX = group.x();
        this.layoutRequestedY = group.y();
        this.layoutCollapsed = visuals.collapsed();
        this.layoutContentWidth = effectiveContentWidth;
    }

    private void refreshText(QuickMessageGroup group) {
        int width = this.layout == null ? 0 : this.layout.width();
        boolean collapsed = visuals.collapsed();
        if (this.textRevision == this.contentRevision && this.textWidth == width && this.textCollapsed == collapsed) {
            return;
        }
        if (collapsed || this.layout == null) {
            this.renderedNames = List.of();
        } else {
            List<String> names = new java.util.ArrayList<>(group.messages().size());
            for (int index = 0; index < group.messages().size(); index++) {
                GroupWindowLayout.Row row = this.layout.rows().get(index);
                names.add(fitText(group.messages().get(index).displayName(), row.width() - ROW_PADDING * 2 - 15));
            }
            this.renderedNames = List.copyOf(names);
        }
        this.textRevision = this.contentRevision;
        this.textWidth = width;
        this.textCollapsed = collapsed;
    }

    private String fitText(String text, int maxWidth) {
        return FloatingGroupPanel.fitText(text, maxWidth, this.font::width);
    }
}
