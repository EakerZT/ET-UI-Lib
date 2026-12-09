# etlib (Endless Tech Foundation Library)

面向 **Endless Tech (ET)** 整合包及下游模组、专为 **NeoForge (MC 26.1.2+) + Java 25** 设计的通用模组基础库，集成了**声明式响应式 UI 框架**、**容器双端同步系统**、**AutoManage 字段自动持久化及区块批同步引擎**与**可插拔搜索算法分发系统**。

---

## 核心特性

- **统一公共 API 与类型注册中心（`ETValueRegistry`）**：
  - 面向下游暴露的公共类型统一收口于 `xyz.eaker.etlib.api.*`，统一 `ET` / `IET` 前缀与 `@Auto*` 注解。
  - 自定义类型只需在 `ETValueRegistry` 注册一次（`Codec` / `StreamCodec` / `Registry` / `IETValueTransformer` / 泛型工厂），即可同时在 **AutoManage** 与 **UI 容器同步（`ISyncCodec`）** 中无缝复用。
- **AutoManage 字段自动持久化与区块合并批同步**：
  - **零中转持久化（`@AutoPersist`）**：直接接入 MC 26.1 原生 `ValueOutput` / `ValueInput`，原生支持 NeoForge 26.1 `ValueIOSerializable`（如 `ItemStacksResourceHandler`、`FluidStacksResourceHandler`）、泛型集合 `List`/`Set`/`Map` 与嵌套 `IETManaged` 的 `final` 原地反序列化；`ETManagedBlockEntity` 自动收纳在 `"auto_manage_data"` 子节点内防止与原版字段重名冲突；`ETManagedSavedData.createType(...)` 一行构建 `SavedDataType` 无需手写 `Codec`。
  - **按区块合并批同步（`@AutoSync` / `@AutoRerender` / `@OnClientFieldChange`）**：手动 `markSyncDirty` 精确标脏（子组件自动冒泡），默认启用 `ETSyncMode.CHUNK_BATCH` 在服务端 tick 末尾按 `(ServerLevel, ChunkPos)` 聚合发包——**无人观看区块零序列化直清脏位**，单包超 256 KB 自动拆包。
- **零外部依赖声明式 UI 与细粒度响应式**：
  - 单趟 `measure(Constraints) -> layout(x, y)` 约束协议，内置 `Row` / `Column` / `Grid` / `Stack` / `AbsoluteLayout` / `ScrollView` / `Spacer`。
  - 内置 `State` / `Computed` / `ObservableList` / `Reactive.effect` / `batch`，随 `UIElement` 生命周期自动释放订阅。
- **主面板居中 + 四周无缝耳廓（`WindowFrame`）**：
  - 支持左上标题耳廓、顶部/左侧动态 Tab 栏、左侧悬浮工具栏与多耳廓、右侧按需滚动条耳廓；居中严格按主面板计算，动态挂件显隐**绝不抖动**。
- **动态 Tab、安全命名槽位与服务端权威 UI 同步**：
  - `ETMenu` + `ETSlot` 只增不删命名槽位表 + `rebind()` 热重绑 + `ETContainerScreen` 自动同步坐标与裁剪区可见性；`SlotGroup` 声明式优先级驱动 Shift-click。
  - `SyncManager`（`SyncValue<T>` + `SyncAction<T>` + `SyncedTabScope` + `SyncedRowWindow`）驱动 GUI 会话期服务端权威同步。
- **分层覆盖层、零 Mixin 跨屏宿主与热重载主题**：
  - `ETClientOverlayManager` 零 Mixin 向任意 Minecraft `Screen` 挂载跨屏侧边栏（如配方查看器 JIV），原生支持避让矩形查询、悬停资源读取与跨 `UIRoot` 幽灵槽位拖拽。
  - 内置 `VANILLA` / `DARK` / `ENDLESS_TECH` 主题，支持 `assets/<namespace>/et_themes/<id>.json`（`F3+T` 热重载）。
- **可插拔搜索算法分发与倒排索引（`ETSearch` / `ETSearchRegistry`）**：
  - 参考 Just Enough Characters 的设计思路，将搜索算法抽象为可插拔的 `IETSearchProvider`，统一暴露无状态匹配与两阶段索引存储（`IETSearchStorage`）给下游模组复用。
  - 内置来自 JEI 的不可变 1~3-gram 倒排子串索引（`BakedSubstringIndex`），兼顾高频查询与运行期增量追加。
  - 通过客户端 `SearchTreeMixin` 自动接管原版 `SearchTree#plainText`（创造物品栏、配方书等），下游模组（如 `et-pinyin`）按优先级注册后即可同时赋能原版与全部接入 `ETSearch` 的模组。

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
    implementation 'io.github.eakerzt:etlib-26.1.2-neoforge:0.2'
}
```

---

## 文档导航

> **给 AI Agent / 外部项目开发者**：可将根目录的 [**`llms.txt`**](llms.txt) 直接加入上下文作为单页高密度 API 速查表；从旧版 `et-uilib 0.1` 升级请先查阅 [**`docs/migration-to-etlib.md`**](docs/migration-to-etlib.md)。

| 文档 | 内容说明 |
| :--- | :--- |
| [**`llms.txt`**](llms.txt) | **AI Agent 速查手册**：单页完整 API 摘要、AutoManage + UI 最小模板与核心约束 |
| [**`docs/migration-to-etlib.md`**](docs/migration-to-etlib.md) | **旧版 `et-uilib (0.1)` → 新版 `etlib (0.2)` 迁移指南**：包名/类名对照表、`NeoForgeSyncCodecs` 替换与批量替换清单 |
| [**`docs/auto-manage.md`**](docs/auto-manage.md) | **AutoManage 与 `ETValueRegistry` 指南**：`@AutoPersist` / `@AutoSync` / `@AutoRerender` / `@OnClientFieldChange`、`ETManagedBlockEntity`、`ETManagedSavedData`、区块批同步与自定义类型注册 |
| [**`docs/search.md`**](docs/search.md) | **可插拔搜索算法分发与倒排索引指南**：`ETSearch`、`ETSearchRegistry`、JEI 1~3-gram 倒排索引（`BakedSubstringIndex`）、原版 `SearchTreeMixin` 接入与下游算法注册（如 `et-pinyin`） |
| [**`docs/getting-started.md`**](docs/getting-started.md) | 依赖配置、`IETUIHolder` 零样板动态界面、`ETMenu` + `ETContainerScreen`、`ETScreen` 与渲染分层 |
| [**`docs/layout-and-reactive.md`**](docs/layout-and-reactive.md) | `UIElement` 链式 API、全部布局容器、`State` / `Computed` / `ObservableList` / `Reactive` 与生命周期 |
| [**`docs/widgets.md`**](docs/widgets.md) | `ETUI` 静态 DSL 与 25+ 控件速查手册（`WindowFrame`、动态 Tab、表单/配置、虚拟列表、分页网格、各类资源槽位） |
| [**`docs/sync-and-slots.md`**](docs/sync-and-slots.md) | `SyncManager` / `SyncValue` / `SyncAction` / `ETValueRegistry.toSyncCodec`、动态 Tab 作用域、`ETSlot` 与 `SlotGroup` |
| [**`docs/overlays-and-theme.md`**](docs/overlays-and-theme.md) | `OverlayStack` / `Dialog` / `ChoicePopover`、`ETClientOverlayManager`（零 Mixin & JIV 集成）、拖拽协议、主题与 JSON 规范 |

---

## 包结构一览

- `xyz.eaker.etlib.api`：`ETValueRegistry`、`IETValueTransformer`（统一类型注册与 UI `ISyncCodec` 桥接）
- `xyz.eaker.etlib.api.manager`：`ETManagedBlockEntity`、`ETManagedSavedData`、`ETManagedHolder`、`IETManaged`、`ETSyncMode` 及 `annotation`（`@AutoPersist`、`@AutoSync`、`@AutoRerender`、`@OnClientFieldChange`）
- `xyz.eaker.etlib.api.search`：`ETSearch`、`ETSearchRegistry`、`IETSearchProvider`、`IETSearchStorage`、`IETSearchStorageBuilder`、`IETSearchStorageBuilderFactory`、`IETSearchStorageFactory`
- `xyz.eaker.etlib.api.ui`：`ETUI`（纯 Java 静态 DSL）、`ETMenu`、`ETContainerScreen`、`ETScreen`、`ETSlot`、`ETUIContext`、`ETUIFactory`、`ETBlockEntityUIFactory`、`ETPosUIData`、`ETUIManager`、`ETThemeManager`、`ETClientOverlayManager`、`IETUIHolder`、`IETUIBaseHolder`、`IETUIScreen`
- `xyz.eaker.etlib.neoforge`：`ETLibMod`、`ETLibClientMod`
- `xyz.eaker.etlib.manager`：AutoManage 类扫描缓存（`ETManagedClassData`）、内置值转换器（`transformer/*`）与区块合并批同步器（`network/*`）
- `xyz.eaker.etlib.search`：默认搜索提供者（`ETDefaultSearchProvider`）与 JEI 1~3-gram 倒排子串索引（`BakedSubstringIndex` / `BakedSubstringIndexBuilder` / `BakedSubstringIndexSearchStorage`）
- `xyz.eaker.etlib.mixin`：客户端 Mixin（`SearchTreeMixin`，将原版 `SearchTree#plainText` 路由至 `ETSearch`）
- `xyz.eaker.etlib.ui.{core,layout,render,sync,widget,neoforge}`：声明式 UI 核心运行时、布局、渲染主题、同步、控件库及内部 NeoForge 适配

---

## 本地开发与测试

1. 使用 IntelliJ IDEA 打开项目并加载 Gradle（JDK 25）。
2. 运行单元测试验证全部 UI 核心与 AutoManage 套件：
   ```bash
   ./gradlew test
   ```
3. 启动客户端 / 服务端调试环境：`./gradlew runClient` / `./gradlew runServer`。
