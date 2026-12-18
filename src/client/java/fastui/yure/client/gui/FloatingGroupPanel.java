/*
 * Visual behavior adapted from Meteor Client's WMeteorWindow.java,
 * WMeteorModule.java, and WMeteorSlider.java.
 * Source: https://github.com/MeteorDevelopment/meteor-client
 * License: GPL-3.0
 */
package fastui.yure.client.gui;

import fastui.yure.FastMasaConfig;
import fastui.yure.client.index.ConfigIndexEntry;
import fastui.yure.client.index.ConfigIndexService;
import fastui.yure.client.shortcut.ResolvedShortcut;
import fastui.yure.client.shortcut.ShortcutControl;
import fastui.yure.client.shortcut.ShortcutResolver;
import fastui.yure.config.ConfigGroup;
import fastui.yure.config.ConfigGroupStore;
import fastui.yure.config.FastMasaConfigs;
import fastui.yure.config.GroupItem;
import fastui.yure.config.ShortcutControlType;
import fastui.yure.config.ShortcutEntry;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.gui.Font;
import fi.dy.masa.malilib.config.IConfigBase;
import net.minecraft.client.gui.navigation.ScreenRectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import static fastui.yure.client.gui.GroupWindowLayout.ROW_HEIGHT;
import static fastui.yure.client.gui.GroupWindowLayout.ROW_PADDING;

/** 分组浮动窗口。布局、绘制和命中测试共用同一份行模型。 */
public final class FloatingGroupPanel {
    private static final int TEXT = FastMasaMenuPalette.TEXT;
    private static final int MUTED = FastMasaMenuPalette.MUTED;
    private static final int TRACK = FastMasaMenuPalette.TRACK;
    private static final int SLIDER_TOP = ROW_HEIGHT + 1;
    private static final int SLIDER_HEIGHT = 11;
    static final int EXPANDED_HEIGHT = SLIDER_TOP + SLIDER_HEIGHT + 1;
    private static final int MIN_CONTENT_WIDTH = 96;
    private static final int EXPANDED_MAX_CONTENT_WIDTH = 158;
    private static final int RESET_WIDTH = 14;
    private final Map<Integer, HoloPanelVisuals.Transition> switches = new java.util.HashMap<>();
    private final Map<Integer, HoloPanelVisuals.Transition> expansions = new java.util.HashMap<>();
    private static final int[] EMPTY_ROW_HEIGHTS = new int[0];
    /**
     * 跑马灯速度，单位 px/s。当前 30 约为每 33ms 前进 1px；调小更慢，调大更快。
     * GuiContext 文本坐标是整数像素，因此实际位置变化频率约等于该数值，不能独立强制提高帧率。
     */
    private static final double MARQUEE_PIXELS_PER_SECOND = 30.0;

    private final Font font;
    private final String groupId;
    private final WindowVisuals visuals = new WindowVisuals();
    private GroupWindowLayout fullLayout;
    private GroupWindowLayout layout;
    private List<RowModel> rows = List.of();
    private List<GroupWindowHitTest.ItemControls> controls = List.of();
    private int[] rowHeights = new int[0];
    private int contentWidth;
    private long resolvedContentRevision = -1;
    private Map<ConfigIndexService.Target, ConfigIndexEntry> resolvedIndex = Map.of();
    private int layoutScreenWidth = -1;
    private int layoutScreenHeight = -1;
    private int layoutRequestedX;
    private int layoutRequestedY;
    private int layoutContentWidth = -1;
    private boolean layoutCollapsed;
    private int scrollOffset;
    private int editingItemIndex = -1;
    private String editingValue = "";
    private boolean editingValueSelected;

    public FloatingGroupPanel(Font font, String groupId) {
        this.font = font;
        this.groupId = groupId;
    }

    public String groupId() {
        return this.groupId;
    }

    public int x() { return this.layout == null ? 0 : this.layout.x(); }
    public int y() { return this.layout == null ? 0 : this.layout.y(); }
    public int width() { return this.layout == null ? 0 : this.layout.width(); }

    public boolean contains(int mouseX, int mouseY) {
        return GroupWindowResize.contains(this.layout, mouseX, mouseY);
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
        boolean changed = ConfigGroupStore.setWindowBounds(this.groupId, bounds.x(), this.layout.y(), bounds.width());
        ConfigGroupStore.get(this.groupId).ifPresent(group -> refreshLayout(group, screenWidth, screenHeight));
        return changed;
    }

    public void beginEditingValue(int itemIndex, String value) {
        this.editingItemIndex = itemIndex;
        this.editingValue = value;
        this.editingValueSelected = true;
    }

    public void updateEditingValue(String value) {
        this.editingValue = value;
        this.editingValueSelected = false;
    }

    public void clearEditingValue() {
        this.editingItemIndex = -1;
        this.editingValue = "";
        this.editingValueSelected = false;
    }

    public boolean isCollapseHit(int mouseX, int mouseY) {
        return this.layout != null && this.layout.headerHeight() >= 16 && this.layout.width() >= 20
                && GuiHitTest.isInside(mouseX, mouseY, this.layout.x() + this.layout.width() - 20,
                this.layout.y(), 20, this.layout.headerHeight());
    }

    public void toggleCollapsed() {
        ConfigGroupStore.get(this.groupId).ifPresent(group -> ConfigGroupStore.setWindowState(group.id(),
                !group.collapsed(), group.x(), group.y()));
    }

    public boolean moveTo(int requestedX, int requestedY, int screenWidth, int screenHeight) {
        if (this.layout == null) {
            return false;
        }
        int[] position = clampPosition(requestedX, requestedY, screenWidth, screenHeight, this.layout.width(),
                this.layout.height(), this.layout.safeMargin());
        int clampedX = position[0];
        int clampedY = position[1];
        return ConfigGroupStore.get(this.groupId).map(group -> {
            if (!positionChangedFromLayout(this.layout.x(), this.layout.y(), clampedX, clampedY)) {
                return false;
            }
            return ConfigGroupStore.setWindowState(group.id(), group.collapsed(), clampedX, clampedY);
        }).orElse(false);
    }

    static boolean positionChanged(int storedX, int storedY, int candidateX, int candidateY) {
        return storedX != candidateX || storedY != candidateY;
    }

    static boolean positionChangedFromLayout(int renderedX, int renderedY, int candidateX, int candidateY) {
        return positionChanged(renderedX, renderedY, candidateX, candidateY);
    }

    static int[] clampPosition(int requestedX, int requestedY, int screenWidth, int screenHeight,
            int windowWidth, int windowHeight, int safeMargin) {
        int maxX = Math.max(safeMargin, screenWidth - safeMargin - windowWidth);
        int maxY = Math.max(safeMargin, screenHeight - safeMargin - windowHeight);
        int clampedX = screenWidth >= windowWidth + safeMargin * 2
                ? Math.max(safeMargin, Math.min(maxX, requestedX))
                : Math.max(0, Math.min(Math.max(0, screenWidth - windowWidth), requestedX));
        int clampedY = screenHeight >= windowHeight + safeMargin * 2
                ? Math.max(safeMargin, Math.min(maxY, requestedY))
                : Math.max(0, Math.min(Math.max(0, screenHeight - windowHeight), requestedY));
        return new int[]{clampedX, clampedY};
    }

    public void render(GuiContext context, int screenWidth, int screenHeight, int mouseX, int mouseY,
            boolean focused, boolean dragging, Map<ConfigIndexService.Target, ConfigIndexEntry> indexByTarget) {
        ConfigGroup group = ConfigGroupStore.get(this.groupId).orElse(null);
        if (group == null) {
            this.layout = null;
            return;
        }
        this.refreshRows(group, indexByTarget);
        long now = HoloPanelVisuals.now();
        for (var entry : expansions.entrySet()) {
            int index = entry.getKey();
            boolean open = rows.get(index).item().expanded();
            float t = entry.getValue().update(open, now, 120);
            int height = ROW_HEIGHT + Math.round((EXPANDED_HEIGHT - ROW_HEIGHT) * t);
            if (rowHeights[index] != height) {
                rowHeights[index] = height;
                layout = null;
            }
        }
        this.visuals.update(group.collapsed());
        this.refreshLayout(group, screenWidth, screenHeight);
        this.layout = visuals.visibleLayout(fullLayout);
        this.scrollOffset = this.layout.clampScrollOffset(this.scrollOffset);

        if (this.layout.width() <= 0 || this.layout.height() <= 0) {
            return;
        }

        int accent = FastMasaMenuPalette.accent();
        visuals.drawFrame(context, font, layout, group.name(), focused, dragging);
        visuals.hover(hitTest(mouseX, mouseY).itemIndex());
        if (visuals.collapsed()) {
            return;
        }

        // 滚动只改变绘制位置；layout.rows() 始终保存未滚动坐标，供 hitTest 复用。
        for (int indexInRows = 0; indexInRows < this.rows.size(); indexInRows++) {
            GroupWindowLayout.Row row = this.layout.rows().get(indexInRows);
            if (!this.layout.isRowFullyVisible(row, this.scrollOffset)) {
                continue;
            }
            int y = row.y() - this.scrollOffset;
            drawRow(context, this.rows.get(indexInRows), indexInRows, row.x(), y, row.width(), mouseX, mouseY, accent);
        }

        visuals.drawScrollbar(context, layout, scrollOffset);
    }

    public GroupWindowHitTest.Result hitTest(int mouseX, int mouseY) {
        if (this.layout == null) {
            return new GroupWindowHitTest.Result(GroupWindowHitTest.Target.NONE, -1);
        }
        GroupWindowHitTest.Bounds scrollbar = this.layout.maxScrollOffset() > 0
                ? new GroupWindowHitTest.Bounds(this.layout.x() + this.layout.width() - 7,
                        this.layout.y() + this.layout.headerHeight(), 8,
                        this.layout.height() - this.layout.headerHeight())
                : null;
        return GroupWindowHitTest.hitTest(this.layout, this.scrollOffset, mouseX, mouseY, scrollbar, this.controls);
    }

    public int scroll(double verticalAmount) {
        if (this.layout == null) {
            return this.scrollOffset;
        }
        int delta = verticalAmount < 0 ? ROW_HEIGHT : -ROW_HEIGHT;
        this.scrollOffset = this.layout.clampScrollOffset(this.scrollOffset + delta);
        return this.scrollOffset;
    }

    public double sliderRatioAt(int itemIndex, int mouseX) {
        if (itemIndex < 0 || itemIndex >= this.controls.size()) {
            return 0.0;
        }
        GroupWindowHitTest.Bounds slider = this.controls.get(itemIndex).slider();
        if (slider == null) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (mouseX - slider.x()) / (double) slider.width()));
    }

    public ResolvedShortcut shortcutAt(int itemIndex) {
        if (itemIndex < 0 || itemIndex >= this.rows.size()) {
            return null;
        }
        ResolvedShortcut shortcut = this.rows.get(itemIndex).shortcut();
        return isAvailableRow(shortcut) ? shortcut : null;
    }

    public boolean isSystemConfigRow(int itemIndex) {
        return isSystemConfigRow(this.groupId, itemIndex);
    }

    public int groupItemIndexAt(int rowIndex) {
        if (rowIndex < 0 || rowIndex >= this.rows.size()) {
            return -1;
        }
        return groupItemIndexForRow(this.groupId, rowIndex);
    }

    static boolean hasSystemConfigEntry(String groupId) {
        return "default".equals(groupId);
    }

    static int systemRowCount(String groupId) {
        return hasSystemConfigEntry(groupId) ? 3 : 0;
    }

    static boolean isSystemConfigRow(String groupId, int rowIndex) {
        return hasSystemConfigEntry(groupId) && rowIndex == 0;
    }

    static int groupItemIndexForRow(String groupId, int rowIndex) {
        int itemIndex = rowIndex - systemRowCount(groupId);
        return itemIndex < 0 ? -1 : itemIndex;
    }

    static boolean isAvailableRow(ResolvedShortcut shortcut) {
        return shortcut != null;
    }

    /**
     * 将持久化的 GroupItem 解析为当前帧可绘制的行。
     * 系统行的 item 允许为 null，失效的外部配置则 shortcut 为 null；后续代码必须区分这两种情况。
     */
    private List<RowModel> buildRows(ConfigGroup group,
            Map<ConfigIndexService.Target, ConfigIndexEntry> indexByTarget) {
        List<RowModel> result = new ArrayList<>();
        if (hasSystemConfigEntry(group.id())) {
            result.add(new RowModel(null, null, true, ROW_HEIGHT));
            result.add(systemBooleanRow(FastMasaConfigs.Generic.RELEASE_TO_CLOSE));
            result.add(systemBooleanRow(FastMasaConfigs.Generic.CLOSE_ON_INVENTORY_KEY));
        }
        for (GroupItem item : group.items()) {
            ShortcutEntry shortcut = new ShortcutEntry(item.modId(), item.groupId(), item.configName(), "",
                    ShortcutControlType.SLIDER, 1.0, null, null);
            ResolvedShortcut resolved = ShortcutResolver.find(indexByTarget, shortcut)
                    .map(entry -> new ResolvedShortcut(shortcut, entry)).orElse(null);
            boolean numeric = resolved != null && ShortcutControl.isNumeric(resolved.configEntry().config());
            result.add(new RowModel(item, resolved, false, numeric && item.expanded() ? EXPANDED_HEIGHT : ROW_HEIGHT));
        }
        return List.copyOf(result);
    }

    private void refreshRows(ConfigGroup group, Map<ConfigIndexService.Target, ConfigIndexEntry> indexByTarget) {
        long contentRevision = ConfigGroupStore.contentRevision();
        if (this.resolvedContentRevision == contentRevision && this.resolvedIndex == indexByTarget) {
            return;
        }

        this.rows = buildRows(group, indexByTarget);
        expansions.keySet().removeIf(index -> index >= rows.size() || !rows.get(index).numeric());
        this.rowHeights = new int[this.rows.size()];
        for (int index = 0; index < this.rows.size(); index++) {
            this.rowHeights[index] = this.rows.get(index).height();
            if (rows.get(index).numeric()) {
                expansions.computeIfAbsent(index, ignored -> new HoloPanelVisuals.Transition());
            }
        }
        this.contentWidth = measureContentWidth(group.name());
        this.resolvedContentRevision = contentRevision;
        this.resolvedIndex = indexByTarget;
        this.layout = null;
    }

    private void refreshLayout(ConfigGroup group, int screenWidth, int screenHeight) {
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
        this.controls = visuals.collapsed() ? List.of() : buildControls();
        this.layoutScreenWidth = screenWidth;
        this.layoutScreenHeight = screenHeight;
        this.layoutRequestedX = group.x();
        this.layoutRequestedY = group.y();
        this.layoutCollapsed = visuals.collapsed();
        this.layoutContentWidth = effectiveContentWidth;
    }

    private RowModel systemBooleanRow(IConfigBase config) {
        ConfigIndexEntry entry = new ConfigIndexEntry(FastMasaConfig.MOD_ID, FastMasaConfig.MOD_NAME,
                "generic", FastMasaConfig.MOD_NAME, config.getName(), config.getConfigGuiDisplayName(), config);
        ShortcutEntry shortcut = new ShortcutEntry(FastMasaConfig.MOD_ID, "generic", config.getName(), "",
                ShortcutControlType.TOGGLE, 1.0, null, null);
        return new RowModel(null, new ResolvedShortcut(shortcut, entry), true, ROW_HEIGHT);
    }

    /**
     * 为每行生成交互矩形。绘制使用 expandBounds/sliderBounds，同一组函数也在这里使用，
     * 因此调整控件位置时只改 bounds 函数，不要在 QuickConfigScreen 里写第二套坐标。
     */
    private List<GroupWindowHitTest.ItemControls> buildControls() {
        if (this.layout == null) {
            return List.of();
        }
        List<GroupWindowHitTest.ItemControls> result = new ArrayList<>();
        for (int index = 0; index < this.rows.size(); index++) {
            GroupWindowLayout.Row row = this.layout.rows().get(index);
            RowModel model = this.rows.get(index);
            GroupWindowHitTest.Bounds expand = model.numeric()
                    ? expandBounds(row)
                    : null;
            GroupWindowHitTest.Bounds slider = model.numeric() && row.height() >= EXPANDED_HEIGHT
                    ? sliderBounds(row)
                    : null;
            GroupWindowHitTest.Bounds value = model.numeric() ? valueBounds(row) : null;
            GroupWindowHitTest.Bounds reset = slider == null ? null : resetBounds(row);
            result.add(new GroupWindowHitTest.ItemControls(index, expand, slider, value, reset));
        }
        return List.copyOf(result);
    }

    private void drawRow(GuiContext context, RowModel row, int rowIndex, int x, int y, int width, int mouseX,
            int mouseY, int accent) {
        int backgroundAlpha = FastMasaConfigs.Generic.FLOATING_BACKGROUND_ALPHA.getIntegerValue();
        if (row.shortcut() == null) {
            if (!row.systemConfig()) {
                drawUnavailableRow(context, row, rowIndex, x, y, width);
                return;
            }
            RenderUtils.drawRect(context, x, y, width, row.height(),
                    HoloPanelVisuals.withAlpha(FastMasaMenuPalette.SYSTEM_ROW, backgroundAlpha));
            drawMarqueeLabel(context, StringUtils.translate("fast-masa-config.gui.system.open_full_config"), x, y,
                    width, ROW_HEIGHT, width - 12, 0, TEXT);
            RenderUtils.drawRect(context, x, y, 2, ROW_HEIGHT, accent);
            return;
        }
        var config = row.shortcut().configEntry().config();
        boolean numeric = row.numeric();
        int height = rowHeights[rowIndex];
        RenderUtils.drawRect(context, x, y, width, height, visuals.rowBackground(rowIndex, FastMasaMenuPalette.ROW));
        String label = row.shortcut().configEntry().displayName();
        if (!numeric) {
            boolean enabled = ShortcutControl.getBooleanValue(config);
            float progress = switches.computeIfAbsent(rowIndex, ignored -> new HoloPanelVisuals.Transition())
                    .update(enabled, HoloPanelVisuals.now(), 100);
            drawMarqueeLabel(context, label, x, y, width, ROW_HEIGHT, width - 32, rowIndex, TEXT);
            HoloPanelVisuals.drawSwitch(context, x + width - 25, y + (ROW_HEIGHT - 9) / 2, progress, accent);
            return;
        }
        var bounds = new GroupWindowLayout.Row(rowIndex, x, y, width, height);
        var value = valueBounds(bounds);
        drawMarqueeLabel(context, label, x, y, width, ROW_HEIGHT, value.x() - x - 8, rowIndex, TEXT);
        boolean editing = rowIndex == editingItemIndex;
        String raw = editing ? editingValue : ShortcutControl.getValueText(config);
        String shown = fitText(raw + (editing && System.currentTimeMillis() / 500L % 2 == 0 ? "|" : ""), value.width() - 3);
        if (editing || value.contains(mouseX, mouseY)) {
            RenderUtils.drawRect(context, value.x(), value.y(), value.width(), value.height(),
                    editing && editingValueSelected ? accent : TRACK);
            HoloPanelVisuals.drawBorder(context, value.x(), value.y(), value.width(), value.height(), accent);
        }
        context.drawString(font, shown, value.x() + value.width() - 2 - font.width(shown),
                FloatingTextLayout.centeredTextY(y, ROW_HEIGHT, font.lineHeight),
                editing ? TEXT : MUTED, false);
        var expand = expandBounds(bounds);
        float open = (height - ROW_HEIGHT) / (float) (EXPANDED_HEIGHT - ROW_HEIGHT);
        HoloPanelVisuals.chevron(context, expand.x() + expand.width() / 2, y + ROW_HEIGHT / 2, open, open > 0 ? accent : MUTED);
        if (height < EXPANDED_HEIGHT) return;
        var slider = sliderBounds(bounds);
        int fill = (int) Math.round(slider.width() * ShortcutControl.getSliderRatio(row.shortcut()));
        int thickness = slider.contains(mouseX, mouseY) ? 5 : 3;
        int trackY = slider.y() + (slider.height() - thickness) / 2;
        RenderUtils.drawRect(context, slider.x(), trackY, slider.width(), thickness, TRACK);
        RenderUtils.drawRect(context, slider.x(), trackY, fill, thickness, accent);
        drawSliderHandle(context, slider.x() + fill - 2, slider.y() + 3, TEXT);
        var reset = resetBounds(bounds);
        boolean modified = config instanceof fi.dy.masa.malilib.config.IConfigResettable resettable && resettable.isModified();
        HoloPanelVisuals.resetIcon(context, reset.x() + 3, reset.y() + 2,
                reset.contains(mouseX, mouseY) ? TEXT : modified ? accent : FastMasaMenuPalette.NEUTRAL);
    }

    private void drawUnavailableRow(GuiContext context, RowModel row, int rowIndex, int x, int y, int width) {
        int backgroundAlpha = FastMasaConfigs.Generic.FLOATING_BACKGROUND_ALPHA.getIntegerValue();
        RenderUtils.drawRect(context, x, y, width, row.height(),
                HoloPanelVisuals.withAlpha(FastMasaMenuPalette.ROW, backgroundAlpha));
        drawMarqueeLabel(context, row.item().configName(), x, y, width, ROW_HEIGHT, width - 8, rowIndex,
                FastMasaMenuPalette.UNAVAILABLE_TEXT);
    }

    private String fitText(String text, int maxWidth) {
        return fitText(text, maxWidth, this.font::width);
    }

    static String fitText(String text, int maxWidth, ToIntFunction<String> width) {
        if (text == null || maxWidth <= 0) {
            return "";
        }
        if (width.applyAsInt(text) <= maxWidth) {
            return text;
        }
        String ellipsis = width.applyAsInt("...") <= maxWidth ? "..." : "";
        int low = 0;
        int high = text.codePointCount(0, text.length());
        while (low < high) {
            int mid = low + (high - low + 1) / 2;
            String candidate = text.substring(0, text.offsetByCodePoints(0, mid)) + ellipsis;
            if (width.applyAsInt(candidate) <= maxWidth) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return text.substring(0, text.offsetByCodePoints(0, low)) + ellipsis;
    }

    static GroupWindowHitTest.Bounds expandBounds(GroupWindowLayout.Row row) {
        int width = Math.min(16, Math.max(0, row.width() - 4));
        return new GroupWindowHitTest.Bounds(row.x() + Math.max(0, row.width() - width - 2), row.y(), width, ROW_HEIGHT);
    }

    static GroupWindowHitTest.Bounds valueBounds(GroupWindowLayout.Row row) {
        int end = expandBounds(row).x();
        int width = Math.min(48, Math.max(0, (end - row.x()) / 2));
        return new GroupWindowHitTest.Bounds(end - width, row.y() + 1, width, ROW_HEIGHT - 2);
    }

    static GroupWindowHitTest.Bounds resetBounds(GroupWindowLayout.Row row) {
        int width = Math.min(RESET_WIDTH, Math.max(0, row.width() - 4));
        return new GroupWindowHitTest.Bounds(row.x() + Math.max(0, row.width() - width - 4),
                row.y() + SLIDER_TOP, width, SLIDER_HEIGHT);
    }

    static GroupWindowHitTest.Bounds sliderBounds(GroupWindowLayout.Row row) {
        int x = row.x() + Math.min(ROW_PADDING, row.width());
        return new GroupWindowHitTest.Bounds(x, row.y() + SLIDER_TOP,
                Math.max(0, resetBounds(row).x() - x - 3), SLIDER_HEIGHT);
    }

    /** 4x4px 菱形滑块把手。改尺寸时也要同步调整 drawRow() 中的 handleY 和横向 -2px 偏移。 */
    private void drawSliderHandle(GuiContext context, int x, int y, int color) {
        RenderUtils.drawRect(context, x + 1, y, 2, 1, color);
        RenderUtils.drawRect(context, x, y + 1, 4, 2, color);
        RenderUtils.drawRect(context, x + 1, y + 3, 2, 1, color);
    }

    /**
     * 这是悬浮窗口宽度的唯一测量入口。改最大宽度、标题栏按钮或行右侧控件时，
     * 必须同步调整这里的预留宽度，否则文本会在渲染时被意外截断。
     */
    private int measureContentWidth(String groupName) {
        int width = this.font.width(groupName) + 34;
        for (RowModel row : this.rows) {
            String label = measureRowLabel(row);
            int rowWidth = this.font.width(label) + ROW_PADDING * 2 + (row.numeric() ? 70 : 24);
            // 长选项不撑大窗口，交给 drawMarqueeLabel 在固定文本区内滚动；标题则始终优先完整显示。
            width = Math.max(width, Math.min(EXPANDED_MAX_CONTENT_WIDTH, rowWidth));
        }
        return Math.max(MIN_CONTENT_WIDTH, width);
    }

    /**
     * 按像素偏移绘制完整文本，并用 GuiContext scissor 裁掉标签区域外的内容。
     * 这条路径不调用 fitText，因此长名称不会出现省略号。
     */
    private void drawMarqueeLabel(GuiContext context, String text, int rowX, int rowY, int rowWidth,
            int labelHeight, int maxWidth, int rowIndex, int textColor) {
        int labelX = rowX + ROW_PADDING;
        int labelWidth = Math.max(0, Math.min(maxWidth, rowWidth - ROW_PADDING));
        int baseline = FloatingTextLayout.centeredTextY(rowY, labelHeight, this.font.lineHeight);
        if (text == null || labelWidth <= 0) {
            return;
        }

        int textWidth = this.font.width(text);
        String renderedText = text;
        int drawX = labelX;
        if (textWidth > labelWidth && FastMasaConfigs.Generic.PANEL_ANIMATIONS.getBooleanValue()) {
            // 三个空格决定两轮文本之间的停顿距离；调大可增加分隔空白。
            String gap = "   ";
            int cycleWidth = textWidth + this.font.width(gap);
            double elapsedSeconds = System.nanoTime() / 1_000_000_000.0;
            // 17px 只是让每行错开起始相位；调为 0 可让所有跑马灯完全同步。
            double offset = (elapsedSeconds * MARQUEE_PIXELS_PER_SECOND + rowIndex * 17.0) % cycleWidth;
            renderedText = text + gap + text;
            int pixelOffset = (int) Math.floor(offset);
            drawX -= pixelOffset;
        }

        context.pushScissor(new ScreenRectangle(labelX, rowY, labelWidth, labelHeight));
        try {
            context.drawString(this.font, renderedText, drawX, baseline, textColor, false);
        } finally {
            context.popScissor();
        }
    }

    private String measureRowLabel(RowModel row) {
        if (row.systemConfig()) {
            return row.shortcut() == null
                    ? StringUtils.translate("fast-masa-config.gui.system.open_full_config")
                    : row.shortcut().configEntry().displayName();
        }
        if (row.shortcut() != null) {
            return row.shortcut().configEntry().displayName();
        }
        return row.item().configName();
    }

    private record RowModel(GroupItem item, ResolvedShortcut shortcut, boolean systemConfig, int height) {
        boolean numeric() {
            return this.shortcut != null && ShortcutControl.isNumeric(this.shortcut.configEntry().config());
        }
    }

}
