# 可插拔搜索算法分发与倒排索引指南（`ETSearch`）

`etlib` 内置一套面向 **MC 26.1.2 / NeoForge** 的**可插拔搜索算法分发引擎**（设计思路参考 Just Enough Characters，并将 JEI 的 1~3-gram 倒排子串索引纳入默认实现）：

- **统一分发门面**：下游模组（如物品/配方查看器 `jiv`、各类列表筛选 UI 等）只需调用 `ETSearch`，即可自动获得当前活跃搜索算法（如默认子串搜索、`et-pinyin` 拼音搜索等）的能力，无需硬编码适配各搜索模组。
- **内置高性能倒排索引**：默认提供 `BakedSubstringIndex`（1~3-gram UTF-16 倒排表），支持两阶段构建（`put -> build`）与运行期增量写入。
- **MC 原版自动接入**：通过客户端 Mixin 拦截原版 `SearchTree#plainText`，让创造模式物品栏、配方书等原版搜索自动走当前活跃的搜索算法。
- **开放下游注册**：第三方搜索算法模组（例如 `et-pinyin`）可通过 `ETSearchRegistry` 注册自定义 `IETSearchProvider`，按优先级自动接管，并在配置变更时通知全链路刷新缓存。

---

## 1. 核心 API 一览（`xyz.eaker.etlib.api.search`）

| 类型 | 角色说明 |
| :--- | :--- |
| **`ETSearch`** | 下游消费方的静态门面。提供 `contains` / `containsIgnoreCase` / `matches` 无状态匹配，以及 `createStorageBuilder` / `createStorage` / `storageBuilderFactory` 索引构建入口。 |
| **`ETSearchRegistry`** | 搜索提供者注册表。管理 `IETSearchProvider` 的注册、优先级裁决、手动首选覆盖（`setPreferredProvider`）与变更监听（`addChangeListener` / `notifyChanged`）。 |
| **`IETSearchProvider`** | 搜索算法提供者接口。统一封装**无状态字符串匹配**（小数据/动态 UI）与**索引式存储工厂**（`storageBuilderFactory()`，适合大数据集）。 |
| **`IETSearchStorage<T>`** | 单 token 索引存储接口。提供 `getSearchResults(token, consumer)`、`getAllElements(consumer)`、运行期 `put(key, value)` 与诊断 `statistics()`。 |
| **`IETSearchStorageBuilder<T>`** | 两阶段索引构建器（`put(key, value)` → `build()`），便于烘焙型倒排索引或后缀结构对初始数据集进行预处理与压缩。 |
| **`IETSearchStorageBuilderFactory`** | 创建 `IETSearchStorageBuilder<T>` 的工厂，支持传入可选逻辑索引 ID（如 `"unprefixed"`、`"tooltips"`、`"tags"`）。 |
| **`IETSearchStorageFactory`** | 面向无需单独 bake/build 阶段的实时索引存储工厂，可通过 `asBuilderFactory()` 一键适配为 `IETSearchStorageBuilderFactory`。 |

---

## 2. 下游消费方使用指南

### 2.1 轻量无状态匹配

适用于候选集较小、动态文本过滤或无需常驻索引的 UI 场景（例如配置项搜索框、下拉菜单过滤）：

```java
import xyz.eaker.etlib.api.search.ETSearch;

// 区分大小写包含匹配
boolean hit = ETSearch.contains(displayName, query);

// 忽略大小写包含匹配（常用）
boolean hitIgnoreCase = ETSearch.containsIgnoreCase(displayName, query);

// 整串匹配
boolean exact = ETSearch.matches(displayName, query);
```

### 2.2 大数据集两阶段索引存储

适用于物品表、配方表、Tooltip 全文搜索等高频查询场景。索引存储只负责**单个 token** 的匹配；分词、前缀（如 `@mod`、`#tag`、`$`）、布尔组合等语法由上层业务自行处理：

```java
import xyz.eaker.etlib.api.search.ETSearch;
import xyz.eaker.etlib.api.search.IETSearchStorage;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilder;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

// 1. 构建阶段（可传入逻辑索引 ID，用于日志/诊断或提供者提示）
IETSearchStorageBuilder<ItemStack> builder = ETSearch.createStorageBuilder("unprefixed");
for (ItemStack stack : allItems) {
    builder.put(stack.getHoverName().getString().toLowerCase(Locale.ROOT), stack);
}
IETSearchStorage<ItemStack> storage = builder.build();

// 2. 查询阶段（consumer 可能被回调多次，建议按引用或业务键去重）
Set<ItemStack> matched = Collections.newSetFromMap(new IdentityHashMap<>());
storage.getSearchResults(token.toLowerCase(Locale.ROOT), matched::addAll);

// 3. 运行时增量追加（build 之后仍可动态写入）
storage.put("dynamic item", extraStack);
```

如果你的框架需要持有一个**可复用、始终指向当前活跃提供者**的构建器工厂，可直接引用：

```java
IETSearchStorageBuilderFactory factory = ETSearch.storageBuilderFactory();
IETSearchStorageBuilder<MyEntry> builder = factory.create("tooltips");
```

### 2.3 监听搜索算法与配置变更

当新的搜索算法注册/注销、首选提供者切换，或算法内部配置变更（例如 `et-pinyin` 切换全拼/双拼或模糊音开关）时，`ETSearchRegistry` 会触发所有监听器。下游若持有自建的 `IETSearchStorage` 或查询结果缓存，应订阅变更以失效/重建索引：

```java
import xyz.eaker.etlib.api.search.ETSearchRegistry;

// 返回值为取消订阅句柄，请在 UI / 宿主销毁时调用以防泄漏
Runnable unsubscribe = ETSearchRegistry.addChangeListener(() -> {
    this.searchCache.clear();
    this.rebuildIndexes();
});

// 销毁时：
unsubscribe.run();
```

---

## 3. 注册自定义搜索算法（以 `et-pinyin` 为例）

第三方模组可以通过实现 `IETSearchProvider` 并向 `ETSearchRegistry` 注册，将新的搜索算法透明地分发给原版搜索树与所有接入 `ETSearch` 的下游模组。

### 3.1 优先级与激活规则

- `etlib` 默认内置 `ETSearchRegistry.DEFAULT_PROVIDER_ID`（`etlib:default`），优先级为 `ETSearchRegistry.DEFAULT_PRIORITY`（`0`），**不可注销**。
- `ETSearchRegistry.register(id, priority, provider)` 中 `priority` 越大优先级越高；同优先级时**后注册者胜出**。例如 `et-pinyin` 可使用 `100` 等高于 `0` 的优先级，安装后即可自动接管。
- 可通过 `ETSearchRegistry.setPreferredProvider(id)` 显式指定某个已注册提供者，临时覆盖优先级排序；传入 `null` 恢复自动优先级选择。

### 3.2 实现与注册示例

```java
import net.minecraft.resources.Identifier;
import xyz.eaker.etlib.api.search.ETSearchRegistry;
import xyz.eaker.etlib.api.search.IETSearchProvider;
import xyz.eaker.etlib.api.search.IETSearchStorage;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilderFactory;
import xyz.eaker.etlib.api.search.IETSearchStorageFactory;

public final class PinyinSearchProvider implements IETSearchProvider {

    public static final Identifier ID = Identifier.fromNamespaceAndPath("et_pinyin", "pinyin");

    // 若索引结构不需要单独的 build/bake 阶段，可使用 IETSearchStorageFactory.asBuilderFactory() 适配
    private final IETSearchStorageBuilderFactory storageBuilderFactory =
            ((IETSearchStorageFactory) PinyinSearchStorage::new).asBuilderFactory();

    @Override
    public boolean contains(String target, String query) {
        return PinyinMatcher.contains(target, query);
    }

    @Override
    public boolean matches(String target, String query) {
        return PinyinMatcher.matches(target, query);
    }

    @Override
    public IETSearchStorageBuilderFactory storageBuilderFactory() {
        return storageBuilderFactory;
    }
}
```

在模组客户端初始化阶段完成注册：

```java
ETSearchRegistry.register(PinyinSearchProvider.ID, 100, new PinyinSearchProvider());
```

当用户在配置界面修改拼音方案（如全拼 / 小鹤双拼 / 模糊音等）时，主动通知所有下游刷新缓存：

```java
ETSearchRegistry.notifyChanged();
```

---

## 4. 内置默认实现与倒排索引

默认提供者为 `xyz.eaker.etlib.search.ETDefaultSearchProvider`（`etlib:default`）：

- **无状态匹配**：`contains` 直接使用 `String#contains`，`containsIgnoreCase` 按 `Locale.ROOT` 转小写后匹配，`matches` 使用 `String#equals`。
- **倒排子串索引（`BakedSubstringIndex`）**：
  - 引入自 JEI 的不可变 1~3-gram UTF-16 子串倒排索引。
  - 构建阶段为每个 key 提取长度 1、2、3 的唯一字符片段，编码为 64 位 `long`（高 16 位存长度，低 48 位存最多 3 个 `char`），存入 fastutil `Long2ObjectOpenHashMap<int[]>` 倒排表。
  - 查询长度 `1..3` 直接精确查倒排表；查询长度 `> 3` 时按**最短倒排表优先**求交集，再对候选条目做 `String#contains` 精确校验。
  - 若同一对象实例绑定了多个 key，自动通过 `IdentityHashMap` 按引用去重。
- **运行期增量写入（`BakedSubstringIndexSearchStorage`）**：
  - `build()` 冻结的初始大数据集由不可变 `BakedSubstringIndex` 承接；
  - `build()` 之后通过 `storage.put(key, value)` 动态写入的数据进入惰性线程安全溢出列表 `runtimeEntries`，查询与 `getAllElements` 时合并返回；
  - `statistics()` 会输出逻辑索引 ID、倒排条目/gram 数量及 `runtimeEntries` 数量，便于性能排查。

---

## 5. MC 原版搜索树接入（`SearchTreeMixin`）

`etlib` 通过客户端 Mixin（`xyz.eaker.etlib.mixin.SearchTreeMixin`，注册于 `etlib.mixins.json`）在 `net.minecraft.client.searchtree.SearchTree#plainText` 入口处拦截原版搜索树构建（覆盖创造模式物品栏搜索、配方书搜索等）：

1. 当输入 `elements` 为空时直接放行原版逻辑。
2. 非空时通过 `ETSearch.createStorageBuilder("vanilla:search_tree")` 构建索引，并将 `idGetter` 提取的非空字符串按 `Locale.ROOT` 统一转小写写入。
3. 查询时：
   - 空查询返回 `storage.getAllElements(...)` 的引用去重列表；
   - 非空查询按 `Locale.ROOT` 转小写后调用 `storage.getSearchResults(...)`，同样以 `IdentityHashMap` 去重并保持遍历顺序返回。

> **提示**：由于原版 `SearchTree` 在构建时绑定当下活跃的 `IETSearchProvider`，自定义搜索算法模组（如 `et-pinyin`）应在客户端早期初始化阶段（原版搜索树构建之前）完成 `ETSearchRegistry.register(...)`。
