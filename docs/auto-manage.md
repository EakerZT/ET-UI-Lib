# AutoManage（自动持久化与区块批同步）与 `ETValueRegistry` 指南

`etlib` 内置面向 **MC 26.1.2 / NeoForge 26.1.2.114+** 的声明式字段托管引擎 **AutoManage**，彻底消除手写 `saveAdditional` / `loadAdditional`、`getUpdateTag` / `getUpdatePacket` 与自定义网络包的样板代码，并通过 `ETValueRegistry` 与 UI 菜单同步（`SyncValue` / `SyncAction`）共享同一套类型注册。

---

## 1. 核心注解一览（`xyz.eaker.etlib.api.manager.annotation`）

| 注解 | 作用目标 | 说明 |
| :--- | :--- | :--- |
| **`@AutoPersist`**<br>`@AutoPersist("custom_key")` | 字段 | 自动接入原版 `ValueOutput` / `ValueInput` 存档读写。未指定字符串时默认使用 Java 字段名作为 key。 |
| **`@AutoSync`** | 字段 | 自动同步至客户端（包含玩家进入区块时的全量同步 + 运行时 `markSyncDirty` 增量同步）。与 `@AutoPersist` 完全独立，可单独或组合使用。 |
| **`@AutoRerender`** | 字段 | 配合 `@AutoSync` 使用；当客户端接收到该字段值变化时，自动触发 `scheduleRenderUpdate()`（刷新模型数据与区块网格重绘）。 |
| **`@OnClientFieldChange("field")`**<br>`@OnClientFieldChange({"a", "b"})` | 方法 | 客户端收到指定 `@AutoSync` 字段值变化时自动回调。同时支持 **无参 `void fn()`** 与 **双参 `void fn(T oldVal, T newVal)`** 两种签名。 |

---

## 2. 方块实体托管（`ETManagedBlockEntity`）

直接继承 `xyz.eaker.etlib.api.manager.ETManagedBlockEntity`（可同时实现 `IETUIHolder`）：

```java
package com.example.mod.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.manager.ETManagedBlockEntity;
import xyz.eaker.etlib.api.manager.annotation.AutoPersist;
import xyz.eaker.etlib.api.manager.annotation.AutoRerender;
import xyz.eaker.etlib.api.manager.annotation.AutoSync;
import xyz.eaker.etlib.api.manager.annotation.OnClientFieldChange;

import java.util.ArrayList;
import java.util.List;

public class AlloySmelterBlockEntity extends ETManagedBlockEntity {

    // 1. NeoForge 26.1 ValueIOSerializable 容器支持 final 原地持久化
    @AutoPersist
    private final ItemStacksResourceHandler inventory = new ItemStacksResourceHandler(3);

    @AutoPersist
    @AutoSync
    private final FluidStacksResourceHandler tank = new FluidStacksResourceHandler(1, 16_000);

    // 2. 同时持久化 + 客户端同步（可自定义持久化 key）
    @AutoPersist("energy_stored")
    @AutoSync
    private long energy = 0L;

    // 3. 同步 + 触发客户端方块重渲染（如机器工作发光状态、伪装外观）
    @AutoPersist
    @AutoSync
    @AutoRerender
    private boolean working = false;

    @AutoPersist
    @AutoSync
    @AutoRerender
    private @Nullable String camoBlockId = null;

    // 4. 泛型集合支持 final 原地更新
    @AutoPersist
    @AutoSync
    private final List<String> recentLogs = new ArrayList<>();

    public AlloySmelterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) return;

        // 高频仅同步客户端（不触发 setChanged() 红石比较器更新）：
        this.energy += 128;
        markSyncDirty("energy");

        // 同时通知区块存盘（setChanged）+ 标记客户端同步脏：
        if (!this.working) {
            this.working = true;
            this.recentLogs.add("Started working");
            markDirty("working", "recentLogs");
        }
    }

    // 客户端监听：双参 (oldVal, newVal) —— 对集合字段也会自动传入更新前的快照！
    @OnClientFieldChange("working")
    private void onClientWorkingChanged(boolean oldVal, boolean newVal) {
        // 触发客户端音效或粒子状态切换
    }

    // 客户端监听：无参 ()
    @OnClientFieldChange("recentLogs")
    private void onLogsUpdated() {
        // 刷新客户端缓存
    }
}
```

### 2.1 `"auto_manage_data"` 嵌套隔离防重名机制
原版与 NeoForge 的 `BlockEntity` 根级标签自带 `id`、`x`、`y`、`z`、`components`、`NeoForgeData`、`neoforge:attachments` 等系统键。
为彻底防止业务字段名（例如 `@AutoPersist String id;` 或 `@AutoPersist int x;`）与原版字段重名冲突：
- `ETManagedBlockEntity` 会自动将所有 `@AutoPersist` 数据写入嵌套子节点 **`"auto_manage_data"`** 内部（当没有任何持久化数据写入时自动 `discard` 保持 NBT 干净）。
- 初次区块同步 `getUpdateTag` 则将二进制同步流独立存放在 **`"auto_manage_sync"`** 键下。

### 2.2 `markSyncDirty` 与 `markDirty` 的分工
- `markSyncDirty("field1", "field2")`：**仅标记网络同步脏**，不调用 `BlockEntity#setChanged()`（适合高频能量/进度同步，避免每 tick 触发邻块红石比较器更新）。
- `markDirty()`：仅调用 `setChanged()`（适合修改了纯 `@AutoPersist` 字段）。
- `markDirty("field1", ...)`：**同时执行** `setChanged()` + `markSyncDirty(...)`。

### 2.3 客户端增量同步双模式（`ETSyncMode`）
默认使用 **`ETSyncMode.CHUNK_BATCH`**（可通过单个 BE 覆写 `getSyncMode()` 或调用 `ETManagedBlockEntity.setDefaultSyncMode(...)` 调整）：
1. **`ETSyncMode.CHUNK_BATCH`（区块合并批同步，默认推荐）**：
   - 同一 tick 内对同一方块或同区块多个方块的多次 `markSyncDirty` 自动按 `(ServerLevel, ChunkPos)` 去重聚合；
   - 在 `ServerTickEvent.Post` 统一结算：自动过滤 `FakePlayer`，**若该区块当前无真实玩家追踪，直接清空脏位，零序列化、零发包开销**；
   - 有玩家追踪时合并为自定义批包 `etlib:chunk_sync_batch_s2c` 发送，单包超过 **256 KB** 自动分片拆包。
2. **`ETSyncMode.DIRECT`（原版单方块即时包）**：
   - 走原版 `level.sendBlockUpdated(..., Block.UPDATE_CLIENTS)` + `ClientboundBlockEntityDataPacket`。

---

## 3. 世界全局数据托管（`ETManagedSavedData`）

继承 `xyz.eaker.etlib.api.manager.ETManagedSavedData`，并通过 `ETManagedSavedData.createType(...)` 一行构建 MC 26.1 的 `SavedDataType<T>`，**无需手写 `Codec`**：

```java
public class PowerGridSavedData extends ETManagedSavedData {

    public static final SavedDataType<PowerGridSavedData> TYPE = ETManagedSavedData.createType(
            Identifier.fromNamespaceAndPath("mymod", "power_grid"),
            PowerGridSavedData::new
    );

    @AutoPersist
    private long globalBuffer = 0L;

    @AutoPersist
    private final Map<UUID, Long> playerQuotas = new HashMap<>();

    public static PowerGridSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public void addEnergy(long delta) {
        this.globalBuffer += delta;
        markDirty(); // 等价于 setDirty()
    }
}
```

> **注意**：`SavedData` 没有区块与空间坐标概念，不支持 `@AutoSync` / `@AutoRerender` / `@OnClientFieldChange`；若误标同步注解会在类加载扫描期直接抛错（Fail-Fast）。

---

## 4. 嵌套托管组件（`IETManaged`）

机器内部的模块化子组件（如加热器组件、升级槽控制器、覆盖板对象）可以直接实现 `IETManaged`：

```java
public class HeaterModule implements IETManaged {
    private final ETManagedHolder holder = new ETManagedHolder(this);
    private final IETManaged parent;

    @AutoPersist
    @AutoSync
    private int temperature = 20;

    @AutoSync
    @AutoRerender
    private boolean redHot = false;

    public HeaterModule(IETManaged parent) {
        this.parent = parent;
    }

    @Override
    public ETManagedHolder getManagedHolder() {
        return holder;
    }

    @Override
    public @Nullable IETManaged getParentSyncObject() {
        return parent;
    }

    public void heatUp() {
        this.temperature += 50;
        this.redHot = this.temperature >= 500;
        // 自动向上冒泡标记父级 BlockEntity 对应的字段为脏，无需硬编码父字段名！
        markSyncDirty("temperature", "redHot");
    }
}
```
在父 `ETManagedBlockEntity` 中只需写成 `@AutoPersist @AutoSync private final HeaterModule heater = new HeaterModule(this);`，持久化、客户端增量同步、子组件自身的 `@OnClientFieldChange` 以及子组件内 `@AutoRerender` 向父方块的渲染刷新传递均自动生效。

---

## 5. 统一类型注册中心（`ETValueRegistry`）与 UI 同步互通

### 5.1 内置开箱即用类型
- **Java 基础**：8 种基本类型与包装类、`byte[]` / `int[]` / `long[]`、`String`、`UUID`、任意 `Enum<?>`（存档存枚举名防重排、网络传紧凑 VarInt 序号）、对象数组 `T[]`、泛型 `List<T>` / `Set<T>` / `Map<K, V>`（支持多层嵌套如 `Map<String, List<BlockPos>>`）。
- **MC 26.1 原版**：`CompoundTag`（自动防御性拷贝）、`Identifier`、`BlockPos`、`ChunkPos`、`GlobalPos`、`Direction`、`Vec3`、`BlockState`、`Item`、`ItemStack`（支持 `EMPTY`）、`Fluid`、`Component`。
- **NeoForge 26.1**：`FluidStack`（支持 `EMPTY`）、`ItemResource`、`FluidResource`、任意 `ValueIOSerializable`（如 `ItemStacksResourceHandler`、`FluidStacksResourceHandler`）。
- **框架组件**：任意 `IETManaged`。

### 5.2 注册自定义业务类型（一次注册，AutoManage 与 UI 两边复用）

在 Mod 初始化阶段调用 `ETValueRegistry`：

```java
// 1. 同时提供持久化 Codec 与网络 StreamCodec（推荐）
ETValueRegistry.registerCodec(MyRecipeInfo.class, MyRecipeInfo.CODEC, MyRecipeInfo.STREAM_CODEC);

// 2. 仅提供单个 Codec（网络侧自动使用 ByteBufCodecs.fromCodecWithRegistriesTrusted 兜底）
ETValueRegistry.registerCodec(MyConfigData.class, MyConfigData.CODEC);

// 3. 注册自定义注册表项
ETValueRegistry.registerRegistry(MyUpgrade.class, MY_UPGRADE_REGISTRY);

// 4. 完全自定义 IETValueTransformer 或泛型容器工厂
ETValueRegistry.register(MySpecialType.class, myTransformer);
ETValueRegistry.registerGeneric(MyBox.class, typeDecl -> new MyBoxTransformer<>(typeDecl));

// 5. （仅严格 JPMS module-info 场景需要）授权私有字段 VarHandle 访问
ETValueRegistry.registerLookup(MyStrictModuleBE.class, MethodHandles.lookup());
```

注册完成后：
- **AutoManage 字段**可直接使用 `@AutoPersist @AutoSync private MyRecipeInfo info;`（以及 `List<MyRecipeInfo>`、`Map<String, MyRecipeInfo>` 等任意泛型组合）。
- **UI 容器同步（`ETUIContext` / `ETMenu`）**可直接通过 `ctx.syncCodec(MyRecipeInfo.class)` 或 `ETValueRegistry.toSyncCodec(MyRecipeInfo.class, registries, fallback)` 获取 `ISyncCodec<MyRecipeInfo>` 用于 `SyncValue` 与 `SyncAction`：
  ```java
  var recipeSync = ctx.syncValue("recipe", SyncValue.readOnly(
      ctx.syncCodec(MyRecipeInfo.class, MyRecipeInfo.EMPTY),
      MyRecipeInfo.EMPTY,
      () -> this.info
  ));
  ```

---

## 6. 边界语义与 Fail-Fast 规则速查

1. **`final` 字段规则**：
   - 允许在支持**原地反序列化**（`IETValueTransformer#supportsInPlace() == true`）的可变容器上使用 `final`：`ValueIOSerializable`、`IETManaged`、可变 `List`（如 `ArrayList`）、可变 `Set`（如 `HashSet`/`LinkedHashSet`）、可变 `Map`（如 `HashMap`/`LinkedHashMap`），且字段必须初始化为非 `null` 实例。
   - 若在不可变类型（`int`、`String`、`BlockPos`、`ItemStack`、数组等）上使用 `final`，类扫描期会**立即抛出 `IllegalStateException`（Fail-Fast）**。
2. **`null` 值规则**：
   - **存档（`@AutoPersist`）**：值为 `null` 时跳过不写入；读档时若对应 key 不存在则保留字段当前默认初始值。
   - **同步（`@AutoSync`）**：网络流携带显式 `isNull` 标志位，完整支持从非 `null` 同步变更为 `null`，并正常触发 `@OnClientFieldChange(oldVal, null)` 与 `@AutoRerender`。
3. **父子类继承**：按**父类优先、子类在后**的顺序扫描与读写；若子类与父类声明了同名托管字段或相同持久化 key，框架会输出明确的日志警告。
