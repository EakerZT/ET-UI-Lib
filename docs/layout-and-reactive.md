# 布局系统与响应式运行时

`etlib` 采用零外部依赖的单趟 `measure(Constraints) -> layout(x, y)` 约束协议（类似 Compose / Flutter），搭配细粒度 Signal / Computed / Effect 响应式系统。

---

## 1. `UIElement` 通用 API

所有布局容器与控件均继承自 `xyz.eaker.etlib.ui.core.UIElement`，支持流畅链式配置：

### 1.1 尺寸与盒模型
| 方法 | 说明 |
| :--- | :--- |
| `.id(String id)` | 设置节点 ID，可通过 `findById(String)` 查找 |
| `.width(int w)` / `.height(int h)` / `.size(int w, int h)` | 设置固定宽/高 |
| `.minSize(int w, int h)` | 设置最小尺寸 |
| `.padding(int all)` / `.padding(Insets)` | 内边距（`Insets.all(n)`、`Insets.symmetric(h, v)`、`new Insets(l, t, r, b)`） |
| `.margin(int all)` / `.margin(Insets)` / `.marginTop(int)` / `.marginLeft(int)` | 外边距 |
| `.weight(float weight)` | 在 `Row` / `Column` 主轴中按权重分配剩余空间 |
| `.alignSelf(Align align)` | 覆盖父容器交叉轴对齐方式（`START` / `CENTER` / `END` / `STRETCH`） |
| `.zIndex(int z)` | 同级子节点绘制与命中排序权重（默认 `0`） |

### 1.2 可见性、禁用、裁剪与屏幕占用
| 方法 | 说明 |
| :--- | :--- |
| `.visible(boolean)` | 静态控制显隐（隐藏节点不参与布局与命中） |
| `.visibleWhen(BooleanSupplier)` | **响应式条件显隐**：挂载后自动追踪内部读取的 `State`/`Computed`，值变化时自动 `markLayoutDirty()` |
| `.enabled(boolean)` / `.enabledWhen(BooleanSupplier)` | 控制交互可用状态；`isEffectivelyEnabled()` 会向上检查所有祖先 |
| `.clipChildren(boolean)` | 开启后渲染自动 `pushScissor`，超出裁剪区的子元素不触发命中测试 |
| `.hitTestable(boolean)` | 设为 `false` 时自身不拦截点击（子节点仍可命中），常用于透明容器 |
| `.focusable(boolean)` | 是否允许获得键盘焦点 |
| `.occupiesScreenSpace(boolean)` | 标记该元素是否计入 `UIRoot.occupiedRects()`（供 JIV 等侧边栏避让） |

### 1.3 外观、光标与 Tooltip
| 方法 | 说明 |
| :--- | :--- |
| `.background(IDrawable)` | 背景绘制器（见 `IDrawable.solid` / `standardPanel` / `slot` / `texture` / `themed` / `bordered`） |
| `.tint(int argb)` | ARGB 乘法染色（可被子树通过 `effectiveTint()` 继承） |
| `.cursor(UICursor)` | 悬停光标样式 |
| `.tooltip(String)` / `.tooltip(String...)` / `.tooltip(Supplier<List<String>>)` | 纯文本悬停提示 |
| `.richTooltip(Supplier<List<?>>)` | 富文本提示（支持 MC `Component` / `FormattedCharSequence`） |
| `.tooltipImage(Supplier<Object>)` / `.tooltipItemContext(Supplier<Object>)` | 附带 MC `TooltipComponent` 图像或 `ItemStack` 上下文 |

### 1.4 事件回调与生命周期
| 方法 | 说明 |
| :--- | :--- |
| `.onClick(Consumer<IUIEvent.MouseClick>)` | 点击事件（按下并释放在同一元素） |
| `.onDrag(Consumer<IUIEvent.MouseDrag>)` | 拖拽事件 |
| `.onScroll(Consumer<IUIEvent.MouseScroll>)` | 滚轮事件 |
| `.onKeyDown(Consumer<IUIEvent.KeyDown>)` / `.onKeyUp(...)` / `.onCharTyped(...)` | 键盘事件 |
| `.onTick(Runnable)` | 每游戏 tick 回调（由 `UIRoot.tick()` 驱动） |
| `.bindEffect(Runnable effectBody)` | 注册与节点挂载周期绑定的响应式副作用（卸载时自动 `dispose()`） |
| `.bindLifecycle(Supplier<Runnable> bindingFactory)` | 挂载时调用工厂获取清理回调，卸载时自动执行清理（防止订阅泄漏） |

> **事件冒泡**：`IUIEvent` 默认从命中目标向父节点冒泡，调用 `event.consume()` 停止传播。

---

## 2. 布局容器（`xyz.eaker.etlib.ui.layout`）

均可通过 `ETUI.*` 静态工厂创建：

| 容器 | DSL 入口 | 核心配置方法 | 行为说明 |
| :--- | :--- | :--- | :--- |
| **`Row`** | `ETUI.row(children...)`<br>`ETUI.row(cfg, children...)` | `.gap(int)`<br>`.alignCross(Align)` | 水平排列；支持子元素 `.weight(f)` 弹性伸缩与 `.alignSelf(Align)` |
| **`Column`** | `ETUI.column(children...)`<br>`ETUI.column(cfg, children...)` | `.gap(int)`<br>`.alignCross(Align)` | 垂直排列；支持子元素 `.weight(f)` 与 `.alignSelf(Align)` |
| **`Grid`** | `ETUI.grid(cfg, children...)` | `.columns(int)`<br>`.cellSize(w, h)`<br>`.gap(gapX, gapY)` | 固定列数与单元格尺寸的网格布局（如 `9` 列 `18x18` 物品槽） |
| **`Stack`** | `ETUI.stack(children...)`<br>`ETUI.stack(cfg, children...)` | `.align(Align)`<br>`.put(child)`<br>`.put(child, alignX, alignY)` | 叠层容器，支持单子元素二维九宫格对齐（如右上角 `Align.END, Align.START`），按 `zIndex` 与添加顺序叠加 |
| **`AbsoluteLayout`** | `ETUI.absolute()`<br>`ETUI.absolute(cfg)` | `.put(child, x, y)`<br>`.put(child, Supplier<Rect>)`<br>`.putPinned(child, left, top, right, bottom)`<br>`.setPosition(child, x, y)` | 绝对定位 / 四边钉选 / 动态矩形定位（适合配方连线、自定义画布、屏幕边缘停靠） |
| **`ScrollView`** | `ETUI.scrollView(cfg, children...)` | `.scrollStep(int px)`<br>`.scrollOffsetState()`<br>`.canScroll()` / `.maxScroll()`<br>`.scrollProgress()` / `.setScrollProgress(f)` | 垂直滚动容器（自动开启裁剪）；可配合 `ETUI.scrollBar(sv)` 或 `ETUI.scrollBarEar(sv, h)` 双向绑定 |
| **`Spacer`** | `ETUI.spacer()`<br>`ETUI.spacer(weight)` | 继承 `UIElement`（默认 `hitTestable(false)`） | 空白占位符，默认 `weight = 1f` 用于将后续元素推至边缘 |

### 声明式重复子节点（`ETUI.repeat` / `ETUI.forEach` 与 `addRepeat` / `addEach`）

`ETUI.row` / `column` / `grid` / `stack` / `scrollView` 均同时支持 `UIElement...` 与 `Collection<? extends UIElement>`。批量构建固定或集合驱动的子节点时，无需手写 `ArrayList` 循环：

```java
// 整排/整网格直接传 ETUI.repeat / ETUI.forEach（返回 UIElement[]，自动跳过 null）
ETUI.row(r -> r.gap(0), ETUI.repeat(UPGRADE_SLOTS, i -> upgradeSlot(ctx, i)));
ETUI.grid(g -> g.columns(3).cellSize(18, 18), ETUI.forEach(items, (i, item) -> makeSlot(i, item)));

// 与其他子节点混排时使用 UIElement 链式 addRepeat / addEach
ETUI.row(r -> r.gap(4).alignCross(Align.CENTER)
    .addChild(ETUI.label("升级:"))
    .addRepeat(UPGRADE_SLOTS, i -> upgradeSlot(ctx, i))
    .addChild(ETUI.iconButton(...))
);
```

### `AbsoluteLayout` 钉选示例
```java
ETUI.absolute(abs -> {
    // 固定坐标
    abs.put(arrowIcon, 76, 34);
    // 贴右边停靠（left=null, top=8, right=8, bottom=8）
    abs.putPinned(sidebarPanel, null, 8, 8, 8);
    // 动态矩形（如随主面板避让）
    abs.put(dynamicBox, () -> new Rect(10, 10, 120, 180));
});
```

---

## 3. 响应式运行时（`State` / `Computed` / `ObservableList` / `Reactive`）

`etlib` 内置无反射、线程局部（`ThreadLocal`）的自动依赖追踪引擎，类似 SolidJS / Preact Signals。

### 3.1 `State<T>`
```java
State<Integer> count = State.of(0);
int v = count.get();          // 读取并自动记录依赖
int raw = count.peek();       // 无追踪读取
count.set(10);                // 值变化时通知所有订阅者（Objects.equals 相等则跳过）
count.update(n -> n + 1);     // 基于旧值更新
Computed<String> text = count.map(n -> "数量: " + n);
Runnable unsub = count.subscribe(val -> { /* 手动订阅 */ });
```

### 3.2 `Computed<T>`
```java
Computed<Integer> total = Reactive.computed(() -> price.get() * count.get());
// 支持懒求值缓存、链式 .map(...)、.peek()、.subscribe(...)、.dispose()
```

### 3.3 `ObservableList<T>`
```java
ObservableList<String> items = ObservableList.of(List.of("A", "B"));
items.add("C");
items.add(0, "First");
items.remove("B");
items.removeIf(s -> s.startsWith("X"));
items.setAll(List.of("New1", "New2"));
List<String> snapshot = items.view(); // 只读视图，触发依赖追踪
```

### 3.4 `Reactive` 工具方法
```java
// 1. 副作用：自动追踪内部所有 .get() / .view()，条件分支变化时自动清理旧依赖
Reactive.Effect fx = Reactive.effect(() -> {
    if (enabled.get()) {
        System.out.println("当前值: " + count.get());
    }
});
fx.dispose(); // 手动销毁；或直接用 element.bindEffect(...) 随节点自动销毁

// 2. 批量更新：合并多次 set，只触发一次去重后的副作用
Reactive.batch(() -> {
    minState.set(10);
    maxState.set(50);
});

// 3. 非追踪读取：在 effect/computed 内临时屏蔽依赖收集
int current = Reactive.untracked(() -> count.get());
```

### 3.5 与 `UIElement` 生命周期集成（防内存泄漏）
在控件构建时，优先使用以下内置响应式集成方式，界面关闭（`UIRoot.dispose()`）或节点被移除时会自动清理所有订阅：
- `element.visibleWhen(() -> someState.get())`
- `ETUI.label(() -> "进度: " + progress.get() + "%")`
- `element.bindEffect(() -> { ... })`
- `element.bindLifecycle(() -> state.subscribe(val -> ...))`
