# 双端同步与容器槽位系统

`et-uilib` 采用**服务端权威单向数据流**（S2C 状态增量推送 + C2S 语义化 RPC），并通过**只增不删的命名槽位表 + 动态重绑**彻底避免动态 Tab 或滚动槽位破坏原版 `AbstractContainerMenu.slots` 索引。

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
  - 读取与响应式绑定：`autoOutput.state()` 返回 `State<Boolean>`，可直接传给 `UI.checkbox(autoOutput.state())`、`UI.progressBar(progress.state())` 或 `UI.label(...)`。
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

`xyz.eaker.etuilib.sync.ISyncCodec` 内置以下编解码器：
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

### 1.4 动态 Tab 命名空间隔离

对于运行时动态加载/卸载的 Tab（例如多方块机器的动态仓室 Tab），使用带 `tabId` 的注册与注销 API：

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
    .filter(stack -> stack.is(Items.COAL))   // 放置过滤
    .activeWhen(() -> isMachineUnlocked())   // 逻辑激活条件
    .allowPickAll(false)                     // 排除原版双击收集（如合成输出槽）
    .group("fuel");                          // 所属 Shift-click 组
```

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
1. 从 `sourceGroup` 出发，自动排除 `sourceGroup` 自身以及 `allowShiftTransfer == false` 的组。
2. 按 `shiftClickPriority` 从高到低遍历目标组。
3. 仅向 `slot.isActive() && slot.mayPlace(stack)` 的槽位合并/放入（优先叠加已有同类堆叠，再放入空槽）。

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
