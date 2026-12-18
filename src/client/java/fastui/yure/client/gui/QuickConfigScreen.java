package fastui.yure.client.gui;

import fastui.yure.FastMasaConfig;
import fastui.yure.client.input.BoundKeyReader;
import fastui.yure.client.input.FastMasaInputHandler;
import fastui.yure.client.compat.TargetCompat;
import fastui.yure.client.message.QuickMessageSender;
import fastui.yure.client.shortcut.ResolvedShortcut;
import fastui.yure.client.shortcut.ShortcutControl;
import fastui.yure.config.ConfigGroup;
import fastui.yure.config.ConfigGroupStore;
import fastui.yure.config.FastMasaConfigs;
import fastui.yure.config.GroupItem;
import fastui.yure.config.MovementKeyPassthrough;
import fastui.yure.config.QuickMessageStore;
import fastui.yure.config.ShortcutControlType;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.hotkeys.KeybindMulti;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/** 按住热键时显示的非暂停浮动分组窗口。 */
public final class QuickConfigScreen extends Screen {
    private final QuickConfigPanel panel;
    private final List<KeyMapping> movementKeys;
    private MovementKeyPassthrough movementKeyPassthrough = new MovementKeyPassthrough(Set.of());
    private String activeFloatingGroupId;
    private String activeFloatingMessageGroupId;
    private int floatingDragOffsetX;
    private int floatingDragOffsetY;
    private String activeFloatingSliderGroupId;
    private int activeFloatingSliderIndex = -1;
    private String activeNumericInputGroupId;
    private int activeNumericInputIndex = -1;
    private String numericInputText = "";
    private boolean replaceNumericInputOnType;
    private boolean floatingDragDirty;
    private boolean floatingSliderDirty;
    private boolean redirectToFullConfig;
    private ResizeDrag activeResize;

    private record ResizeDrag(String groupId, boolean message, GroupWindowResize.Edge edge,
            int startX, int startWidth, int mouseX) {
    }

    public QuickConfigScreen() {
        super(CommonComponents.EMPTY);
        Minecraft mc = Minecraft.getInstance();
        this.panel = new QuickConfigPanel(mc);
        this.movementKeys = List.of(mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight,
                mc.options.keyJump, mc.options.keyShift, mc.options.keySprint);
    }

    @Override
    public void added() {
        ConfigGroupStore.ensureDefaultGroup();
        // 首帧渲染前预热配置索引：反射扫描可能很重，不能等 render() 里才发现要扫。
        this.panel.refreshConfigIndex();
        if (!hasVisibleFloatingWindows()) {
            // Screen.added() 仍处于 Fabric 事件初始化阶段，不能在这里直接 setScreen。
            // 延迟到首个 tick()，既保留“全隐藏时打开完整配置”的入口，也不会触发未初始化崩溃。
            this.redirectToFullConfig = true;
            return;
        }
        this.movementKeyPassthrough = createMovementPassthrough(Minecraft.getInstance());
        syncHeldMovementKeys();
    }

    private static boolean hasVisibleFloatingWindows() {
        return ConfigGroupStore.getGroups().stream().anyMatch(group -> !group.hidden())
                || QuickMessageStore.getGroups().stream().anyMatch(group -> !group.hidden());
    }

    @Override
    public void tick() {
        this.panel.refreshConfigIndex();
        if (this.redirectToFullConfig) {
            this.redirectToFullConfig = false;
            Minecraft.getInstance().setScreenAndShow(new FastMasaConfigGui(null, getHeldOpenHotkeyCodes()));
            return;
        }
        syncHeldMovementKeys();
        // Vanilla may stop text input without a focused widget; our numeric field is drawn manually.
        if (this.activeNumericInputGroupId != null) {
            TargetCompat.startTextInput(Minecraft.getInstance(), this);
        }
        if (FastMasaConfigs.Generic.RELEASE_TO_CLOSE.getBooleanValue() && this.activeNumericInputGroupId == null
                && !isOpenHotkeyPhysicallyHeld()) {
            this.onClose();
        }
    }

    @Override
    public void removed() {
        this.activeResize = null;
        clearNumericInput();
        Minecraft.getInstance().textInputManager().stopTextInput();
        syncHeldMovementKeys();
        flushPendingDragPersistence();
        super.removed();
    }

    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor gfx, int mouseX, int mouseY,
            float delta) {
        this.panel.render(fi.dy.masa.malilib.render.GuiContext.fromGuiGraphics(gfx), this.width, this.height, mouseX,
                mouseY, activeFloatingGroupId, activeFloatingMessageGroupId);
        renderResizeFeedback(gfx, mouseX, mouseY);
    }

    private void renderResizeFeedback(net.minecraft.client.gui.GuiGraphicsExtractor gfx, int mouseX, int mouseY) {
        if (this.activeResize != null) {
            if (this.activeResize.message()) {
                for (FloatingMessagePanel floating : this.panel.floatingMessagePanels()) {
                    if (floating.groupId().equals(this.activeResize.groupId())) {
                        floating.renderResizeHandle(fi.dy.masa.malilib.render.GuiContext.fromGuiGraphics(gfx),
                                this.activeResize.edge());
                        TargetCompat.requestHorizontalResizeCursor(gfx);
                        return;
                    }
                }
                return;
            }
            for (FloatingGroupPanel floating : this.panel.floatingPanels()) {
                if (floating.groupId().equals(this.activeResize.groupId())) {
                    floating.renderResizeHandle(fi.dy.masa.malilib.render.GuiContext.fromGuiGraphics(gfx),
                            this.activeResize.edge());
                    TargetCompat.requestHorizontalResizeCursor(gfx);
                    return;
                }
            }
            return;
        }
        if (this.activeFloatingGroupId != null || this.activeFloatingMessageGroupId != null
                || this.activeFloatingSliderGroupId != null) {
            return;
        }
        for (QuickConfigPanel.FloatingWindow window : this.panel.floatingWindows().reversed()) {
            if (window instanceof QuickConfigPanel.MessageWindow messageWindow) {
                GroupWindowResize.Edge edge = messageWindow.panel().resizeEdgeAt(mouseX, mouseY);
                if (edge != GroupWindowResize.Edge.NONE) {
                    messageWindow.panel().renderResizeHandle(fi.dy.masa.malilib.render.GuiContext.fromGuiGraphics(gfx), edge);
                    TargetCompat.requestHorizontalResizeCursor(gfx);
                    return;
                }
                if (messageWindow.panel().contains(mouseX, mouseY)) {
                    return;
                }
                continue;
            }
            FloatingGroupPanel floating = ((QuickConfigPanel.ConfigWindow) window).panel();
            GroupWindowResize.Edge edge = floating.resizeEdgeAt(mouseX, mouseY);
            if (edge != GroupWindowResize.Edge.NONE) {
                floating.renderResizeHandle(fi.dy.masa.malilib.render.GuiContext.fromGuiGraphics(gfx), edge);
                TargetCompat.requestHorizontalResizeCursor(gfx);
                return;
            }
            if (floating.contains(mouseX, mouseY)) {
                return;
            }
        }
    }

    @Override
    public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor gfx, int mouseX, int mouseY,
            float delta) {
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubleClick) {
        return this.handleMouseClicked(click.x(), click.y(), click.input());
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent click, double dragXAmount,
            double dragYAmount) {
        return this.handleMouseDragged(click.x(), click.y(), click.input(), dragXAmount, dragYAmount);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent click) {
        return this.handleMouseReleased(click.x(), click.y(), click.input());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        return this.handleMouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    public boolean handleMouseClicked(double mouseX, double mouseY, int button) {
        if (this.activeNumericInputGroupId == null && shouldCloseOnHotkey(button - 100)) {
            this.onClose();
            return true;
        }
        if (this.activeResize != null) {
            return true;
        }
        int x = (int) mouseX;
        int y = (int) mouseY;
        for (QuickConfigPanel.FloatingWindow window : this.panel.floatingWindows().reversed()) {
            if (window instanceof QuickConfigPanel.MessageWindow messageWindow) {
                if (this.handleMessageWindowClick(messageWindow.panel(), x, y, button)
                        || messageWindow.panel().contains(x, y)) {
                    return true;
                }
                continue;
            }

            FloatingGroupPanel floating = ((QuickConfigPanel.ConfigWindow) window).panel();
            if (this.handleConfigWindowClick(floating, x, y, button) || floating.contains(x, y)) {
                return true;
            }
        }
        commitNumericInput();
        return false;
    }

    private boolean handleMessageWindowClick(FloatingMessagePanel floating, int x, int y, int button) {
        GroupWindowResize.Edge edge = floating.resizeEdgeAt(x, y);
        // 折叠按钮的最右 2px 与右侧缩放热区重叠，按钮优先，避免点“-”变成拉宽窗口。
        if (TargetCompat.isPrimaryMouseButton(button) && edge != GroupWindowResize.Edge.NONE
                && floating.isCollapseHit(x, y) == false) {
            commitNumericInput();
            this.panel.raiseFloatingMessageGroup(floating.groupId());
            this.activeResize = new ResizeDrag(floating.groupId(), true, edge, floating.x(), floating.width(), x);
            return true;
        }
        GroupWindowHitTest.Result hit = floating.hitTest(x, y);
        if (hit.target() == GroupWindowHitTest.Target.NONE) {
            return false;
        }

        // 数值输入是单一焦点状态，切换到消息窗口前必须结束它，避免后续按键被旧输入框吞掉。
        if (shouldCommitNumericInputBeforeWindowInteraction(true, hit.target())) {
            commitNumericInput();
        }
        this.panel.raiseFloatingMessageGroup(floating.groupId());
        if (hit.target() == GroupWindowHitTest.Target.HEADER) {
            if (floating.isCollapseHit(x, y)) {
                floating.toggleCollapsed();
                persistRuntimeGroupState();
            } else {
                this.activeFloatingMessageGroupId = floating.groupId();
                this.floatingDragOffsetX = x - floating.x();
                this.floatingDragOffsetY = y - floating.y();
            }
        } else if (hit.target() == GroupWindowHitTest.Target.ROW) {
            var message = floating.messageAt(hit.itemIndex());
            if (QuickMessageSender.send(message)) {
                floating.markSent(message);
            }
        }
        return true;
    }

    private boolean handleConfigWindowClick(FloatingGroupPanel floating, int x, int y, int button) {
        GroupWindowResize.Edge edge = floating.resizeEdgeAt(x, y);
        // 折叠按钮的最右 2px 与右侧缩放热区重叠，按钮优先，避免点“-”变成拉宽窗口。
        if (TargetCompat.isPrimaryMouseButton(button) && edge != GroupWindowResize.Edge.NONE
                && floating.isCollapseHit(x, y) == false) {
            commitNumericInput();
            this.panel.raiseFloatingGroup(floating.groupId());
            this.activeResize = new ResizeDrag(floating.groupId(), false, edge, floating.x(), floating.width(), x);
            return true;
        }
        GroupWindowHitTest.Result hit = floating.hitTest(x, y);
        if (hit.target() == GroupWindowHitTest.Target.NONE) {
            return false;
        }

        this.panel.raiseFloatingGroup(floating.groupId());
        ResolvedShortcut shortcut = floating.shortcutAt(hit.itemIndex());
        if (hit.target() == GroupWindowHitTest.Target.VALUE && shortcut != null) {
            beginNumericInput(floating, hit.itemIndex(), shortcut);
            return true;
        }
        if (hit.target() == GroupWindowHitTest.Target.RESET && shortcut != null) {
            commitNumericInput();
            ShortcutControl.reset(shortcut);
            return true;
        }

        commitNumericInput();
        if (hit.target() == GroupWindowHitTest.Target.HEADER) {
            if (floating.isCollapseHit(x, y)) {
                floating.toggleCollapsed();
                persistRuntimeGroupState();
            } else {
                this.activeFloatingGroupId = floating.groupId();
                this.floatingDragOffsetX = x - floating.x();
                this.floatingDragOffsetY = y - floating.y();
            }
            return true;
        }
        if (shouldOpenSystemConfigRow(hit.target(), floating.isSystemConfigRow(hit.itemIndex()))) {
            Minecraft.getInstance().setScreenAndShow(new FastMasaConfigGui(null, getHeldOpenHotkeyCodes(), floating.groupId()));
            return true;
        }
        if (shortcut == null) {
            return true;
        }
        if (hit.target() == GroupWindowHitTest.Target.ROW
                && ShortcutControl.getControlType(shortcut.configEntry().config()) == ShortcutControlType.TOGGLE) {
            ShortcutControl.toggle(shortcut);
            return true;
        }
        if (hit.target() == GroupWindowHitTest.Target.ROW || hit.target() == GroupWindowHitTest.Target.EXPAND) {
            if (ShortcutControl.isNumeric(shortcut.configEntry().config())) {
                toggleExpanded(floating.groupId(), floating.groupItemIndexAt(hit.itemIndex()));
            }
            return true;
        }
        if (hit.target() == GroupWindowHitTest.Target.SLIDER) {
            this.activeFloatingSliderGroupId = floating.groupId();
            this.activeFloatingSliderIndex = hit.itemIndex();
            boolean changed = ShortcutControl.applySliderValue(shortcut,
                    floating.sliderRatioAt(hit.itemIndex(), x));
            this.floatingSliderDirty |= changed && FastMasaConfig.MOD_ID.equals(shortcut.configEntry().modId());
        }
        return true;
    }

    public boolean handleMouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (this.activeResize != null) {
            if (TargetCompat.isPrimaryMouseButton(button)) {
                if (this.activeResize.message()) {
                    for (FloatingMessagePanel floating : this.panel.floatingMessagePanels()) {
                        if (floating.groupId().equals(this.activeResize.groupId())) {
                            this.floatingDragDirty |= floating.resizeFrom(this.activeResize.startX(),
                                    this.activeResize.startWidth(), (int) mouseX - this.activeResize.mouseX(),
                                    this.activeResize.edge(), this.width, this.height);
                            break;
                        }
                    }
                    return true;
                }
                for (FloatingGroupPanel floating : this.panel.floatingPanels()) {
                    if (floating.groupId().equals(this.activeResize.groupId())) {
                        this.floatingDragDirty |= floating.resizeFrom(this.activeResize.startX(),
                                this.activeResize.startWidth(), (int) mouseX - this.activeResize.mouseX(),
                                this.activeResize.edge(), this.width, this.height);
                        break;
                    }
                }
            }
            return true;
        }
        if (this.activeFloatingMessageGroupId != null) {
            this.floatingDragDirty |= this.panel.moveFloatingMessageGroup(this.activeFloatingMessageGroupId,
                    (int) mouseX - this.floatingDragOffsetX, (int) mouseY - this.floatingDragOffsetY,
                    this.width, this.height);
            return true;
        }
        if (this.activeFloatingGroupId != null) {
            this.floatingDragDirty |= this.panel.moveFloatingGroup(this.activeFloatingGroupId,
                    (int) mouseX - this.floatingDragOffsetX, (int) mouseY - this.floatingDragOffsetY,
                    this.width, this.height);
            return true;
        }
        if (this.activeFloatingSliderGroupId != null) {
            for (FloatingGroupPanel floating : this.panel.floatingPanels()) {
                if (floating.groupId().equals(this.activeFloatingSliderGroupId)) {
                    ResolvedShortcut shortcut = floating.shortcutAt(this.activeFloatingSliderIndex);
                    if (shortcut != null) {
                        boolean changed = ShortcutControl.applySliderValue(shortcut,
                                floating.sliderRatioAt(this.activeFloatingSliderIndex, (int) mouseX));
                        this.floatingSliderDirty |= changed && FastMasaConfig.MOD_ID.equals(shortcut.configEntry().modId());
                    }
                    return true;
                }
            }
        }
        return false;
    }

    public boolean handleMouseScrolled(double mouseX, double mouseY, double h, double v) {
        for (QuickConfigPanel.FloatingWindow window : this.panel.floatingWindows().reversed()) {
            GroupWindowHitTest.Result hit;
            if (window instanceof QuickConfigPanel.MessageWindow messageWindow) {
                hit = messageWindow.panel().hitTest((int) mouseX, (int) mouseY);
            } else {
                hit = ((QuickConfigPanel.ConfigWindow) window).panel().hitTest((int) mouseX, (int) mouseY);
            }
            if (hit.target() != GroupWindowHitTest.Target.NONE && hit.target() != GroupWindowHitTest.Target.HEADER) {
                if (window instanceof QuickConfigPanel.MessageWindow messageWindow) {
                    messageWindow.panel().scroll(v);
                } else {
                    ((QuickConfigPanel.ConfigWindow) window).panel().scroll(v);
                }
                return true;
            }
        }
        return false;
    }

    public boolean handleMouseReleased(double mouseX, double mouseY, int button) {
        if (this.activeResize != null && !TargetCompat.isPrimaryMouseButton(button)) {
            return true;
        }
        this.activeResize = null;
        this.activeFloatingGroupId = null;
        this.activeFloatingMessageGroupId = null;
        this.activeFloatingSliderGroupId = null;
        this.activeFloatingSliderIndex = -1;
        flushPendingDragPersistence();
        return false;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (this.activeNumericInputGroupId != null) {
            return handleNumericInputKey(event);
        }
        int keyCode = event.key();
        int scanCode = TargetCompat.scanCode(event);
        Minecraft mc = Minecraft.getInstance();
        if (shouldCloseOnHotkey(keyCode)) {
            this.onClose();
            return true;
        }
        if (this.movementKeyPassthrough.shouldPassThrough(keyCode)) {
            setMovementKeyPressed(keyCode, scanCode, true);
            return false;
        }
        if (FastMasaConfigs.Generic.CLOSE_ON_INVENTORY_KEY.getBooleanValue()
                && mc.options.keyInventory.matches(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0))) {
            this.onClose();
            return true;
        }
        if (keyCode == TargetCompat.KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        if (this.activeNumericInputGroupId == null) {
            return super.charTyped(event);
        }
        int codepoint = event.codepoint();
        if (codepoint >= 0 && codepoint <= Character.MAX_VALUE && isNumericInputCharacter((char) codepoint)
                && this.numericInputText.length() < 24) {
            if (this.replaceNumericInputOnType) {
                this.numericInputText = "";
                this.replaceNumericInputOnType = false;
            }
            this.numericInputText += (char) codepoint;
            updateNumericInputDisplay();
        }
        return true;
    }

    @Override
    public void afterKeyboardAction() {
        syncHeldMovementKeys();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private void beginNumericInput(FloatingGroupPanel floating, int itemIndex, ResolvedShortcut shortcut) {
        if (this.activeNumericInputGroupId != null
                && (!this.activeNumericInputGroupId.equals(floating.groupId()) || this.activeNumericInputIndex != itemIndex)) {
            commitNumericInput();
        }
        this.activeNumericInputGroupId = floating.groupId();
        this.activeNumericInputIndex = itemIndex;
        this.numericInputText = ShortcutControl.getValueText(shortcut.configEntry().config());
        this.replaceNumericInputOnType = true;
        floating.beginEditingValue(itemIndex, this.numericInputText);
    }

    private boolean handleNumericInputKey(net.minecraft.client.input.KeyEvent event) {
        int keyCode = event.key();
        if (keyCode == TargetCompat.KEY_RETURN || keyCode == TargetCompat.KEY_KP_ENTER
                || keyCode == TargetCompat.KEY_RETURN2) { // Enter and keypad Enter
            commitNumericInput();
            return true;
        }
        if (keyCode == TargetCompat.KEY_ESCAPE) {
            clearNumericInput();
            return true;
        }
        if (keyCode == TargetCompat.KEY_BACKSPACE || keyCode == TargetCompat.KEY_DELETE) {
            if (this.replaceNumericInputOnType) {
                this.numericInputText = "";
                this.replaceNumericInputOnType = false;
            } else if (!this.numericInputText.isEmpty()) {
                this.numericInputText = this.numericInputText.substring(0, this.numericInputText.length() - 1);
            }
            updateNumericInputDisplay();
        }
        // A focused numeric field owns every key event, including configured numeric hotkeys.
        return true;
    }

    private void commitNumericInput() {
        ResolvedShortcut shortcut = getActiveNumericInputShortcut();
        if (shortcut != null) {
            ShortcutControl.setTypedValue(shortcut, this.numericInputText);
        }
        clearNumericInput();
    }

    private ResolvedShortcut getActiveNumericInputShortcut() {
        if (this.activeNumericInputGroupId == null) {
            return null;
        }
        for (FloatingGroupPanel floating : this.panel.floatingPanels()) {
            if (floating.groupId().equals(this.activeNumericInputGroupId)) {
                return floating.shortcutAt(this.activeNumericInputIndex);
            }
        }
        return null;
    }

    private void updateNumericInputDisplay() {
        if (this.activeNumericInputGroupId == null) {
            return;
        }
        for (FloatingGroupPanel floating : this.panel.floatingPanels()) {
            if (floating.groupId().equals(this.activeNumericInputGroupId)) {
                floating.updateEditingValue(this.numericInputText);
                return;
            }
        }
    }

    private void clearNumericInput() {
        if (this.activeNumericInputGroupId != null) {
            for (FloatingGroupPanel floating : this.panel.floatingPanels()) {
                if (floating.groupId().equals(this.activeNumericInputGroupId)) {
                    floating.clearEditingValue();
                    break;
                }
            }
        }
        this.activeNumericInputGroupId = null;
        this.activeNumericInputIndex = -1;
        this.numericInputText = "";
        this.replaceNumericInputOnType = false;
    }

    private static boolean isNumericInputCharacter(char value) {
        return value >= '0' && value <= '9' || value == '-' || value == '+' || value == '.' || value == ','
                || value == 'e' || value == 'E';
    }

    private void toggleExpanded(String groupId, int itemIndex) {
        ConfigGroupStore.get(groupId).ifPresent(group -> {
            if (isValidToggleItemIndex(itemIndex, group.items().size())) {
                GroupItem item = group.items().get(itemIndex);
                if (ConfigGroupStore.setItemExpanded(group.id(), itemIndex, !item.expanded())) {
                    persistRuntimeGroupState();
                }
            }
        });
    }

    private static void persistRuntimeGroupState() {
        ConfigManager.getInstance().onConfigsChanged(FastMasaConfig.MOD_ID);
    }

    private void flushPendingDragPersistence() {
        // 滑条拖动与窗口拖动共享一次落盘：松开时才通知 ConfigManager 保存。
        if (shouldFlushPendingDrag(this.floatingDragDirty || this.floatingSliderDirty)) {
            persistRuntimeGroupState();
        }
        this.floatingDragDirty = false;
        this.floatingSliderDirty = false;
    }

    static boolean shouldFlushPendingDrag(boolean positionChanged) {
        return positionChanged;
    }

    static boolean shouldOpenSystemConfigRow(GroupWindowHitTest.Target target, boolean systemConfigRow) {
        return target == GroupWindowHitTest.Target.ROW && systemConfigRow;
    }

    static boolean shouldCommitNumericInputBeforeWindowInteraction(boolean messageWindow,
            GroupWindowHitTest.Target target) {
        return messageWindow && target != GroupWindowHitTest.Target.NONE;
    }

    static boolean isValidToggleItemIndex(int itemIndex, int itemCount) {
        return itemIndex >= 0 && itemIndex < itemCount;
    }

    private static MovementKeyPassthrough createMovementPassthrough(Minecraft mc) {
        return new MovementKeyPassthrough(normalizeMovementKeyCodes(List.of(BoundKeyReader.getBoundKeyCode(mc.options.keyUp),
                BoundKeyReader.getBoundKeyCode(mc.options.keyDown), BoundKeyReader.getBoundKeyCode(mc.options.keyLeft),
                BoundKeyReader.getBoundKeyCode(mc.options.keyRight), BoundKeyReader.getBoundKeyCode(mc.options.keyJump),
                BoundKeyReader.getBoundKeyCode(mc.options.keyShift), BoundKeyReader.getBoundKeyCode(mc.options.keySprint))));
    }

    static Set<Integer> normalizeMovementKeyCodes(List<Integer> keyCodes) {
        Set<Integer> normalized = new LinkedHashSet<>();
        for (Integer keyCode : keyCodes) {
            if (keyCode != null) {
                normalized.add(keyCode);
            }
        }
        return Set.copyOf(normalized);
    }

    private void syncHeldMovementKeys() {
        for (KeyMapping movementKey : this.movementKeys) {
            movementKey.setDown(KeybindMulti.isKeyDown(BoundKeyReader.getBoundKeyCode(movementKey)));
        }
    }

    private boolean isOpenHotkeyPhysicallyHeld() {
        return FastMasaInputHandler.getInstance().isOpenHotkeyPhysicallyHeld();
    }

    private boolean shouldCloseOnHotkey(int pressedKeyCode) {
        return !FastMasaConfigs.Generic.RELEASE_TO_CLOSE.getBooleanValue()
                && FastMasaInputHandler.getInstance().isOpenHotkeyPressedAgain(pressedKeyCode);
    }

    private static Set<Integer> getHeldOpenHotkeyCodes() {
        return FastMasaInputHandler.getInstance().getHeldOpenHotkeyCodes();
    }

    private void setMovementKeyPressed(int keyCode, int scanCode, boolean pressed) {
        for (KeyMapping movementKey : this.movementKeys) {
            if (movementKey.matches(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0))) {
                movementKey.setDown(pressed);
            }
        }
    }
}
