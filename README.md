# et-uilib (Endless Tech UI Library)

面向 **Endless Tech (ET)** 整合包、专为 **NeoForge (MC 26.1.x) + Java 25** 设计的轻量级声明式 UI 与双端同步框架。

---

## 核心特性

- **零外部布局库依赖**：采用 Compose/Flutter 式单趟 `measure(Constraints) -> layout(x, y)` 约束协议，内置 `Row` / `Column` / `Grid` / `Stack` / `AbsoluteLayout` / `ScrollView` / `Spacer`。
- **细粒度响应式运行时**：内置 `State` / `Computed` / `ObservableList` / `Reactive.effect` / `batch`，支持与 `UIElement` 挂载生命周期绑定自动释放，无内存泄漏。
- **主面板居中 + 四周无缝耳廓（`WindowFrame`）**：
  - 支持左上标题耳廓（`titleTab`）、顶部/左侧动态 Tab 栏（`topRightTabs` / `leftTabs`）、左侧悬浮工具栏与多耳廓（`leftAttachment` / `addLeftEar`）、右侧按需滚动条耳廓（`rightAttachment`）。
  - 居中坐标严格按主面板计算，右侧滚动条随内容显隐时**主面板绝不左右抖动**。
- **动态 Tab 与安全容器槽位**：
  - `DynamicTabController` 基于稳定字符串 ID 驱动，增删 Tab 不错位。
  - `ETMenu` + `ETSlot` 采用只增不删的命名槽位表与运行时 `rebind()`，配合 `ETContainerScreen` 布局后自动同步坐标与裁剪激活状态，彻底避免破坏原版 `AbstractContainerMenu.slots` 索引。
  - `SlotGroup` 声明式优先级驱动 `quickMoveStack`（Shift-click 物品转移）。
- **服务端权威单向数据流（`SyncManager`）**：
  - `SyncValue<T>`（tick 脏检查 S2C 增量推送 + 可选 C2S 请求修改）与 `SyncAction<T>`（C2S 语义化 RPC），支持动态 Tab 命名空间隔离（`tab:<tabId>/<key>`）。
- **分层覆盖层与零 Mixin 跨屏宿主**：
  - `OverlayStack` 统一管理 `SIDE_OVERLAY` / `POPOVER` / `TOOLTIP`（自动边缘翻转、模态遮蔽、点击外部与 ESC 关闭）。
  - `ClientOverlayManager` 零 Mixin 挂载跨屏侧边栏（如配方查看器 JIV），原生提供宿主避让矩形、悬停资源查询与跨 `UIRoot` 幽灵槽位拖拽协议。
- **可继承主题与资源包热重载**：
  - 内置 `VANILLA` / `DARK` / `ENDLESS_TECH` 三套主题，支持乘法 tinting 派生、无贴图程序化 3D 倒角回退，以及 `assets/<namespace>/et_themes/<id>.json`（`F3+T` 热重载）。

---

## 快速接入（Gradle）

```groovy
repositories {
    mavenCentral()
    maven {
        name = 'Eaker'
        url = uri('https://maven.eaker.xyz/releases')
    }
}

dependencies {
    implementation 'io.github.eakerzt:etuilib-26.1.2-neoforge:0.1'
}
```

---

## 文档导航

> **给 AI Agent / 外部项目开发者**：如果使用 AI 编程助手集成 `et-uilib`，可直接将根目录的 [**`llms.txt`**](llms.txt) 加入上下文作为单页高密度 API 速查表；需要深入细节时查阅下方分模块文档：

| 文档 | 内容说明 |
| :--- | :--- |
| [**`llms.txt`**](llms.txt) | **AI Agent 速查手册**：单页完整 API 摘要、最小模板与核心约束（推荐外部 Agent 首读） |
| [**`docs/getting-started.md`**](docs/getting-started.md) | 依赖配置、`ETMenu` + `ETContainerScreen` 容器界面示例、`ETScreen` 纯客户端界面示例与渲染分层 |
| [**`docs/layout-and-reactive.md`**](docs/layout-and-reactive.md) | `UIElement` 链式 API、全部布局容器、`State` / `Computed` / `ObservableList` / `Reactive` 与生命周期 |
| [**`docs/widgets.md`**](docs/widgets.md) | `UI` 静态 DSL 与 25+ 控件速查手册（`WindowFrame`、动态 Tab、表单/配置、虚拟列表、分页网格、物品/流体/幽灵/虚拟槽位） |
| [**`docs/sync-and-slots.md`**](docs/sync-and-slots.md) | `SyncManager` / `SyncValue` / `SyncAction` / `SyncCodec`、动态 Tab 同步、`ETSlot` 与 `SlotGroup` Shift-click 路由 |
| [**`docs/overlays-and-theme.md`**](docs/overlays-and-theme.md) | `OverlayStack` / `Dialog` / `ChoicePopover`、`ClientOverlayManager`（零 Mixin & JIV 集成）、拖拽协议、主题与 JSON 规范 |

---

## 包结构一览

- `xyz.eaker.etuilib.core`：几何基础、`State` / `Computed` / `ObservableList` / `Reactive`、`UIElement`、`UIEvent`、`OverlayStack`、`UIRoot`、拖拽与跨屏协议
- `xyz.eaker.etuilib.layout`：`Row`、`Column`、`Grid`、`Stack`、`AbsoluteLayout`、`ScrollView`、`Spacer`
- `xyz.eaker.etuilib.widget`：`UI`（静态 DSL）、`WindowFrame`、`DynamicTabController`、`TabContent`、基础/配置/列表/弹窗/槽位等全部控件
- `xyz.eaker.etuilib.sync`：`SyncManager`、`SyncHandler`、`SyncValue`、`SyncAction`、`SyncCodec`、`SyncTransport`、`SlotGroup`
- `xyz.eaker.etuilib.render`：`UICanvas`、`Drawable`、`TextureSpec`、`ThemeSlot`、`UITheme`
- `xyz.eaker.etuilib.neoforge`：`ETUILibMod`、`ETUILibClientMod`、`ETMenu`、`ETSlot`、`ETContainerScreen`、`ETScreen`、`GuiGraphicsCanvas`、`ClientOverlayManager`、`ThemeManager`

---

## 本地开发与测试

1. 使用 IntelliJ IDEA 打开 `et-uilib` 目录并加载 Gradle 项目（JDK 25）。
2. 运行单元测试验证全部纯 JVM 逻辑（布局、响应式、动态 Tab、双端同步、主题、控件、JIV 基础设施）：
   ```bash
   ./gradlew test
   ```
3. 启动客户端 / 服务端调试环境：`./gradlew runClient` / `./gradlew runServer`。
