# 从旧版 `et-uilib` (0.1) 迁移到新版 `etlib` (0.2) 指南

自 `0.2` 版本起，原 UI 专精库 `et-uilib`（`xyz.eaker.etuilib`）正式升级为通用模组基础库 **`etlib`**（`xyz.eaker.etlib`）：
1. **所有对外公共 API 统一收口至 `xyz.eaker.etlib.api.*`，并统一采用 `ET` / `IET` 命名前缀**；
2. 原声明式 UI 内部实现归入 `xyz.eaker.etlib.ui.*`；
3. 新增 **AutoManage（`@AutoPersist` / `@AutoSync`）** 模块与 **`ETValueRegistry` 统一类型注册中心**（替代原 `NeoForgeSyncCodecs`）。

本指南提供完整的对照表与替换步骤，下游模组通常可在 **5~10 分钟** 内完成全部迁移。

---

## 1. 工程与元数据配置变更

### 1.1 `build.gradle` 依赖坐标
```diff
 dependencies {
-    implementation 'io.github.eakerzt:etuilib-26.1.2-neoforge:0.1'
+    implementation 'io.github.eakerzt:etlib-26.1.2-neoforge:0.2'
 }
```

### 1.2 `META-INF/neoforge.mods.toml` 模组依赖 ID
```diff
 [[dependencies."your_mod_id"]]
-modId = "etuilib"
+modId = "etlib"
 type = "required"
-versionRange = "[0.1,)"
+versionRange = "[0.2,)"
 ordering = "NONE"
 side = "BOTH"
```

### 1.3 主题与资源命名空间（仅自定义主题贴图重定向时涉及）
- 内置主题贴图路径前缀由 `"etuilib:textures/gui/theme/"` 变更为 **`"etlib:textures/gui/theme/"`**（例如调用了 `UITheme.Builder#rebindTextures` 的地方需同步更新）。
- 资源包主题目录名 `assets/<your_mod>/et_themes/<id>.json` **保持不变**。

---

## 2. 包名与类名一对一迁移对照表

### 2.1 面向下游的核心 UI 入口（统一收口至 `xyz.eaker.etlib.api.ui` + `ET` 前缀）

| 旧版 (`0.1`) 全限定名 | 新版 (`0.2`) 全限定名 | 变更说明 |
| :--- | :--- | :--- |
| `xyz.eaker.etuilib.widget.UI` | **`xyz.eaker.etlib.api.ui.ETUI`** | **类名改为 `ETUI`**（所有 `UI.window` / `UI.row` / `UI.button` 等改为 `ETUI.*`，方法签名 100% 不变） |
| `xyz.eaker.etuilib.neoforge.ETMenu` | **`xyz.eaker.etlib.api.ui.ETMenu`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ETScreen` | **`xyz.eaker.etlib.api.ui.ETScreen`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ETContainerScreen` | **`xyz.eaker.etlib.api.ui.ETContainerScreen`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ETSlot` | **`xyz.eaker.etlib.api.ui.ETSlot`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ETUIContext` | **`xyz.eaker.etlib.api.ui.ETUIContext`** | 迁入 `api.ui`，并新增 `ctx.syncCodec(Class)` 快捷方法 |
| `xyz.eaker.etuilib.neoforge.ETUIFactory` | **`xyz.eaker.etlib.api.ui.ETUIFactory`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ETUIManager` | **`xyz.eaker.etlib.api.ui.ETUIManager`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.BlockEntityUIFactory` | **`xyz.eaker.etlib.api.ui.ETBlockEntityUIFactory`** | **补齐 `ET` 前缀** + 迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.PosUIData` | **`xyz.eaker.etlib.api.ui.ETPosUIData`** | **补齐 `ET` 前缀** + 迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ThemeManager` | **`xyz.eaker.etlib.api.ui.ETThemeManager`** | **补齐 `ET` 前缀** + 迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.ClientOverlayManager` | **`xyz.eaker.etlib.api.ui.ETClientOverlayManager`** | **补齐 `ET` 前缀** + 迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.IETUIHolder` | **`xyz.eaker.etlib.api.ui.IETUIHolder`** | 迁入 `api.ui`（泛型参数现为 `ETPosUIData`） |
| `xyz.eaker.etuilib.neoforge.IETUIBaseHolder` | **`xyz.eaker.etlib.api.ui.IETUIBaseHolder`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.IETUIScreen` | **`xyz.eaker.etlib.api.ui.IETUIScreen`** | 仅包名迁入 `api.ui` |
| `xyz.eaker.etuilib.neoforge.GuiGraphicsCanvas` | **`xyz.eaker.etlib.api.ui.GuiGraphicsCanvas`** | 迁入 `api.ui`（自定义 `Screen` / 桥接 `GuiGraphicsExtractor` 保底渲染入口） |

### 2.2 UI 子系统包名迁移（类名与方法均不变）

| 旧版包名 | 新版包名 | 包含代表类 |
| :--- | :--- | :--- |
| `xyz.eaker.etuilib.core.*` | **`xyz.eaker.etlib.ui.core.*`** | `UIElement`, `UIRoot`, `State`, `Computed`, `ObservableList`, `Reactive`, `Align`, `Insets`, `Rect`, `IUIEvent`, `IGhostDropTarget`, `IResourceHoverable`, `DragSession` |
| `xyz.eaker.etuilib.layout.*` | **`xyz.eaker.etlib.ui.layout.*`** | `Row`, `Column`, `Grid`, `Stack`, `AbsoluteLayout`, `ScrollView`, `Spacer` |
| `xyz.eaker.etuilib.render.*` | **`xyz.eaker.etlib.ui.render.*`** | `UITheme`, `ThemeSlot`, `TextureSpec`, `IDrawable`, `IUICanvas` |
| `xyz.eaker.etuilib.sync.*` | **`xyz.eaker.etlib.ui.sync.*`** | `SyncManager`, `SyncValue`, `SyncAction`, `ISyncCodec`, `SlotGroup`, `SyncedTabScope`, `SyncedRowWindow` |
| `xyz.eaker.etuilib.widget.*` | **`xyz.eaker.etlib.ui.widget.*`** | `WindowFrame`, `DynamicTabController`, `TabEntry`, `Button`, `IconButton`, `TextField`, `NumberField`, `SlotWidget`, `FluidSlotWidget`, `PagedGrid` 等全部控件（除 `UI` 迁为 `api.ui.ETUI`） |

### 2.3 `NeoForgeSyncCodecs` 移除与 `ETValueRegistry` 替换对照

原 `xyz.eaker.etuilib.neoforge.NeoForgeSyncCodecs` 已移除，其功能统一由 **`xyz.eaker.etlib.api.ETValueRegistry`**（及 `ETUIContext#syncCodec`）接管，且任何在 `ETValueRegistry` 注册过的自定义业务类都能直接用于 UI 同步：

| 旧版 `NeoForgeSyncCodecs` 写法 | 新版 `ETValueRegistry` / `ETUIContext` 写法 |
| :--- | :--- |
| `NeoForgeSyncCodecs.TAG` | `ETValueRegistry.TAG_SYNC_CODEC`（或 `ctx.syncCodec(CompoundTag.class, new CompoundTag())`） |
| `NeoForgeSyncCodecs.itemStack(ctx.registries())` | `ctx.syncCodec(ItemStack.class, ItemStack.EMPTY)`<br>（无 `ctx` 时：`ETValueRegistry.toSyncCodec(ItemStack.class, registries, ItemStack.EMPTY)`） |
| `NeoForgeSyncCodecs.fluidStack(ctx.registries())` | `ctx.syncCodec(FluidStack.class, FluidStack.EMPTY)` |
| `NeoForgeSyncCodecs.itemResource(ctx.registries())` | `ctx.syncCodec(ItemResource.class, ItemResource.EMPTY)` |
| `NeoForgeSyncCodecs.fluidResource(ctx.registries())` | `ctx.syncCodec(FluidResource.class, FluidResource.EMPTY)` |
| `NeoForgeSyncCodecs.registry(MyData.CODEC, ctx.registries(), fallback)` | **方式 A（推荐，全局注册一次）**：初始化时 `ETValueRegistry.registerCodec(MyData.class, MyData.CODEC)`，UI 中直接 `ctx.syncCodec(MyData.class, fallback)`<br>**方式 B（临时包装单个 Codec）**：`ETValueRegistry.codecSync(MyData.CODEC, ctx.registries(), fallback)` |

---

## 3. 代码迁移前后对比（Before vs After）

### 旧版 (`et-uilib 0.1`)
```java
import xyz.eaker.etuilib.core.Align;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.neoforge.BlockEntityUIFactory;
import xyz.eaker.etuilib.neoforge.ETSlot;
import xyz.eaker.etuilib.neoforge.ETUIContext;
import xyz.eaker.etuilib.neoforge.IETUIHolder;
import xyz.eaker.etuilib.neoforge.NeoForgeSyncCodecs;
import xyz.eaker.etuilib.neoforge.PosUIData;
import xyz.eaker.etuilib.sync.ISyncCodec;
import xyz.eaker.etuilib.sync.SlotGroup;
import xyz.eaker.etuilib.sync.SyncValue;
import xyz.eaker.etuilib.widget.UI;

public class CrusherBlockEntity extends BlockEntity implements IETUIHolder {
    private float progress = 0f;
    private ItemStack filter = ItemStack.EMPTY;

    // 旧版还需要手写 saveAdditional / loadAdditional 存取 progress 与 filter ...

    @Override
    public UIElement buildUI(ETUIContext<PosUIData> ctx) {
        ctx.registerSlotGroup(new SlotGroup("in", 100, true));
        ctx.addNamedSlot("in_0", new ETSlot(inv, 0), "in");
        ctx.addPlayerInventorySlots();

        var progressSync = ctx.syncValue("progress",
                SyncValue.readOnly(ISyncCodec.FLOAT, 0f, () -> this.progress));
        var filterSync = ctx.syncValue("filter",
                SyncValue.readWrite(NeoForgeSyncCodecs.itemStack(ctx.registries()),
                        ItemStack.EMPTY, () -> this.filter, v -> this.filter = v));

        return UI.window(frame -> {
            frame.titleTab("粉碎机");
            frame.body(UI.column(col -> col.gap(6).padding(8),
                UI.row(row -> row.gap(8).alignCross(Align.CENTER),
                    UI.slot("in_0", "in"),
                    UI.solidProgressBar(progressSync.state()).size(48, 12)
                ),
                UI.playerInventory()
            ));
        });
    }
}

// 方块右键打开：
// BlockEntityUIFactory.INSTANCE.open(player, pos);
```

### 新版 (`etlib 0.2`，同时结合 `ETManagedBlockEntity` 消除手写存档)
```java
import xyz.eaker.etlib.api.manager.ETManagedBlockEntity;
import xyz.eaker.etlib.api.manager.annotation.AutoPersist;
import xyz.eaker.etlib.api.ui.ETBlockEntityUIFactory;
import xyz.eaker.etlib.api.ui.ETPosUIData;
import xyz.eaker.etlib.api.ui.ETSlot;
import xyz.eaker.etlib.api.ui.ETUI;
import xyz.eaker.etlib.api.ui.ETUIContext;
import xyz.eaker.etlib.api.ui.IETUIHolder;
import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.SlotGroup;
import xyz.eaker.etlib.ui.sync.SyncValue;

public class CrusherBlockEntity extends ETManagedBlockEntity implements IETUIHolder {
    @AutoPersist private float progress = 0f;
    @AutoPersist private ItemStack filter = ItemStack.EMPTY;
    // 无需再手写 saveAdditional / loadAdditional！

    @Override
    public UIElement buildUI(ETUIContext<ETPosUIData> ctx) {
        ctx.registerSlotGroup(new SlotGroup("in", 100, true));
        ctx.addNamedSlot("in_0", new ETSlot(inv, 0), "in");
        ctx.addPlayerInventorySlots();

        var progressSync = ctx.syncValue("progress",
                SyncValue.readOnly(ISyncCodec.FLOAT, 0f, () -> this.progress));
        var filterSync = ctx.syncValue("filter",
                SyncValue.readWrite(ctx.syncCodec(ItemStack.class, ItemStack.EMPTY),
                        ItemStack.EMPTY, () -> this.filter, v -> { this.filter = v; markDirty(); }));

        return ETUI.window(frame -> {
            frame.titleTab("粉碎机");
            frame.body(ETUI.column(col -> col.gap(6).padding(8),
                ETUI.row(row -> row.gap(8).alignCross(Align.CENTER),
                    ETUI.slot("in_0", "in"),
                    ETUI.solidProgressBar(progressSync.state()).size(48, 12)
                ),
                ETUI.playerInventory()
            ));
        });
    }
}

// 方块右键打开：
// ETBlockEntityUIFactory.INSTANCE.open(player, pos);
```

> **提示**：对于方块在世界中的渲染状态同步（如机器外壳发光、朝向、管道连接态、流体储罐液面模型渲染），使用 `ETManagedBlockEntity` 的 `@AutoSync` + `@AutoRerender` + `markSyncDirty(...)`（区块批同步）；对于**仅在玩家打开 GUI 窗口期间**需要同步与双向交互的表单数值与按钮 RPC，继续在 `buildUI(ctx)` 中使用 `SyncValue` / `SyncAction`，两套机制职责互补并通过 `ETValueRegistry` 共享类型编解码器。

---

## 4. IDE 批量替换五步速查清单

在下游模组工程中按顺序执行以下全局替换即可快速完成代码迁移：

1. **替换 DSL 静态入口**：
   - `import xyz.eaker.etuilib.widget.UI;` → `import xyz.eaker.etlib.api.ui.ETUI;`
   - 正则替换 `\bUI\.` → `ETUI.`
2. **替换纯 Java UI 子包前缀**：
   - `xyz.eaker.etuilib.core` → `xyz.eaker.etlib.ui.core`
   - `xyz.eaker.etuilib.layout` → `xyz.eaker.etlib.ui.layout`
   - `xyz.eaker.etuilib.render` → `xyz.eaker.etlib.ui.render`
   - `xyz.eaker.etuilib.sync` → `xyz.eaker.etlib.ui.sync`
   - `xyz.eaker.etuilib.widget` → `xyz.eaker.etlib.ui.widget`
3. **替换补齐 `ET` 前缀的 4 个类名**：
   - `BlockEntityUIFactory` → `ETBlockEntityUIFactory`
   - `PosUIData` → `ETPosUIData`
   - `ClientOverlayManager` → `ETClientOverlayManager`
   - `ThemeManager` → `ETThemeManager`
4. **替换 `neoforge` 对外 UI 包名**：
   - `xyz.eaker.etuilib.neoforge.` → `xyz.eaker.etlib.api.ui.`
5. **替换 `NeoForgeSyncCodecs`（如有使用）**：
   - 按上方 **2.3 节表格** 替换为 `ctx.syncCodec(...)` 或 `ETValueRegistry.toSyncCodec(...)` / `ETValueRegistry.codecSync(...)`。
