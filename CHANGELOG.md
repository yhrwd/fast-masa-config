# Changelog / 更新日志

## 5.5.1 — 2026-12-18

Minecraft 26.1.2 / 26.2 / 26.3

- Press `Left Alt + F` to open the panel. The previous `Right Shift` default migrates automatically. Custom shortcuts are preserved.
- Floating panels use less space, and switches on the settings screen now sit directly on the row.

- 默认按 `左 Alt + F` 打开快捷面板。旧版默认右 Shift 会自动迁移，自定义快捷键会保留。
- 缩小浮窗行高和滑条间距，去掉配置页开关外层的底色。

## 5.5.0 — 2026-12-18

Minecraft 26.1.2 / 26.2 / 26.3

- Search and group MaLiLib settings in the new sidebar. Use compact sliders and switches with optional animations.
- Preview quick messages with live coordinates and a character count.
- Fix missed settings during scans and improve reliability when saving groups.

- 新增分组侧栏和搜索高亮，浮窗开关与滑条更紧凑，动画可关闭。
- 快捷消息支持实时预览坐标和字数提示。
- 修复部分配置漏扫和分组保存问题。

## 5.4.0 — 2026-10-31

Available for Minecraft 26.1.2, 26.2, and 26.3.

### English

- Resize floating configuration and quick-message windows by dragging either the left or right edge. The opposite edge stays fixed, and each group remembers its own width after closing the panel or restarting the game.
- Show a horizontal resize cursor and highlight the active edge when hovering or dragging. Widths stay within the screen and cannot shrink below the minimum usable size.
- Wider windows give long option names more room, making English configurations easier to find at a glance. Thanks to PINPAL for [the suggestion and mock-up (#2)](https://github.com/yhrwd/fast-masa-config/issues/2).
- Update the mod icon and change the default floating-menu accent to `#488796`.
- Existing layouts and saved colors are preserved. Reset the floating-menu theme color to use the new default.

### 中文

- 配置分组和快捷消息浮窗均支持拖动左、右边缘调整宽度；另一侧保持固定，每个分组独立记忆宽度，关闭面板或重启游戏后仍保留。
- 悬停或拖动边缘时显示横向双箭头光标并高亮边缘；调整宽度时限制屏幕边界和最小可用宽度。
- 拉宽窗口后，较长的配置名称有更多显示空间，英文配置更容易快速查找。感谢 PINPAL 提供[建议和交互示意图（#2）](https://github.com/yhrwd/fast-masa-config/issues/2)。
- 更新模组图标，默认悬浮菜单主题色改为 `#488796`。
- 兼容已有布局并保留已保存的颜色；需要使用新默认配色时，点击悬浮菜单主题色的“重置”。
