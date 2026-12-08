# 双端同步与容器槽位系统

`etlib` 采用**服务端权威单向数据流**（S2C 状态增量推送 + C2S 语义化 RPC），并通过**只增不删的命名槽位表 + 动态重绑**彻底避免动态 Tab 或滚动槽位破坏原版 `AbstractContainerMenu.slots` 索引。

---

## 1. `SyncManager` 双端同步

每个 `ETMenu` 自动持有 `protected final SyncManager syncManager`，在 `broadcastChanges()` 中自动执行服务端脏检查并通过 NeoForge `CustomPacketPayload` 下发增量数据。

### 1.1 `SyncValue<T>`（服务端权威状态）

- **只读状态（仅 S2C）**：如机器进度、当前电量、温度。
```java
SyncValue<Float> progress = syncManager.syncValue(
    "progress",
    SyncValue.readOnly(ISyncCodec.FLOAT, 0f, () -> blockEntity.getProgress())
);
```

- **可请求修改状态（S2C + C2S）**：如红石模式、目标电压、过滤开关。
```java
SyncValue<Boolean> autoOutput = syncManager.syncValue(
    "auto_output",
    SyncValue.readWrite(
        ISyncCodec.BOOLEAN,
        false,
        blockEntity::isAutoOutput,
        val -> blockEntity.setAutoOutput(val) // 服务端校验并应用
    )
);
```

- **客户端用法**：
  - 读取与响应式绑定：`autoOutput.state()` 返回 `State<Boolean>`，可直接传给 `ETUI.checkbox(autoOutput.state())`、`ETUI.progressBar(progress.state())` 或 `ETUI.label(...)`。
  - 请求服务端修改：`autoOutput.requestChange(newValue)`（发送 C2S 包，服务端修改后在下一次 `broadcastChanges()` 自动 S2C 回推，保持单向数据流）。

### 1.2 `SyncAction<T>`（纯 C2S 语义化 RPC）

用于按钮触发的服务端动作（如清空合成格、切换工作模式、触发合成）：

```java
// 无参动作
SyncAction<Void> clearGrid = syncManager.syncAction(
    "clear_grid",
    SyncAction.of(() -> blockEntity.clearCraftingGrid())
);
// 客户端触发：
clearGrid.invoke();

// 带参动作
SyncAction<Integer> setTier = syncManager.syncAction(
    "set_tier",
    new SyncAction<>(ISyncCodec.INT, tier -> blockEntity.setVoltageTier(tier))
);
// 客户端触发：
setTier.invoke(3);
```

### 1.3 内置与自定义 `ISyncCodec<T>`

`xyz.eaker.etlib.ui.sync.ISyncCodec` 内置以下编解码器：
- `ISyncCodec.INT`、`ISyncCodec.LONG`、`ISyncCodec.FLOAT`、`ISyncCodec.DOUBLE`
- `ISyncCodec.BOOLEAN`、`ISyncCodec.STRING`、`ISyncCodec.STRING_LIST`、`ISyncCodec.UNIT`（`Void`）
- `ISyncCodec.enumCodec(MyEnum.class)`

自定义编解码器只需实现 `encode(DataOutputStream, T)` 与 `decode(DataInputStream)`：
```java
public static final ISyncCodec<MyRecord> MY_CODEC = new ISyncCodec<>() {
    @Override
    public void encode(DataOutputStream out, MyRecord v) throws IOException {
        out.writeInt(v.id());
        out.writeUTF(v.name());
    }
    @Override
    public MyRecord decode(DataInputStream in) throws IOException {
        return new MyRecord(in.readInt(), in.readUTF());
    }
};
```

### 1.4 动态 Tab 命名空间隔离与服务端页签作用域（`SyncedTabScope`）

对于运行时动态加载/卸载的 Tab（例如多方块机器的动态仓室 Tab 或主机／覆盖板切页），推荐使用 `ctx.tabScope(syncKey, initialTabId)` 统一同步活动页并守卫槽位、动作与点击交互：

```java
// 自动注册双向 SyncValue<String>，服务端与客户端共用同一活动页判定
var tabs = ctx.tabScope("active_tab", "main", id -> id.equals("main") || id.equals("cover"));
var coverTab = tabs.forTab("cover");

// 槽位自动叠加 activeWhen(() -> tabs.isActive("cover"))，点击与 Shift-click 同步受控
coverTab.addNamedSlot("filter_0", new ETSlot(inv, 0), "cover_filter");
// 动作在服务端自动守卫 tabs.isActive("cover")，非活动页请求直接忽略
SyncAction<Integer> setMode = coverTab.syncAction("mode", ISyncCodec.INT, this::setMode);

// 客户端绑定 DynamicTabController（双向同步）
tabs.bind(tabController);
```

若只需手动管理命名空间，仍可使用底层的 `syncTabValue` / `syncTabAction` / `unregisterTab`：

```java
// 注册到 "tab:<tabId>/<key>"
SyncValue<Integer> hatchVoltage = syncManager.syncTabValue(
    "energy_hatch_1", "voltage",
    SyncValue.readOnly(ISyncCodec.INT, 0, hatch::getVoltage)
);
SyncAction<Void> toggleHatch = syncManager.syncTabAction(
    "energy_hatch_1", "toggle",
    SyncAction.of(hatch::toggle)
);

// Tab 移除时清理该命名空间下的全部同步处理器
syncManager.unregisterTab("energy_hatch_1");
```

### 1.5 真实库存滚动网格（`ScrollableSlotGrid` + `SyncedRowWindow`）

对于大库存仓室／箱桶，使用 `ctx.scrollableSlotGrid(...)` 用同一个同步行索引 `topRow` 同时驱动滚轮、滚动条、客户端槽位坐标重排和服务端槽位 `activeWhen` 校验：

```java
var grid = ctx.scrollableSlotGrid("inv_scroll", container, 0, 54, "bus_", "bus", 9, 4);
// 客户端直接放进布局并绑定滚动条或滚动条耳翼
ETUI.row(grid.widget(), grid.scrollBar().height(4 * 18));
```

### 1.6 统一类型注册中心（`ETValueRegistry`）与默认幽灵槽绑定

- **`ETValueRegistry` 与 `ctx.syncCodec(...)`（替代旧版 `NeoForgeSyncCodecs`）**：
  - 所有内置 MC/NeoForge 类型（`CompoundTag`、`ItemStack`、`FluidStack`、`ItemResource`、`FluidResource`、`BlockPos`、`Identifier`、`Component` 等）及下游在 `ETValueRegistry.registerCodec(...)` 注册的自定义业务类型，均可直接在 UI 中通过 **`ctx.syncCodec(MyType.class [, fallback])`** 或 **`ETValueRegistry.toSyncCodec(MyType.class, registries [, fallback])`** 转为 `ISyncCodec<T>`，做到“一次注册、AutoManage 与 UI 两边复用”。
  - 临时包装单个 Mojang `Codec` 可使用 `ETValueRegistry.codecSync(codec, registries [, fallback])`；原生 NBT 标签可使用 `ETValueRegistry.TAG_SYNC_CODEC`。
- **`ctx.ghostItemSlot(getter, onSet)` / `ctx.ghostFluidSlot(getter, onSet [, customItemExtractor])`**：自动接入玩家鼠标携带物、空栈转换、原生渲染与 Tooltip、标准流体容器取样（`Capabilities.Fluid.ITEM` + 原版 `BucketItem`，并支持优先调用业务自定义流体提取器）以及默认 `ThemeSlot.FLUID_SLOT`（`fluid_slot.png`）底图。

---

## 2. 容器槽位系统（`ETMenu` + `ETSlot` + `SlotGroup`）

### 2.1 命名槽位注册（Append-Only，安全跨动态 Tab）

**切勿直接增删 `AbstractContainerMenu.slots`**，否则会破坏原版协议的槽位索引！请使用 `ETMenu` 提供的命名槽位方法：

| 方法 | 说明 |
| :--- | :--- |
| `addNamedSlot(String key, ETSlot slot, String groupName)` | 以稳定字符串 key 注册槽位；若 key 已存在则直接返回已有槽位 |
| `getOrCreateSlot(String key, Supplier<ETSlot> factory, String groupName)` | 懒创建/复用命名槽位（适合动态 Tab 重建） |
| `addGroupedSlot(S slot, String groupName)` | 注册普通 `Slot` 或 `ETSlot` 并绑定到 Shift-click 组 |
| `addPlayerInventorySlots(Inventory playerInv)` | 自动注册 `player_inv_0..26`（组 `"player_inventory"`, 优先级 `0`）与 `player_hotbar_0..8`（组 `"player_hotbar"`, 优先级 `-10`） |
| `slotByKey(String key)` / `slotIndexByKey(String key)` | 按 key 查询槽位或其菜单索引 |

### 2.2 `ETSlot` 动态能力

`ETSlot` 继承自原版 `Slot`（通过 Access Transformer 解除 `x`/`y` 的 `final` 限制）：

```java
ETSlot slot = new ETSlot(container, 0)
    .canPlace(List.of(Items.COAL, Items.CHARCOAL, ItemTags.LOGS)) // 支持 boolean / Predicate / ItemLike / ItemStack / TagKey<Item> / Ingredient / 混合 Collection
    .canTake(player -> !isLocked())          // 拿取校验（同时作用于点击与 Shift-click），也支持 boolean / (player, stack)
    .maxSize(1)                              // 覆写单槽堆叠上限（也支持 ToIntFunction<ItemStack>）
    .onTake((player, taken) -> onCrafted())  // 拿取回调（Shift-click 也会收到本次实际移走的数量）
    .onChange(stack -> markDirty())          // 内容变更回调（带防重入保护）
    .activeWhen(() -> isMachineUnlocked())   // 逻辑激活条件
    .allowPickAll(false)                     // 排除原版双击收集（如合成输出槽）
    .group("fuel");                          // 所属 Shift-click 组
```
（旧方法 `.filter(Predicate<ItemStack>)` 保留为 `.canPlace(Predicate<ItemStack>)` 的兼容别名。）

- **自动坐标与裁剪同步**：`ETContainerScreen` 每次布局完成后，自动将界面树中所有可见且位于裁剪区内的 `SlotWidget` 坐标同步给对应的 `ETSlot`；隐藏的 Tab 或滚出 `ScrollView` 可视区的槽位会自动执行 `setClientLayoutActive(false)` + `moveOffscreen()`（移至 `-10000, -10000`），彻底杜绝隐藏槽位被误点击。
- **运行时热重绑**：使用 `etSlot.rebind(otherContainer, newIndex)` / `etSlot.unbind()` 可以在不修改 `Menu.slots` 列表长度的前提下切换底层容器引用。

### 2.3 `SlotGroup` 声明式 Shift-Click（`quickMoveStack`）

`ETMenu.quickMoveStack` 已内置基于 `SlotGroup` 优先级的自动物品转移逻辑，**无需手写繁琐的槽位区间 if-else**：

```java
// 优先级越大越优先作为 Shift-click 目标；allowShiftTransfer=false 表示只能从中移出，不能 Shift 移入
syncManager.registerSlotGroup(new SlotGroup("machine_input", 100, true));
syncManager.registerSlotGroup(new SlotGroup("machine_fuel", 80, true));
syncManager.registerSlotGroup(new SlotGroup("machine_output", 50, false));
// 玩家背包默认：player_inventory (priority=0, allow=true)，player_hotbar (priority=-10, allow=true)
```

Shift-click 规则：
1. 先校验源槽位 `isActive() && hasItem() && mayPickup(player)`，禁止拿取的槽位无法被 Shift 吸走。
2. 明确方向路由：
   - **从机器槽（非玩家背包/快捷栏）移出**：仅路由到玩家背包/快捷栏（不向其他机器槽互窜），跨主背包与快捷栏先做全局合并已有同类堆叠，再填空槽。
   - **从玩家背包/快捷栏移出**：先按 `shiftClickPriority` 从高到低尝试所有 `allowShiftTransfer == true` 的机器组；如有剩余，再在主背包 ↔ 快捷栏之间互转。
3. 合并与扣除均通过 `setByPlayer(...)` 写回槽位，兼容 `getItem()` 返回防御性拷贝的容器包装器，并向 `sourceSlot.onTake(...)` 传递实际移走的数量。

---

## 3. 通用菜单扩展回调（`ETMenu` & `ETUIContext`）

对于需要自定义点击事务（如合成输出槽领取）、虚拟仓库网络 Shift 存入、或服务端会话生命周期管理的容器界面（例如终端仓），可直接通过 `ETUIContext`（在 `IETUIHolder.buildUI(ctx)` 中）或 `ETMenu` 注册扩展回调，**无需对 `ETDynamicMenu` 写 Mixin**。

所有注册方法均按**注册顺序**执行，并统一返回 **`Runnable` 注销句柄**（适合动态 Tab 卸载时清理）：

| `ETUIContext` 方法 | `ETMenu` 对应方法 | 语义说明 |
| :--- | :--- | :--- |
| `ctx.onSlotClick(handler)` | `addSlotClickHandler(...)` | 拦截 `clicked(slotId, button, ContainerInput, player)`。返回 `true` 消费并跳过 `super.clicked`；返回 `false` 交回后续处理器或默认逻辑；异常直接上抛不回退。 |
| `ctx.canTakeForPickAll(pred)` | `addPickAllPredicate(...)` | 控制原版双击收集（`canTakeItemForPickAll`）。采用严格 **AND 语义**：`super`、`ETSlot.isAllowPickAll()` 与所有谓词全部为 `true` 才允许收集。 |
| `ctx.onQuickMove(handler)` | `addQuickMoveHandler(...)` | 拦截 `quickMoveStack(player, slotIndex)`。返回 **`null`** 表示未接管（交回后续处理器或默认 `SlotGroup` 路由）；返回**非 `null`**（含 `ItemStack.EMPTY`）表示已接管并直接返回给原版；异常直接上抛不回退。 |
| `ctx.onBroadcastChanges(fn)` | `addBroadcastListener(...)` | 在 `broadcastChanges()` 开头执行，顺序固定为：**业务回调 → 原版槽位同步（`super.broadcastChanges`） → `SyncManager` 同步**，本轮更新的合成预览与槽位结果同一 tick 下发。 |
| `ctx.onClose(player -> ...)`<br>`ctx.onClose(() -> ...)` | `addCloseListener(...)` | 仅在真正的 `ETMenu.removed(Player)` 时触发一次（幂等、逐个异常隔离且不阻止 `super.removed`），不受客户端缩放或临时打开 JIV 配方页影响。 |

```java
// 在 IETUIHolder.buildUI(ctx) 中使用示例：
ctx.addNamedSlot("craft_result", new ETSlot(resultInv, 0).filter(s -> false).allowPickAll(false), "output");

Runnable unsubClick = ctx.onSlotClick((menu, slotId, button, input, player) -> {
    if (slotId == menu.slotIndexByKey("craft_result")) {
        handleCraftTake(player, button, input);
        return true; // 已消费
    }
    return false;
});

ctx.onQuickMove((menu, player, index) -> {
    if (isPlayerSlot(menu, index)) {
        // 尝试存入仓库网络；即使仓库已满也返回 ItemStack.EMPTY，避免落入默认 SlotGroup 路由
        return depositToNetworkOrEmpty(menu, player, index);
    }
    return null; // 非目标槽位，交回默认 SlotGroup
});

if (!ctx.isClient()) {
    var session = openNetworkSession(ctx.player());
    ctx.onBroadcastChanges(session::flushDelta);
    ctx.onClose(player -> session.close());
}
```
