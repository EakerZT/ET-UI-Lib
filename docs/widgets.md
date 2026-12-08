# 控件库与 `ETUI` 静态 DSL 手册

所有控件均位于 `xyz.eaker.etlib.ui.widget`，推荐通过 `ETUI.*` 静态工厂构建。

---

## 1. 窗口框架与动态 Tab

### 1.1 `WindowFrame`（`ETUI.window(frame -> ...)`）
居中 Minecraft 主面板 + 四周无缝融合挂件。**居中坐标严格只按 `mainPanel` 计算**，因此右侧滚动条或左侧耳廓显隐时主面板**绝不左右抖动**。

| 方法 | 说明 |
| :--- | :--- |
| `.body(UIElement content)` | 设置主面板内容（主面板自动套用 `ThemeSlot.PANEL` 样式并标记 `occupiesScreenSpace(true)`） |
| `.titleTab(String title)` / `.titleTab(String, Integer textColor)` | 左上标题耳廓（自动与主面板顶边无缝融合） |
| `.richTitleTab(Object component)` / `.richTitleTab(Object, Integer)` | 富文本左上标题耳廓 |
| `.topRightTabs(DynamicTabController)` | 顶部动态 Tab 栏（3 层 `zIndex` 实现选中 Tab 与主面板无缝融合） |
| `.leftTabs(DynamicTabController)` | 左侧竖排动态 Tab 栏 |
| `.tabSize(w, h)` / `.tabGap(gap)` / `.tabIconSize(w, h)` / `.tabAlign(Align)` / `.tabOffsetX(int)` | 调整顶部 Tab 尺寸、对齐与水平偏移（默认 `22x22`, `gap=2`, `Align.END`, `offsetX=0`） |
| `.leftTabSize(w, h)` / `.leftTabGap(gap)` / `.leftTabOffsetY(y)` / `.leftTabIconSize(w, h)` | 调整左侧 Tab 尺寸与偏移 |
| `.leftAttachment(UIElement, offsetY, gapFromPanel)` | 左侧悬浮工具栏（与主面板保持指定像素间距） |
| `.addLeftEar(UIElement, offsetY)` / `.addLeftEarBottom(UIElement, bottomOffset)` / `.clearLeftEars()` | 左侧无缝融合耳廓（支持添加多个，配合 `ETUI.leftEar(content)`） |
| `.rightAttachment(UIElement, offsetY)` | 右侧无缝融合耳廓（常配合 `ETUI.scrollBarEar(scrollView, h)` + `.visibleWhen(scrollView::canScroll)`） |
| `.topAttachment(UIElement, offsetX)` / `.topAttachment(UIElement, offsetX, offsetY)` | 顶部附加组件 |
| `.panelOffsetY(int offsetY)` | 垂直微调主面板居中偏移 |
| `.mainPanel()` / `.mainPanelRect()` | 访问主面板节点或其全局矩形 |

### 1.2 动态 Tab（`DynamicTabController` / `TabEntry` / `TabContent`）
基于稳定字符串 ID 驱动，运行时动态增删 Tab 不会导致选中项错位；删除当前激活 Tab 时自动回退至相邻 Tab。

```java
DynamicTabController tabs = new DynamicTabController(
    new TabEntry("main", "主控", IDrawable.themed(ThemeSlot.ICON_BUTTON), () -> buildMainTab()),
    TabEntry.ofRich("energy", Component.literal("能源仓"), energyIcon, () -> buildEnergyTab())
);

// 运行时动态增删/切换：
tabs.addTab(new TabEntry("hatch_1", "输入总线", hatchIcon, this::buildHatchTab));
tabs.removeTab("hatch_1");
tabs.select("energy");
tabs.setTabs(newTabList);

// 挂载到 WindowFrame：
ETUI.window(frame -> {
    frame.titleTab("多方块控制器");
    frame.topRightTabs(tabs);
    frame.body(ETUI.tabContent(tabs));
});
```

---

## 2. 基础展示与交互控件

| 控件 | DSL 工厂 | 关键配置方法 |
| :--- | :--- | :--- |
| **`Label`** | `ETUI.label(String)`<br>`ETUI.label(Supplier<String>)`<br>`ETUI.richLabel(Object)`<br>`ETUI.richLabel(Supplier<?>)` | `.text(...)` / `.richText(...)`<br>`.wrap(boolean)` / `.lineGap(int)` / `.textAlign(Align)`<br>`.color(int argb)` / `.color(IntSupplier)`<br>`.shadow(boolean)` |
| **`Button`** | `ETUI.button(String)`<br>`ETUI.richButton(Object)`<br>`ETUI.richButton(Supplier<?>)` | 纯文字按钮（3 态主题贴图，与 `IconButton` 完全独立）<br>`.text(...)` / `.richText(...)` / `.textShadow(boolean)`<br>`.onlyWhen(BooleanSupplier)` / `.playSoundOnClick(boolean)`<br>`.onClick(Consumer<IUIEvent.MouseClick>)` |
| **`IconButton`** | `ETUI.iconButton()`<br>`ETUI.iconButton(IDrawable)`<br>`ETUI.iconButton(Supplier<IDrawable>)` | 独立图标按钮（直接继承 `UIElement`，18×18，5 态主题贴图）<br>`.icon(IDrawable)` / `.icon(Supplier<IDrawable>)`（动态图标）<br>`.center()`（居中图标，优先级高于 `.iconPadding(int)`）<br>`.iconSize(w, h)` / `.hoverOverlay(IDrawable)` / `.selectedWhen(...)` / `.selectionMode(boolean)` |
| **`TextField`** | `ETUI.textField(State<String>)` | `.maxLength(int)` / `.placeholder(String)` / `.richPlaceholder(Object)`<br>`.numericOnly()` / `.validator(Predicate<String>)`<br>`.clearOnRightClick(boolean)`<br>`.borderColor(Integer)` / `.selectionColor(int)`<br>`.onSubmit(Consumer<String>)` / `.onBlur(Consumer<String>)` / `.submitOnBlur(boolean)` / `.onCancel(Runnable)` |
| **`NumberField`** | `ETUI.intField(SyncValue<Integer> \| getter, setter)`<br>`ETUI.longField(SyncValue<Long> \| getter, setter)` | `.range(min, max)` / `.step(long)` / `.wheelStep(boolean)` / `.invalidBorderColor(int)`<br>编辑中保留草稿不被周期同步覆盖；Enter / 失焦校验夹紧提交；Esc / 非法输入回读服务端值；支持上下键与滚轮步进 |
| **`InlineEditableLabel`** | `ETUI.inlineEditableLabel(State<String>)` | 双击或触发 `beginEdit()` 切换为内联输入框 + 确认/取消按钮<br>`.inputWidth(int)` / `.maxLength(int)` / `.validator(...)` / `.onCommit(Consumer<String>)` |
| **`ProgressBar`** | `ETUI.progressBar(State<Float>)`<br>`ETUI.progressBar(Supplier<Float>)`<br>`ETUI.progressBar(progress, bgTex, fgTex)` | **贴图加工条**（绑定 `[0.0, 1.0]` 归一化进度）<br>`.backgroundTexture(TextureSpec)` / `.foregroundTexture(TextureSpec)` / `.textures(bg, fg)`<br>`.direction(LEFT_TO_RIGHT \| RIGHT_TO_LEFT \| BOTTOM_TO_TOP \| TOP_TO_BOTTOM \| RADIAL_CW \| RADIAL_CCW)`<br>`.startAngle(float deg)`（扇形起始角，默认 `0` = 12 点钟）<br>`.backgroundTint(int)` / `.foregroundTint(int)` |
| **`SolidProgressBar`** | `ETUI.solidProgressBar(State<Float>)`<br>`ETUI.solidProgressBar(Supplier<Float>)` | **纯色 / 主题矩形进度条**（适合电量条、通用条形进度）<br>`.direction(LEFT_TO_RIGHT \| RIGHT_TO_LEFT \| BOTTOM_TO_TOP \| TOP_TO_BOTTOM)`<br>`.colors(track, fill)` / `.borderColor(int)` / `.fillDrawable(IDrawable)` |
| **`ScrollBar`** | `ETUI.scrollBar(State<Float>)`<br>`ETUI.scrollBar(ScrollView)`<br>`ETUI.scrollBar(VirtualScrollList<?>)` | `.thumbHeight(int)`<br>耳廓快捷封装：`ETUI.scrollBarEar(...)`（挂左侧自动开口向右、挂右侧自动开口向左）与显式 `ETUI.leftScrollBarEar(...)` |
| **`CustomCanvas`** | `ETUI.canvas(IDrawable)`<br>`ETUI.canvas(w, h, IDrawable)`<br>`ETUI.canvas(w, h, IRenderer)` | 完整事件系统的自绘画布（适合 3D 多方块查看器、实体预览、自定义配方动画等）<br>`.painter(IDrawable)` / `.renderer((canvas, rect, mx, my, hovered) -> ...)` / `.measurer(...)` / `.clipToBounds(boolean)`<br>`.onMouseDown` / `.onMouseUp` / `.onAnyEvent`（及 `UIElement` 全部点击/拖拽/滚轮/键盘/tick 回调） |

---

## 3. 表单与配置控件

| 控件 | DSL 工厂 | 关键配置方法 |
| :--- | :--- | :--- |
| **`Checkbox`** | `ETUI.checkbox(State<Boolean>)`<br>`ETUI.checkbox(State<Boolean>, String label)` | `.label(String)` / `.richLabel(...)`<br>`.boxSize(int)` / `.labelGap(int)` / `.textColor(int)`<br>`.onChange(Consumer<Boolean>)` |
| **`Slider`** | `ETUI.slider(State<Float>, min, max [, step])`<br>`ETUI.intSlider(State<Integer>, min, max [, step])` | `.step(float)` / `.thumbWidth(int)` / `.wheelEnabled(boolean)`<br>`.format(Function<Float, ?>)` / `.formatInt(Function<Integer, ?>)`<br>`.onChange(Consumer<Float>)` |
| **`RangeSlider`** | `ETUI.rangeSlider(lowState, highState, min, max, step)`<br>`ETUI.intRangeSlider(lowState, highState, min, max, step)` | 双滑块区间选择器<br>`.thumbWidth(int)` / `.rangeFillColor(int)`<br>`.format(BiFunction<Float, Float, ?>)` / `.formatInt(...)`<br>`.onChange(BiConsumer<Float, Float>)` |
| **`Dropdown<T>`** | `ETUI.dropdown(State<T>, List<T>)`<br>`ETUI.dropdown(State<T>, Supplier<List<T>>)` | 基于 `OverlayStack` 弹出列表（自动边缘翻转）<br>`.labelFormatter(Function<T, ?>)`<br>`.itemHeight(int)` / `.maxPopupHeight(int)` / `.dimBackground(boolean)`<br>`.onSelect(Consumer<T>)` |
| **`ColorPicker`** | `ETUI.colorPicker(State<Integer>)` | HSV 色板 + 色相条 + 可选 Alpha + Hex 输入<br>`.withAlpha(boolean)` / `.showHexLabel(boolean)` / `.onChange(Consumer<Integer>)` |

---

## 4. 容器、列表与弹出控件

| 控件 | DSL 工厂 | 说明与关键方法 |
| :--- | :--- | :--- |
| **`DisplayPanel`** | `ETUI.displayPanel()`<br>`ETUI.displayPanel(boolean scrollable)` | 多行信息展示板（机器状态/日志等）；`.addLine(UIElement)` / `.clearLines()` / `.scrollView()` |
| **`CollapsiblePanel`** | `ETUI.collapsiblePanel(title, icon, body)`<br>`ETUI.richCollapsiblePanel(richTitle, icon, body)` | 可折叠抽屉面板；支持外部 `State<Boolean> expandedState`，`.toggle()` / `.setExpanded(boolean)` |
| **`Dialog`** | `ETUI.dialog(title, content)`<br>`ETUI.richDialog(richTitle, content)` | 居中模态对话框；`dialog.openIn(uiRoot)` / `dialog.openIn(uiRoot, onDismiss)` / `dialog.close()` |
| **`ChoicePopover<T>`** | `ETUI.choicePopover(options, cols, cellW, cellH, currentSupplier, onSelect)` | 网格图标/文字选择气泡；构造选项用 `ChoicePopover.Option.ofIcon(...)` / `ofRichIcon(...)` / `ofText(...)` / `ofRichText(...)`；打开用 `popover.openAnchored(uiRoot, anchor, placement)` |
| **`VirtualScrollList<T>`** | `ETUI.virtualScrollList(ObservableList<T>, (idx, item) -> UIElement)` | **虚拟化滚动列表**：仅挂载可视窗口内的行，支持上万条数据流畅滚动。<br>`.columns(int)` / `.rowHeight(int)` / `.gap(colGap, rowGap)` / `.scrollStep(int)` |
| **`PagedGrid<T>`** | `ETUI.pagedGrid(ObservableList<T> \| Supplier<List<T>>, (idx, item) -> UIElement)` | **分页网格**（专为 JIV 物品栏/书签栏设计）：支持动态避让矩形 `.exclusionRects(Supplier<List<Rect>>)`、滚轮翻页 `.wheelPaging(boolean)`、首尾循环 `.wrapPages(boolean)`、`nextPage()` / `prevPage()` / `currentPageState()` / `totalPagesState()` |

---

## 5. 资源槽位控件（均继承 `AbstractSlotWidget`）

所有槽位默认 `18x18`，自动实现 `IResourceHoverable`（悬停时可被配方查看器读取当前物品/流体），并共享统一的 5 层装饰能力：
- `.backgroundThemeSlot(String slotKey)` / `.showBackground(boolean)`：自定义槽位背景主题槽，或关闭槽位自身背景（便于嵌套在大输出槽等自定义外框背景图中）
- `.hintIcon(IDrawable)` / `.hintOverlay(IDrawable, HintMode.WHEN_EMPTY | ALWAYS)`：底纹提示图标（如电池/模具/液滴图标）
- `.foregroundOverlay(IDrawable)` / `.foregroundOverlay(Supplier<IDrawable>)`：前景角标（如锁定/禁用红叉）
- `.highlightOnHover(boolean)` / `.vanillaDualHighlight(boolean)` / `.hoverHighlightColor(int)`

| 槽位控件 | DSL 工厂 | 用途与关键方法 |
| :--- | :--- | :--- |
| **`SlotWidget`** | `ETUI.slot(String key)`<br>`ETUI.slot(String key, String group)`<br>`ETUI.slot(int index)` | 绑定原版 `ETSlot` 真实容器槽位。**推荐用 `slotKey` 绑定**；`ETContainerScreen` 会在布局后自动同步 `ETSlot` 坐标与可见性。 |
| **`PlayerInventoryWidget`** | `ETUI.playerInventory()` | 一键生成标准 `3x9` 背包 + `4px` 间距 + `1x9` 快捷栏，自动绑定 `player_inv_0..26` 与 `player_hotbar_0..8`。 |
| **`FluidSlotWidget<F>`** | `ETUI.fluidSlot(fluidSup, amountSup, capacitySup)` | 流体储罐槽位；`.fluidRenderer(Function<F, IDrawable>)`、`.fillBarMode(boolean)`、`.showAmountText(boolean)`、`.showUnit(boolean)`（未设置时继承主题 `fluidShowUnit`，默认 `false`）、`.formatAmount(boolean)`（未设置时继承主题 `fluidFormatAmount`，默认 `true`）、`.onInteract(...)`；内置 `FluidSlotWidget.formatFluidAmount(long mB [, boolean showUnit, boolean formatAmount])`（统一以 `mB` 为基准：`1`/`1K`/`1M`/`1G` 或 `1mB`/`1KmB`/`1MmB`/`1GmB`）。 |
| **`GhostItemSlot<I>`** | `ETUI.ghostItemSlot(sampleSup, onSetSample)` | 幽灵物品过滤槽（实现 `IGhostDropTarget`）；支持左键置入/右键清空/滚轮调量/从 JIV 拖拽投放。<br>`.carriedItemSupplier(...)` / `.itemRenderer(...)` / `.acceptFilter(...)` / `.dropConverter(...)` / `.onWheelAdjust(...)` |
| **`GhostFluidSlot<F>`** | `ETUI.ghostFluidSlot(fluidSup, onSetFluid)` | 幽灵流体过滤槽（实现 `IGhostDropTarget`）；支持从手持流体容器提取流体。<br>`.carriedStackSupplier(...)` / `.fluidExtractor(...)` / `.acceptFilter(...)` / `.fluidRenderer(...)` |
| **`VirtualStorageSlot<K>`** | `ETUI.virtualStorageSlot(keySup, countSup)` | 大数量虚拟存储槽（如 AE/ME 终端格子）；`.iconRenderer(...)` / `.fluidUnit(boolean)` / `.onInteract(...)` / `VirtualStorageSlot.formatCompactCount(long)`。 |
