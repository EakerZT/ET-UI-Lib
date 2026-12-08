# Overlay、跨屏宿主（JIV 集成）与主题系统

---

## 1. 分层覆盖层（`OverlayStack`）

每个 `UIRoot` 内置独立的 `OverlayStack`，按以下层级从底到顶渲染（命中测试反向）：
1. `BASE`（主 UI 树）
2. `OverlayLayer.SIDE_OVERLAY`（侧边栏）
3. `OverlayLayer.POPOVER`（下拉框、上下文菜单、选择气泡、模态对话框）
4. `OverlayLayer.TOOLTIP`（悬停提示）

### 1.1 打开 Popover 与模态对话框

```java
// 1. 锚定到某个按钮弹出（自动检测屏幕边缘并翻转方向，点击外部或按 ESC 自动关闭）
OverlayEntry entry = uiRoot.openPopover(
    anchorButton,
    PopoverPlacement.BOTTOM, // TOP | BOTTOM | LEFT | RIGHT
    popoverContent
);

// 2. 自定义偏移、背景变暗与关闭回调
uiRoot.openPopover(
    anchorButton::globalRect,
    PopoverPlacement.RIGHT,
    4,
    popoverContent,
    true, // dimBackground
    () -> { /* onDismiss */ }
);

// 3. 居中模态弹窗（拦截所有底层交互，默认变暗背景）
uiRoot.openModal(modalContent, () -> { /* onDismiss */ });

// 4. 非模态可交互固定 Tooltip（如 Shift 固定多物品提示：不遮暗背景、抑制底层普通 Tooltip、支持内部子元素二级 Tooltip）
uiRoot.openPinnedTooltip(anchorSlot, PopoverPlacement.RIGHT, pinnedContent, () -> { /* onDismiss */ });
uiRoot.closePinnedTooltips();

// 5. 关闭 Popover
uiRoot.closeTopPopover();
uiRoot.closePopovers();
```

更常用的是直接使用高层封装：`ETUI.dialog(title, content).openIn(uiRoot)` 与 `ETUI.choicePopover(...).openAnchored(uiRoot, anchor, placement)`。

---

## 2. 全局跨屏 Overlay 宿主（`ETClientOverlayManager`，零 Mixin）

`ETClientOverlayManager` 允许外部模组（例如配方查看器 JIV、全局书签栏、HUD 工具栏）以**零 Mixin**方式向**任意 Minecraft `Screen`**（原版工作台/箱子/背包、第三方模组界面、ET 界面）挂载一套独立的 `UIRoot`。

### 2.1 注册全局 Overlay

```java
// 在客户端初始化时注册（返回 Runnable 用于反注册）
Runnable unregister = ETClientOverlayManager.INSTANCE.registerOverlay(ctx -> {
    // 仅在容器界面显示侧边栏
    if (!(ctx.hostScreen() instanceof AbstractContainerScreen<?>)) {
        return null;
    }

    // 1. 动态查询宿主界面占用区域（自动兼容所有 IETUIScreen 与原版 AbstractContainerScreen）
    Supplier<List<Rect>> exclusions = ctx::hostOccupiedRects;

    // 2. 构建避让宿主界面的侧边网格
    PagedGrid<ItemStack> grid = ETUI.pagedGrid(allItems, (idx, stack) -> buildItemCell(stack, ctx))
        .cellSize(18, 18)
        .exclusionRects(exclusions);

    // 3. 在 overlayRoot 上注册全局快捷键（如 R 查配方 / U 查用途）
    // 注意：overlayRoot 在 createOverlay 返回后绑定，可通过 bindLifecycle 在挂载时注册
    grid.bindLifecycle(() -> ctx.overlayRoot().addGlobalKeyListener(key -> {
        if (key.keyCode() == GLFW.GLFW_KEY_R) {
            Object hovered = ctx.hoveredHostResource(); // 优先查 ET IResourceHoverable，回退原版 hoveredSlot
            if (hovered != null) {
                openRecipeFor(hovered);
                return true;
            }
        }
        return false;
    }));

    return ETUI.absolute(abs -> abs.putPinned(grid, null, 8, 8, 8));
});
```

### 2.2 拖拽协议（`DragSession` + `IGhostDropTarget` + `IResourceHoverable`）

`ETClientOverlayManager` 会自动将 `ctx::hostGhostDropTargets` 注入给 `overlayRoot.setExternalDropTargetsSupplier(...)`，从而原生支持**跨 `UIRoot` 拖拽原料到幽灵槽位**：

```java
// 在列表单元格的 onMouseDown 中启动 4px 阈值延迟拖拽（避免干扰普通左键点击查配方）
cell.onEvent(...) // 或在自定义控件中：
uiRoot.startPendingDrag(mouseX, mouseY, () ->
    DragSession.of(ingredient, (canvas, r) -> canvas.drawItem(ingredient, r.x(), r.y(), null))
);
```

当鼠标移动超过 `4px` 后，`UIRoot` 自动进入拖拽态：
- 自动高亮所有 `canAcceptDrop(payload) == true` 的 `IGhostDropTarget`（包括宿主容器界面中的 `GhostItemSlot` / `GhostFluidSlot`）。
- 在鼠标位置渲染 `preview` 图标。
- 松开鼠标时命中目标自动调用 `target.acceptDrop(payload)`；按 `ESC` 或拖到空白处触发取消。

### 2.3 统一宿主接口（`IETUIScreen`）与静态查询 API

- **`IETUIScreen`**（`xyz.eaker.etlib.api.ui.IETUIScreen`）：仅定义 `UIRoot uiRoot()`。`ETContainerScreen`（含 `ETDynamicScreen`）与 `ETScreen` 已默认实现该接口；不继承 `ETScreen` 但内部持有 `UIRoot` 的混合自定义界面（例如 JIV 的 `RecipesGui`）只需 `implements IETUIScreen`，即可被避让区与交互查询统一识别。
- **`UIRoot.occupiedRects()` 收集范围**：自动收集主界面树中所有可见且标记了 `occupiesScreenSpace(true)` 的节点，以及 `OverlayLayer.SIDE_OVERLAY` 与 `OverlayLayer.POPOVER` 中所有可见覆盖层矩形。
- **静态查询方法**（无需持有 `OverlayContext`，适合像 JIV `ScreenHelper` 这类外部事件体系直接按 `Screen` 查询）：

```java
// 自动优先识别 IETUIScreen，否则回退至 AbstractContainerScreen
List<Rect> exclusions = ETClientOverlayManager.hostOccupiedRects(screen);
Object hovered = ETClientOverlayManager.hoveredHostResource(screen);
List<IGhostDropTarget> dropTargets = ETClientOverlayManager.hostGhostDropTargets(screen);
```

---

## 3. 主题与渲染系统

### 3.1 内置主题与全局切换

`xyz.eaker.etlib.ui.render.UITheme` 内置三套主题：
- `UITheme.VANILLA`（原版灰白 3D 倒角风格）
- `UITheme.DARK`（现代暗灰风格，基于 `VANILLA` 贴图乘法染色派生）
- `UITheme.ENDLESS_TECH`（深海蓝 + 青绿工业风格）

```java
// 全局切换主题（响应式 State<UITheme>）
UITheme.setGlobal(UITheme.ENDLESS_TECH);

// 或为单个界面覆盖主题
uiRoot.setTheme(UITheme.DARK);
```

### 3.2 代码派生自定义主题（`UITheme.Builder`）

```java
// 1. 基于内置主题派生 + 调整几何参数与贴图路径前缀
UITheme custom = UITheme.builder("mymod:amber", "Amber")
    .parent(UITheme.DARK)
    .tintPanelGroup(0xFF6B4C2A) // 一次性染色 panel / title_ear / tab_active / left_ear / scroll_ear 及接缝内角
    .tint(ThemeSlot.PROGRESS_FILL, 0xFFFFAA00)
    .panelMetrics(3, 4, 4)      // panelOverlap, innerCornerSize (0 可关闭内角补丁), earPadding
    .textShadows(false, true)   // panelTextShadow, buttonTextShadow
    .slotHighlightOutset(4)
    .scrollbarMetrics(1, 12, 15) // trackPadding, thumbWidth, thumbHeight
    .inputPadding(4)
    .fluidAmountDisplay(false, true) // fluidShowUnit (默认 false), fluidFormatAmount (默认 true)
    .nineSlice("mymod:custom_tank", "mymod:textures/gui/tank.png", 32, 32, 4)
    .buildAndRegister();

// 2. 使用单张贴图集（AtlasScope）集中声明多个控件切片
UITheme flat = UITheme.builder("mymod:flat", "Flat")
    .parent(UITheme.DARK)
    .panelMetrics(1, 0, 2)
    .atlas("mymod:textures/gui/flat_atlas.png", 128, 128, a -> a
        .nineSlice(ThemeSlot.PANEL, 0, 0, 16, 16, 2)
        .nineSlice(ThemeSlot.LEFT_EAR, 16, 0, 16, 16, 2, 2, 0, 2)
        .uv(ThemeSlot.SCROLLBAR_THUMB, 32, 0, 6, 20)
    )
    .buildAndRegister();

// 3. 一键重定向父主题全部非 Sprite 贴图路径（换皮快捷方式）
// .rebindTextures("etlib:textures/gui/theme/", "mymod:textures/gui/my_theme/")
// .rebindAtlas("mymod:textures/gui/flat_atlas_v2.png")
```

### 3.3 资源包 JSON 主题（支持 `F3+T` 热重载）

`ETThemeManager` 会自动扫描所有资源包中的 `assets/<namespace>/et_themes/<id>.json`（`etlib` 命名空间下的文件 ID 为 `<id>`，其他命名空间为 `<namespace>:<id>`）：

```json
{
  "name": "Cyber Amber",
  "parent": "dark",
  "atlas": "mymod:textures/gui/amber_atlas.png",
  "atlasSize": [256, 256],
  "panelTint": "#FF5A4028",
  "metrics": {
    "panelOverlap": 3,
    "innerCornerSize": 4,
    "earPadding": 4,
    "panelTextShadow": false,
    "buttonTextShadow": true,
    "slotHighlightOutset": 4,
    "scrollbarTrackPadding": 1,
    "scrollbarThumbWidth": 12,
    "scrollbarThumbHeight": 15,
    "inputPadding": 4,
    "inactiveTabInset": 0,
    "fluidShowUnit": false,
    "fluidFormatAmount": true
  },
  "tints": {
    "slot": "#FF3D2B1A",
    "progress_fill": "#FFFFB000",
    "button_hover": "#FF8C6239"
  },
  "textures": {
    "panel": {
      "u": 0,
      "v": 0,
      "uW": 16,
      "vH": 16,
      "border": 4
    },
    "slot_highlight_front": {
      "sprite": "minecraft:container/slot_highlight_front"
    }
  },
  "colors": {
    "textPrimary": "#FFFFF0D0",
    "textSecondary": "#FFC4A882",
    "inputFocusBorder": "#FFFFB000"
  }
}
```

- **颜色格式**：支持 `#RRGGBB`、`#AARRGGBB`、`0xAARRGGBB`。
- **顶层图集与重定向**：可配置 `"atlas"` + `"atlasSize": [w, h]`（或 `"atlasW"`/`"atlasH"`），使 `"textures"` 中省略 `"id"` 的切片自动继承该图集；也支持 `"rebindAtlas"` 与 `"rebindTextures": { "from": "...", "to": "..." }`。
- **`textures` 支持**：
  - 原版/模组 Sprite：`{ "sprite": "namespace:path" }`
  - 九宫格贴图：`id`（若配置了顶层 `atlas` 可省略）+ `w`/`h`（或 `texW`/`texH`）+ 可选 `u`/`v`/`uW`/`vH` + `border`（或 `borderLeft`/`borderTop`/`borderRight`/`borderBottom`）+ 可选 `tiled`
  - 设为 `null` 可清除父主题的贴图，回退到程序化 3D 倒角绘制。
- **内置 `ThemeSlot` 常用键名**：
  `panel`、`title_ear`、`tab_active`、`tab_inactive`、`left_tab_active`、`left_tab_inactive`、`left_ear`、`scroll_ear`、`inner_corner_tl/tr/bl/br`、`slot`、`slot_highlight_back/front`、`button`、`button_hover`、`button_disabled`、`icon_button`（及 `_hover` / `_selected` / `_selected_hover` / `_disabled`）、`input`、`input_focus`、`scrollbar_track`、`scrollbar_thumb`、`scrollbar_thumb_disabled`、`progress_track`、`progress_fill`、`slider_track`、`slider_track_hover`、`slider_handle`、`slider_handle_hover`、`checkbox`（及 `_hover` / `_checked` / `_checked_hover`）、`tooltip`。
- **`colors` 可配置键名**：
  `panelBg`、`panelLight`、`panelDark`、`panelBorder`、`tabInactiveBg`、`slotBg`、`slotDark`、`slotLight`、`buttonBg`、`buttonHoverBg`、`buttonSelectedBg`、`buttonDisabledBg`、`buttonText`、`buttonDisabledText`、`textPrimary`、`textSecondary`、`inputBg`、`inputBorder`、`inputFocusBorder`、`inputText`、`inputPlaceholder`、`progressTrack`、`progressFill`、`popoverBackdrop`、`modalBackdrop`、`tooltipBg`、`tooltipBorder`、`tooltipText`、`tooltipSubText`。

### 3.4 自定义绘制（`IDrawable` & `IUICanvas`）

```java
// 快捷 IDrawable
IDrawable.solid(0x88000000);
IDrawable.standardPanel();
IDrawable.slot();
IDrawable.bordered(0xFF1E1E1E, 0xFF39C5BB);
IDrawable.themed(ThemeSlot.ICON_BUTTON);
IDrawable.texture(TextureSpec.full("mymod:textures/gui/icon.png", 16, 16));

// 自定义绘制 lambda
IDrawable customIcon = (canvas, r) -> {
    canvas.drawItem(itemStack, r.x(), r.y(), null);
};
```

`IUICanvas` 提供 `fillRect`、`fillGradient`、`drawBorder`、`drawTexture`、`drawTextureRegion`、`drawThemed`、`drawStandardPanel`、`drawSlotBackground`、`drawText`、`drawRichText`、`drawItem`、`drawFluid`、`pushScissor`/`popScissor`、`pushTranslate`/`popTranslate`、`pushScale`/`popScale` 等与平台解耦的绘制原语（在 MC 26.1 中由 `GuiGraphicsCanvas` 桥接至 `GuiGraphicsExtractor`）。
