# 快速上手与项目接入

本指南介绍如何在基于 **NeoForge (MC 26.1.x)** 的模组中引入 `et-uilib`，并快速编写一个带服务端同步的容器界面（`ETMenu` + `ETContainerScreen`）或纯客户端界面（`ETScreen`）。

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
    implementation 'io.github.eakerzt:etuilib-26.1.2-neoforge:0.1'
}
```

### 1.3 声明模组依赖（`META-INF/neoforge.mods.toml`）

```toml
[[dependencies."your_mod_id"]]
modId = "etuilib"
type = "required"
versionRange = "[0.1,)"
ordering = "NONE"
side = "BOTH"
```

> `et-uilib` 启动时会自动完成以下注册，**调用方无需手动注册网络包或事件**：
> - `ETUILibMod`：自动注册 S2C (`SyncValueS2CPayload`) 与 C2S (`SyncActionC2SPayload`) 网络通道。
> - `ETUILibClientMod`：自动注册资源包主题热重载监听（`ThemeManager`）与全局跨屏 Overlay 宿主（`ClientOverlayManager`）。

---

## 2. 示例一：带容器槽位与双端同步的机器界面

典型机器界面由两部分组成：
1. **Menu** 继承 `ETMenu`：声明命名槽位（`addNamedSlot` / `addPlayerInventorySlots`）、`SlotGroup` Shift-click 优先级、以及 `SyncValue` / `SyncAction`。
2. **Screen** 继承 `ETContainerScreen<YourMenu>`：仅需实现 `buildUI()`，用 `UI` 静态 DSL 声明界面树。

### 2.1 定义 Menu（`ExampleMachineMenu.java`）

```java
package com.example.mod.menu;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import xyz.eaker.etuilib.neoforge.ETMenu;
import xyz.eaker.etuilib.neoforge.ETSlot;
import xyz.eaker.etuilib.sync.SlotGroup;
import xyz.eaker.etuilib.sync.SyncAction;
import xyz.eaker.etuilib.sync.SyncCodec;
import xyz.eaker.etuilib.sync.SyncValue;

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
                SyncValue.readOnly(SyncCodec.FLOAT, 0f, () -> /* 从 BlockEntity 读取进度 */ 0.5f)
        );
        this.redstoneEnabled = syncManager.syncValue(
                "redstone",
                SyncValue.readWrite(SyncCodec.BOOLEAN, false,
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

### 2.2 定义 Screen（`ExampleMachineScreen.java`）

```java
package com.example.mod.client;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import xyz.eaker.etuilib.core.Align;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.neoforge.ETContainerScreen;
import xyz.eaker.etuilib.widget.UI;

import com.example.mod.menu.ExampleMachineMenu;

public class ExampleMachineScreen extends ETContainerScreen<ExampleMachineMenu> {

    public ExampleMachineScreen(ExampleMachineMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
    }

    @Override
    protected UIElement buildUI() {
        return UI.window(frame -> {
            frame.titleTab("示例机器");

            frame.body(
                UI.column(col -> col.gap(6).padding(8),
                    // 机器加工区：输入槽 -> 进度条 -> 输出槽
                    UI.row(row -> row.gap(8).alignCross(Align.CENTER),
                        UI.slot("machine_in", ExampleMachineMenu.GROUP_INPUT),
                        UI.progressBar(menu.progress.state()).size(48, 12),
                        UI.slot("machine_out", ExampleMachineMenu.GROUP_OUTPUT),
                        UI.spacer(1f),
                        UI.checkbox(menu.redstoneEnabled.state(), "红石控制")
                            .onChange(menu.redstoneEnabled::requestChange)
                    ),
                    // 操作按钮
                    UI.row(row -> row.gap(4),
                        UI.button("重置")
                            .onClick(e -> menu.resetAction.invoke())
                    ),
                    // 标准玩家背包 + 快捷栏（自动绑定 player_inv_* / player_hotbar_*）
                    UI.playerInventory()
                )
            );
        });
    }
}
```

> **无需重写 `extractBackground` / `extractLabels` / `mouseClicked` / `keyPressed`**：`ETContainerScreen` 已经完整接管输入事件转发、文本焦点拦截（输入框聚焦时阻止 `E` 关闭背包）、布局后自动同步 `ETSlot` 坐标与裁剪可见性，以及 `hasClickedOutside` 对耳廓/Tab/Overlay 的判定。

---

## 3. 示例二：独立客户端界面（无容器背包）

配置界面、图鉴、终端设置页等不需要 `AbstractContainerMenu` 的界面直接继承 `ETScreen`：

```java
package com.example.mod.client;

import net.minecraft.network.chat.Component;
import xyz.eaker.etuilib.core.State;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.neoforge.ETScreen;
import xyz.eaker.etuilib.render.UITheme;
import xyz.eaker.etuilib.widget.UI;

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
        return UI.window(frame -> {
            frame.titleTab("配置中心");
            frame.body(
                UI.column(col -> col.gap(6).padding(8).width(220),
                    UI.textField(search).placeholder("搜索配置...").width(200),
                    UI.intSlider(volume, 0, 100, 5)
                        .formatInt(v -> "音量: " + v + "%")
                        .width(200),
                    UI.dropdown(theme, List.of(UITheme.VANILLA, UITheme.DARK, UITheme.ENDLESS_TECH))
                        .labelFormatter(UITheme::name)
                        .onSelect(UITheme::setGlobal)
                        .width(200),
                    UI.button("关闭").onClick(e -> onClose())
                )
            );
        });
    }
}
```

打开方式与原版一致：`Minecraft.getInstance().setScreen(new ExampleConfigScreen());`

---

## 4. 渲染与事件分层机制

`ETContainerScreen` 遵循严格的三层渲染顺序（基于 MC 26.1 `GuiGraphicsExtractor`）：

1. **`extractBackground`** → `uiRoot.renderBase(...)`：绘制 `WindowFrame` 主面板、耳廓、Tab 栏、普通控件与槽位背景框。
2. **`AbstractContainerScreen.extractContents`** → 原版渲染激活的容器槽位物品与鼠标手持物。
3. **`extractRenderState`（`super` 之后调用 `graphics.nextStratum()`）** → `uiRoot.renderOverlays(...)`：绘制 `SIDE_OVERLAY`、`POPOVER`（下拉框/弹窗/对话框）、`TOOLTIP` 与 `DragSession` 拖拽预览。

事件命中测试（`hitTest`）则按**完全相反**的顺序执行：`TOOLTIP -> POPOVER -> SIDE_OVERLAY -> BASE`，确保弹出层天然遮蔽底层控件与原版槽位 Tooltip。
