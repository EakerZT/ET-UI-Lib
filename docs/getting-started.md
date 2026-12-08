# 快速上手与项目接入

本指南介绍如何在基于 **NeoForge (MC 26.1.x)** 的模组中引入 `etlib`，并快速编写一个带服务端同步的容器界面（`IETUIHolder` 或 `ETMenu` + `ETContainerScreen`）或纯客户端界面（`ETScreen`）。

> - 若需要为 `BlockEntity` / `SavedData` 启用 `@AutoPersist` 自动存档与 `@AutoSync` 区块合并同步，请参阅 [**`docs/auto-manage.md`**](auto-manage.md)。
> - 若从旧版 `et-uilib (0.1)` 升级，请参阅 [**`docs/migration-to-etlib.md`**](migration-to-etlib.md)。

---

## 1. 环境与依赖配置

### 1.1 运行环境要求
- **Minecraft**: `26.1.2`（范围 `[26.1, 26.2)`）
- **NeoForge**: `26.1.2.114+`
- **Java**: Toolchain `25`（见 `build.gradle`）

### 1.2 Gradle 配置（`build.gradle`）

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

### 1.3 声明模组依赖（`META-INF/neoforge.mods.toml`）

```toml
[[dependencies."your_mod_id"]]
modId = "etlib"
type = "required"
versionRange = "[0.2,)"
ordering = "NONE"
side = "BOTH"
```

> `etlib` 启动时会自动完成以下注册，**调用方无需手动注册网络包、通用菜单或事件**：
> - `ETLibMod`：自动注册 UI 网络通道（`SyncValueS2CPayload` / `SyncActionC2SPayload`）、AutoManage 区块批同步通道（`ChunkSyncBatchS2CPayload`）与 `ServerTickEvent.Post` 批同步钩子，以及内置通用菜单 `ETDynamicMenu`（`etlib:dynamic_ui`）。
> - `ETLibClientMod`：自动注册资源包主题热重载监听（`ETThemeManager`）、全局跨屏 Overlay 宿主（`ETClientOverlayManager`）以及内置通用界面 `ETDynamicScreen`。

---

## 2. 示例一：零样板动态容器界面（推荐：`IETUIHolder` / `ETUIFactory`）

如果你不想为每个机器都单独写一套 `XxxMenu`、`XxxScreen` 并手动注册 `MenuType`，可以直接使用内置的 **Holder + Factory** 机制——只需在 `BlockEntity` 上实现 `IETUIHolder`，在一个 `buildUI(ctx)` 方法中声明同步、槽位与组件树（返回 `ETUI.window(...)` 即可）。

> 该机制与下文手动继承 `ETMenu` / `ETContainerScreen` 的方式**完全并存、互不冲突**，按需选用即可。

### 2.1 在 `BlockEntity` 中直接返回组件树

```java
package com.example.mod.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.api.ui.IETUIHolder;
import xyz.eaker.etlib.api.ui.ETSlot;
import xyz.eaker.etlib.api.ui.ETUIContext;
import xyz.eaker.etlib.api.ui.ETPosUIData;
import xyz.eaker.etlib.ui.sync.SlotGroup;
import xyz.eaker.etlib.ui.sync.SyncAction;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.SyncValue;
import xyz.eaker.etlib.api.ui.ETUI;

public class ExampleMachineBlockEntity extends BlockEntity implements IETUIHolder {

    private final SimpleContainer inventory = new SimpleContainer(2);
    private float progress = 0.5f;
    private boolean redstoneEnabled = false;

    public ExampleMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public UIElement buildUI(ETUIContext<ETPosUIData> ctx) {
        // 1. 注册 Shift-click 路由组与命名槽位
        ctx.registerSlotGroup(new SlotGroup("input", 100, true));
        ctx.registerSlotGroup(new SlotGroup("output", 50, false));
        ctx.addNamedSlot("machine_in", new ETSlot(inventory, 0), "input");
        ctx.addNamedSlot("machine_out", new ETSlot(inventory, 1).filter(s -> false), "output");
        ctx.addPlayerInventorySlots();

        // 2. 注册双端同步状态与动作
        var progressSync = ctx.syncValue("progress",
                SyncValue.readOnly(ISyncCodec.FLOAT, 0f, () -> this.progress));
        var redstoneSync = ctx.syncValue("redstone",
                SyncValue.readWrite(ISyncCodec.BOOLEAN, false, () -> this.redstoneEnabled, v -> this.redstoneEnabled = v));
        var resetAction = ctx.syncAction("reset",
                SyncAction.of(() -> this.progress = 0f));

        // 3. 返回组件树（仅在打开界面时于双端各执行一次）
        return ETUI.window(frame -> {
            frame.titleTab("示例机器");
            frame.body(
                ETUI.column(col -> col.gap(6).padding(8),
                    ETUI.row(row -> row.gap(8).alignCross(Align.CENTER),
                        ETUI.slot("machine_in", "input"),
                        ETUI.solidProgressBar(progressSync.state()).size(48, 12),
                        ETUI.slot("machine_out", "output"),
                        ETUI.spacer(1f),
                        ETUI.checkbox(redstoneSync.state(), "红石控制")
                            .onChange(redstoneSync::requestChange)
                    ),
                    ETUI.button("重置").onClick(e -> resetAction.invoke()),
                    ETUI.playerInventory()
                )
            );
        });
    }
}
```

### 2.2 在方块交互中打开界面

```java
@Override
protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    // 传入 Player 即可：服务端自动开窗并同步给客户端，客户端安全忽略
    ETBlockEntityUIFactory.INSTANCE.open(player, pos);

    // 需要按点击面打开不同 UI，或携带额外 NBT 参数时：
    // ETBlockEntityUIFactory.INSTANCE.open(player, pos, hit.getDirection());
    // ETBlockEntityUIFactory.INSTANCE.open(player, pos, hit.getDirection(), extraTag);
    return InteractionResult.SUCCESS;
}
```

在 `buildUI(ETUIContext<ETPosUIData> ctx)`、`uiTitle(ETPosUIData data)`、`stillValid(Player player, ETPosUIData data)` 中可通过 `ctx.data().side()`（点击的 `Direction`，未传时为 `null`）和 `ctx.data().extra()`（附加 `CompoundTag`，永不为 `null`）区分不同面或子配置界面。

> **注意**：`buildUI(ctx)` 会在打开界面时于**服务端与客户端各执行一次**，方法体内请避免直接引用 `Minecraft.getInstance()` 等客户端专有类；如需区分端侧请使用 `ctx.isClient()`。

### 2.3 扩展自定义 `ETUIFactory`（如模组专属 `MachineUIFactory`）

如果你的模组有自定义的机器抽象（非直接继承 `BlockEntity`，例如类似 GTM 的 `MetaMachine`），可以继承 `ETUIFactory<D>` 并注册到 `ETUIManager`，继续复用 `etlib` 唯一的通用 `ETDynamicMenu` / `ETDynamicScreen`：

```java
public final class MachineUIFactory extends ETUIFactory<ETPosUIData> {
    public static final MachineUIFactory INSTANCE = new MachineUIFactory();

    private MachineUIFactory() {
        super(Identifier.fromNamespaceAndPath("mymod", "machine"));
    }

    @Override
    public void writeData(ETPosUIData data, RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(data.pos());
    }

    @Override
    public ETPosUIData readData(Player player, RegistryFriendlyByteBuf buf) {
        return new ETPosUIData(player, buf.readBlockPos());
    }

    @Override
    public IETUIBaseHolder<ETPosUIData> resolveHolder(ETPosUIData data) {
        return MyMachineHelper.getMachine(data.level(), data.pos());
    }
}

// 在模组初始化时（双端）注册一次即可：
ETUIManager.registerFactory(MachineUIFactory.INSTANCE);
```

---

## 3. 示例二：手动继承 `ETMenu` + `ETContainerScreen`（完全控制）

典型机器界面由两部分组成：
1. **Menu** 继承 `ETMenu`：声明命名槽位（`addNamedSlot` / `addPlayerInventorySlots`）、`SlotGroup` Shift-click 优先级、以及 `SyncValue` / `SyncAction`。
2. **Screen** 继承 `ETContainerScreen<YourMenu>`：仅需实现 `buildUI()`，用 `ETUI` 静态 DSL 声明界面树。

### 3.1 定义 Menu（`ExampleMachineMenu.java`）

```java
package com.example.mod.menu;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import xyz.eaker.etlib.api.ui.ETMenu;
import xyz.eaker.etlib.api.ui.ETSlot;
import xyz.eaker.etlib.ui.sync.SlotGroup;
import xyz.eaker.etlib.ui.sync.SyncAction;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.SyncValue;

public class ExampleMachineMenu extends ETMenu {

    public static final String GROUP_INPUT = "input";
    public static final String GROUP_OUTPUT = "output";

    public final SyncValue<Float> progress;
    public final SyncValue<Boolean> redstoneEnabled;
    public final SyncAction<Void> resetAction;

    private final Container machineInv;

    public ExampleMachineMenu(MenuType<?> type, int containerId, Inventory playerInv, Container machineInv) {
        super(type, containerId, playerInv.player);
        this.machineInv = machineInv;

        // 1. 注册 Shift-click 路由组（数字越大优先级越高；第三个参数控制是否允许作为目标）
        syncManager.registerSlotGroup(new SlotGroup(GROUP_INPUT, 100, true));
        syncManager.registerSlotGroup(new SlotGroup(GROUP_OUTPUT, 50, false));

        // 2. 用稳定字符串 key 注册命名槽位（坐标传 0,0 即可，ETContainerScreen 布局后自动同步）
        addNamedSlot("machine_in", new ETSlot(machineInv, 0), GROUP_INPUT);
        addNamedSlot("machine_out", new ETSlot(machineInv, 1).filter(stack -> false), GROUP_OUTPUT);

        // 3. 一键注册玩家 27 格背包 ("player_inv_0..26") + 9 格快捷栏 ("player_hotbar_0..8")
        addPlayerInventorySlots(playerInv);

        // 4. 注册双端同步状态与动作
        this.progress = syncManager.syncValue(
                "progress",
                SyncValue.readOnly(ISyncCodec.FLOAT, 0f, () -> /* 从 BlockEntity 读取进度 */ 0.5f)
        );
        this.redstoneEnabled = syncManager.syncValue(
                "redstone",
                SyncValue.readWrite(ISyncCodec.BOOLEAN, false,
                        () -> /* serverGetter */ false,
                        val -> { /* serverSetter: 校验并写回 BlockEntity */ })
        );
        this.resetAction = syncManager.syncAction(
                "reset",
                SyncAction.of(() -> { /* 服务端执行重置逻辑 */ })
        );
    }

    @Override
    public boolean stillValid(Player player) {
        return machineInv.stillValid(player);
    }
}
```

### 3.2 定义 Screen（`ExampleMachineScreen.java`）

```java
package com.example.mod.client;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.api.ui.ETContainerScreen;
import xyz.eaker.etlib.api.ui.ETUI;

import com.example.mod.menu.ExampleMachineMenu;

public class ExampleMachineScreen extends ETContainerScreen<ExampleMachineMenu> {

    public ExampleMachineScreen(ExampleMachineMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
    }

    @Override
    protected UIElement buildUI() {
        return ETUI.window(frame -> {
            frame.titleTab("示例机器");

            frame.body(
                ETUI.column(col -> col.gap(6).padding(8),
                    // 机器加工区：输入槽 -> 进度条 -> 输出槽
                    ETUI.row(row -> row.gap(8).alignCross(Align.CENTER),
                        ETUI.slot("machine_in", ExampleMachineMenu.GROUP_INPUT),
                        ETUI.solidProgressBar(menu.progress.state()).size(48, 12),
                        ETUI.slot("machine_out", ExampleMachineMenu.GROUP_OUTPUT),
                        ETUI.spacer(1f),
                        ETUI.checkbox(menu.redstoneEnabled.state(), "红石控制")
                            .onChange(menu.redstoneEnabled::requestChange)
                    ),
                    // 操作按钮
                    ETUI.row(row -> row.gap(4),
                        ETUI.button("重置")
                            .onClick(e -> menu.resetAction.invoke())
                    ),
                    // 标准玩家背包 + 快捷栏（自动绑定 player_inv_* / player_hotbar_*）
                    ETUI.playerInventory()
                )
            );
        });
    }
}
```

> **无需重写 `extractBackground` / `extractLabels` / `mouseClicked` / `keyPressed`**：`ETContainerScreen` 已经完整接管输入事件转发、文本焦点拦截（输入框聚焦时阻止 `E` 关闭背包）、布局后自动同步 `ETSlot` 坐标与裁剪可见性，以及 `hasClickedOutside` 对耳廓/Tab/Overlay 的判定。

---

## 4. 示例三：独立客户端界面（无容器背包）

配置界面、图鉴、终端设置页等不需要 `AbstractContainerMenu` 的界面直接继承 `ETScreen`：

```java
package com.example.mod.client;

import net.minecraft.network.chat.Component;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.api.ui.ETScreen;
import xyz.eaker.etlib.ui.render.UITheme;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.List;

public class ExampleConfigScreen extends ETScreen {

    private final State<String> search = State.of("");
    private final State<Integer> volume = State.of(80);
    private final State<UITheme> theme = UITheme.globalState();

    public ExampleConfigScreen() {
        super(Component.literal("配置中心"));
    }

    @Override
    protected UIElement buildUI() {
        return ETUI.window(frame -> {
            frame.titleTab("配置中心");
            frame.body(
                ETUI.column(col -> col.gap(6).padding(8).width(220),
                    ETUI.textField(search).placeholder("搜索配置...").width(200),
                    ETUI.intSlider(volume, 0, 100, 5)
                        .formatInt(v -> "音量: " + v + "%")
                        .width(200),
                    ETUI.dropdown(theme, List.of(UITheme.VANILLA, UITheme.DARK, UITheme.ENDLESS_TECH))
                        .labelFormatter(UITheme::name)
                        .onSelect(UITheme::setGlobal)
                        .width(200),
                    ETUI.button("关闭").onClick(e -> onClose())
                )
            );
        });
    }
}
```

打开方式与原版一致：`Minecraft.getInstance().setScreen(new ExampleConfigScreen());`

---

## 5. 渲染与事件分层机制

`ETContainerScreen` 遵循严格的三层渲染顺序（基于 MC 26.1 `GuiGraphicsExtractor`）：

1. **`extractBackground`** → `uiRoot.renderBase(...)`：绘制 `WindowFrame` 主面板、耳廓、Tab 栏、普通控件与槽位背景框。
2. **`AbstractContainerScreen.extractContents`** → 原版渲染激活的容器槽位物品与鼠标手持物。
3. **`extractRenderState`（`super` 之后调用 `graphics.nextStratum()`）** → `uiRoot.renderOverlays(...)`：绘制 `SIDE_OVERLAY`、`POPOVER`（下拉框/弹窗/对话框）、`TOOLTIP` 与 `DragSession` 拖拽预览。

事件命中测试（`hitTest`）则按**完全相反**的顺序执行：`TOOLTIP -> POPOVER -> SIDE_OVERLAY -> BASE`，确保弹出层天然遮蔽底层控件与原版槽位 Tooltip。
