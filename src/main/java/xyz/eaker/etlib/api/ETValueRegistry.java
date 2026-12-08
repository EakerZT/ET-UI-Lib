package xyz.eaker.etlib.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.manager.IETManaged;
import xyz.eaker.etlib.manager.TypeDeclaration;
import xyz.eaker.etlib.manager.transformer.CodecValueTransformer;
import xyz.eaker.etlib.manager.transformer.EnumValueTransformer;
import xyz.eaker.etlib.manager.transformer.LazyValueTransformer;
import xyz.eaker.etlib.manager.transformer.ManagedObjectTransformer;
import xyz.eaker.etlib.manager.transformer.PrimitiveValueTransformers;
import xyz.eaker.etlib.manager.transformer.ValueIOSerializableTransformer;
import xyz.eaker.etlib.manager.transformer.collection.ListValueTransformer;
import xyz.eaker.etlib.manager.transformer.collection.MapValueTransformer;
import xyz.eaker.etlib.manager.transformer.collection.ObjectArrayValueTransformer;
import xyz.eaker.etlib.manager.transformer.collection.SetValueTransformer;
import xyz.eaker.etlib.ui.sync.ISyncCodec;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Unified thread-safe type registry serving both AutoManage ({@link IETValueTransformer})
 * and UI container synchronization ({@link ISyncCodec}).
 */
public final class ETValueRegistry {

    private static final int MAX_SYNC_PAYLOAD_BYTES = 2 * 1024 * 1024;
    private static final long MAX_TAG_BYTES = 256 * 1024;
    private static final MethodHandles.Lookup BASE_LOOKUP = MethodHandles.lookup();

    private static final Map<Class<?>, IETValueTransformer<?>> DIRECT_TRANSFORMERS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Function<TypeDeclaration, IETValueTransformer<?>>> GENERIC_FACTORIES = new ConcurrentHashMap<>();
    private static final Map<TypeDeclaration, IETValueTransformer<?>> RESOLVED_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, MethodHandles.Lookup> MODULE_LOOKUPS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, MethodHandles.Lookup> CLASS_LOOKUPS = new ConcurrentHashMap<>();

    /**
     * Bounded binary {@link CompoundTag} sync codec for UI synchronization.
     */
    public static final ISyncCodec<CompoundTag> TAG_SYNC_CODEC = new ISyncCodec<>() {
        @Override
        public void encode(DataOutputStream out, CompoundTag value) throws IOException {
            NbtIo.write(value != null ? value : new CompoundTag(), out);
        }

        @Override
        public CompoundTag decode(DataInputStream in) throws IOException {
            return NbtIo.read(in, NbtAccounter.create(MAX_TAG_BYTES));
        }
    };

    static {
        registerBuiltins();
    }

    private ETValueRegistry() {}

    private static void registerBuiltins() {
        PrimitiveValueTransformers.registerAll((clazz, transformer) -> DIRECT_TRANSFORMERS.put(clazz, transformer));

        // Java & MC value types (all MC classes registered lazily so ETValueRegistry.<clinit>
        // never triggers Minecraft ChunkStatus/Bootstrap initialization in headless unit tests)
        registerLazy(UUID.class, () -> new CodecValueTransformer<>(UUIDUtil.CODEC, UUIDUtil.STREAM_CODEC));
        registerLazy(CompoundTag.class, () -> new CodecValueTransformer<>(
                CompoundTag.CODEC, ByteBufCodecs.TRUSTED_COMPOUND_TAG, CompoundTag::copy));
        registerLazy(Identifier.class, () -> new CodecValueTransformer<>(Identifier.CODEC, Identifier.STREAM_CODEC));
        registerLazy(BlockPos.class, () -> new CodecValueTransformer<>(BlockPos.CODEC, BlockPos.STREAM_CODEC));
        registerLazy(ChunkPos.class, () -> new CodecValueTransformer<>(ChunkPos.CODEC, ChunkPos.STREAM_CODEC));
        registerLazy(GlobalPos.class, () -> new CodecValueTransformer<>(GlobalPos.CODEC, GlobalPos.STREAM_CODEC));
        registerLazy(Direction.class, () -> new CodecValueTransformer<>(Direction.CODEC, Direction.STREAM_CODEC));
        registerLazy(Vec3.class, () -> new CodecValueTransformer<>(Vec3.CODEC, Vec3.STREAM_CODEC));

        // Registry-backed MC & NeoForge types (lazily initialized so headless unit tests don't require MC bootstrap)
        registerLazy(Component.class, () -> new CodecValueTransformer<>(
                ComponentSerialization.CODEC, ComponentSerialization.TRUSTED_STREAM_CODEC));
        registerLazy(BlockState.class, () -> new CodecValueTransformer<>(
                BlockState.CODEC, ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY)));
        registerLazy(Item.class, () -> createRegistryTransformer(BuiltInRegistries.ITEM));
        registerLazy(ItemStack.class, () -> new CodecValueTransformer<>(
                ItemStack.OPTIONAL_CODEC, ItemStack.OPTIONAL_STREAM_CODEC, ItemStack::copy));
        registerLazy(Fluid.class, () -> createRegistryTransformer(BuiltInRegistries.FLUID));
        registerLazy(FluidStack.class, () -> new CodecValueTransformer<>(
                FluidStack.OPTIONAL_CODEC, FluidStack.OPTIONAL_STREAM_CODEC, FluidStack::copy));
        registerLazy(ItemResource.class, () -> new CodecValueTransformer<>(
                ItemResource.OPTIONAL_CODEC, ItemResource.STREAM_CODEC));
        registerLazy(FluidResource.class, () -> new CodecValueTransformer<>(
                FluidResource.OPTIONAL_CODEC, FluidResource.STREAM_CODEC));
    }

    private static <T> IETValueTransformer<T> createRegistryTransformer(Registry<T> registry) {
        return new CodecValueTransformer<>(registry.byNameCodec(), ByteBufCodecs.idMapper(registry));
    }

    /**
     * Registers a custom {@link IETValueTransformer} for {@code type}.
     */
    public static <T> void register(Class<T> type, IETValueTransformer<T> transformer) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(transformer, "transformer");
        DIRECT_TRANSFORMERS.put(type, transformer);
        RESOLVED_CACHE.clear();
    }

    /**
     * Registers a lazily-instantiated {@link IETValueTransformer} for {@code type}.
     */
    public static <T> void registerLazy(Class<T> type, Supplier<IETValueTransformer<T>> supplier) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(supplier, "supplier");
        register(type, new LazyValueTransformer<>(supplier));
    }

    /**
     * Registers a custom type using both a Mojang {@link Codec} and a {@link StreamCodec}.
     */
    public static <T> void registerCodec(
            Class<T> type,
            Codec<T> codec,
            StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec
    ) {
        register(type, new CodecValueTransformer<>(codec, streamCodec));
    }

    /**
     * Registers a custom type using a single Mojang {@link Codec}; network synchronization
     * automatically falls back to {@link ByteBufCodecs#fromCodecWithRegistriesTrusted(Codec)}.
     */
    public static <T> void registerCodec(Class<T> type, Codec<T> codec) {
        register(type, new CodecValueTransformer<>(codec));
    }

    /**
     * Registers a {@link Registry}-backed entry type (e.g. custom machine recipe / upgrade registry).
     */
    public static <T> void registerRegistry(Class<T> type, Registry<T> registry) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(registry, "registry");
        register(type, createRegistryTransformer(registry));
    }

    /**
     * Registers a generic transformer factory for a parameterized container type (such as {@code MyBox<T>}).
     */
    public static void registerGeneric(
            Class<?> rawType,
            Function<TypeDeclaration, IETValueTransformer<?>> factory
    ) {
        Objects.requireNonNull(rawType, "rawType");
        Objects.requireNonNull(factory, "factory");
        GENERIC_FACTORIES.put(rawType, factory);
        RESOLVED_CACHE.clear();
    }

    /**
     * Registers a {@link MethodHandles.Lookup} from a downstream strict JPMS module so AutoManage
     * can build {@code VarHandle}s and {@code MethodHandle}s for private fields/methods in that class/package.
     */
    public static void registerLookup(Class<?> targetClass, MethodHandles.Lookup lookup) {
        Objects.requireNonNull(targetClass, "targetClass");
        Objects.requireNonNull(lookup, "lookup");
        CLASS_LOOKUPS.put(targetClass, lookup);
        String pkg = targetClass.getPackageName();
        if (!pkg.isEmpty()) {
            MODULE_LOOKUPS.put(targetClass.getModule().getName() + ":" + pkg, lookup);
        }
    }

    /**
     * Resolves a private-capable {@link MethodHandles.Lookup} for {@code targetClass}.
     */
    public static MethodHandles.Lookup lookupFor(Class<?> targetClass) {
        MethodHandles.Lookup direct = CLASS_LOOKUPS.get(targetClass);
        if (direct != null) {
            try {
                return MethodHandles.privateLookupIn(targetClass, direct);
            } catch (IllegalAccessException ignored) {
                return direct;
            }
        }
        String key = targetClass.getModule().getName() + ":" + targetClass.getPackageName();
        MethodHandles.Lookup pkgLookup = MODULE_LOOKUPS.get(key);
        if (pkgLookup != null) {
            try {
                return MethodHandles.privateLookupIn(targetClass, pkgLookup);
            } catch (IllegalAccessException ignored) {
            }
        }
        try {
            return MethodHandles.privateLookupIn(targetClass, BASE_LOOKUP);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(
                    "Cannot obtain private MethodHandles.Lookup for " + targetClass.getName()
                            + ". Either open the package to etlib or call ETValueRegistry.registerLookup("
                            + targetClass.getSimpleName() + ".class, MethodHandles.lookup()) during mod init.",
                    e
            );
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> @Nullable IETValueTransformer<T> get(Class<T> type) {
        return (IETValueTransformer<T>) get(TypeDeclaration.of(type));
    }

    public static @Nullable IETValueTransformer<?> get(Type type) {
        return get(TypeDeclaration.of(type));
    }

    public static @Nullable IETValueTransformer<?> get(TypeDeclaration declaration) {
        Objects.requireNonNull(declaration, "declaration");
        IETValueTransformer<?> cached = RESOLVED_CACHE.get(declaration);
        if (cached != null) {
            return cached;
        }
        IETValueTransformer<?> resolved = resolve(declaration);
        if (resolved != null) {
            RESOLVED_CACHE.putIfAbsent(declaration, resolved);
        }
        return resolved;
    }

    public static IETValueTransformer<?> getOrThrow(TypeDeclaration declaration) {
        IETValueTransformer<?> transformer = get(declaration);
        if (transformer == null) {
            throw new IllegalArgumentException(
                    "No IETValueTransformer registered or derivable for type: " + declaration);
        }
        return transformer;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static @Nullable IETValueTransformer<?> resolve(TypeDeclaration declaration) {
        Class<?> raw = declaration.rawClass();

        // 1. Direct match (when unparameterized, or exact raw registration without custom generic factory)
        if (declaration.typeArguments().isEmpty()) {
            IETValueTransformer<?> direct = DIRECT_TRANSFORMERS.get(raw);
            if (direct != null) {
                return direct;
            }
        }

        // 2. User-registered generic factory
        Function<TypeDeclaration, IETValueTransformer<?>> genericFactory = GENERIC_FACTORIES.get(raw);
        if (genericFactory != null) {
            return genericFactory.apply(declaration);
        }

        // 3. Direct match even if parameterized
        IETValueTransformer<?> direct = DIRECT_TRANSFORMERS.get(raw);
        if (direct != null) {
            return direct;
        }

        // 4. Object arrays T[]
        if (declaration.isArray()) {
            TypeDeclaration compDecl = declaration.componentType();
            if (compDecl == null || compDecl.rawClass().isPrimitive()) {
                return null;
            }
            IETValueTransformer<?> elemTransformer = get(compDecl);
            if (elemTransformer == null) {
                return null;
            }
            return new ObjectArrayValueTransformer(compDecl.rawClass(), elemTransformer);
        }

        // 5. Built-in collections: List, Set, Map
        if (raw == List.class || raw == ArrayList.class) {
            TypeDeclaration elemDecl = declaration.typeArgumentOrObject(0);
            if (elemDecl.rawClass() == Object.class) {
                return null;
            }
            IETValueTransformer<?> elemTransformer = get(elemDecl);
            return elemTransformer != null ? new ListValueTransformer(elemTransformer) : null;
        }
        if (raw == Set.class || raw == HashSet.class || raw == LinkedHashSet.class) {
            TypeDeclaration elemDecl = declaration.typeArgumentOrObject(0);
            if (elemDecl.rawClass() == Object.class) {
                return null;
            }
            IETValueTransformer<?> elemTransformer = get(elemDecl);
            return elemTransformer != null ? new SetValueTransformer(elemTransformer) : null;
        }
        if (raw == Map.class || raw == HashMap.class || raw == LinkedHashMap.class) {
            TypeDeclaration keyDecl = declaration.typeArgumentOrObject(0);
            TypeDeclaration valDecl = declaration.typeArgumentOrObject(1);
            if (keyDecl.rawClass() == Object.class || valDecl.rawClass() == Object.class) {
                return null;
            }
            IETValueTransformer<?> keyTransformer = get(keyDecl);
            IETValueTransformer<?> valTransformer = get(valDecl);
            return (keyTransformer != null && valTransformer != null)
                    ? new MapValueTransformer(keyTransformer, valTransformer)
                    : null;
        }

        // 6. Enums (including constant-specific anonymous enum subclasses)
        if (Enum.class.isAssignableFrom(raw) && raw != Enum.class) {
            Class<?> enumClass = raw.isEnum() ? raw : raw.getSuperclass();
            return new EnumValueTransformer((Class<? extends Enum>) enumClass);
        }

        // 7. Nested IETManaged components
        if (IETManaged.class.isAssignableFrom(raw)) {
            return new ManagedObjectTransformer((Class<? extends IETManaged>) raw);
        }

        // 8. NeoForge 26.1 ValueIOSerializable (ItemStacksResourceHandler, FluidStacksResourceHandler, etc.)
        if (ValueIOSerializable.class.isAssignableFrom(raw)) {
            return new ValueIOSerializableTransformer((Class<? extends ValueIOSerializable>) raw);
        }

        // 9. Assignable interface/superclass match (e.g. Component implementations like MutableComponent)
        for (Map.Entry<Class<?>, IETValueTransformer<?>> entry : DIRECT_TRANSFORMERS.entrySet()) {
            Class<?> registeredType = entry.getKey();
            if (!registeredType.isPrimitive() && registeredType != Object.class && registeredType.isAssignableFrom(raw)) {
                return entry.getValue();
            }
        }

        return null;
    }

    // --- UI Sync (ISyncCodec) Bridge ---

    /**
     * Bridges any registered or built-in type in {@link ETValueRegistry} into a UI {@link ISyncCodec}.
     */
    public static <T> ISyncCodec<T> toSyncCodec(Class<T> type, HolderLookup.@Nullable Provider registries) {
        return toSyncCodec(type, registries, null);
    }

    /**
     * Bridges any registered or built-in type in {@link ETValueRegistry} into a UI {@link ISyncCodec},
     * returning {@code fallbackValue} when the value is {@code null} or if a malformed payload arrives.
     */
    @SuppressWarnings("unchecked")
    public static <T> ISyncCodec<T> toSyncCodec(
            Class<T> type,
            HolderLookup.@Nullable Provider registries,
            @Nullable T fallbackValue
    ) {
        return (ISyncCodec<T>) toSyncCodec((Type) Objects.requireNonNull(type, "type"), registries, fallbackValue);
    }

    /**
     * Bridges any generic {@link Type} (e.g. via anonymous type token) into a UI {@link ISyncCodec}.
     */
    @SuppressWarnings("unchecked")
    public static <T> ISyncCodec<T> toSyncCodec(
            Type type,
            HolderLookup.@Nullable Provider registries,
            @Nullable T fallbackValue
    ) {
        IETValueTransformer<T> transformer = (IETValueTransformer<T>) getOrThrow(TypeDeclaration.of(type));
        RegistryAccess registryAccess = registries instanceof RegistryAccess ra ? ra : RegistryAccess.EMPTY;

        return new ISyncCodec<>() {
            @Override
            public void encode(DataOutputStream out, @Nullable T value) throws IOException {
                if (value == null) {
                    out.writeBoolean(true);
                    return;
                }
                out.writeBoolean(false);
                ByteBuf rawBuf = Unpooled.buffer();
                try {
                    RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(rawBuf, registryAccess);
                    transformer.writePacket(buf, value);
                    int len = rawBuf.readableBytes();
                    out.writeInt(len);
                    rawBuf.readBytes(out, len);
                } finally {
                    rawBuf.release();
                }
            }

            @Override
            public @Nullable T decode(DataInputStream in) {
                try {
                    boolean isNull = in.readBoolean();
                    if (isNull) {
                        return fallbackValue;
                    }
                    int len = in.readInt();
                    if (len < 0 || len > MAX_SYNC_PAYLOAD_BYTES) {
                        return fallbackValue;
                    }
                    byte[] bytes = in.readNBytes(len);
                    if (bytes.length != len) {
                        return fallbackValue;
                    }
                    ByteBuf rawBuf = Unpooled.wrappedBuffer(bytes);
                    try {
                        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(rawBuf, registryAccess);
                        T decoded = transformer.readPacket(buf, null);
                        return decoded != null ? decoded : fallbackValue;
                    } finally {
                        rawBuf.release();
                    }
                } catch (IOException | RuntimeException malformed) {
                    return fallbackValue;
                }
            }
        };
    }

    /**
     * Wraps an ad-hoc Mojang {@link Codec} as a UI {@link ISyncCodec} without requiring global registration.
     */
    public static <T> ISyncCodec<T> codecSync(Codec<T> codec, HolderLookup.Provider registries) {
        return codecSync(codec, registries, null);
    }

    /**
     * Wraps an ad-hoc Mojang {@link Codec} as a UI {@link ISyncCodec} with {@code fallbackValue}.
     */
    public static <T> ISyncCodec<T> codecSync(Codec<T> codec, HolderLookup.Provider registries, @Nullable T fallbackValue) {
        Objects.requireNonNull(codec, "codec");
        Objects.requireNonNull(registries, "registries");
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        return new ISyncCodec<>() {
            @Override
            public void encode(DataOutputStream out, @Nullable T value) throws IOException {
                CompoundTag wrapper = new CompoundTag();
                if (value != null) {
                    wrapper.put("v", codec.encodeStart(ops, value).getOrThrow());
                }
                TAG_SYNC_CODEC.encode(out, wrapper);
            }

            @Override
            public @Nullable T decode(DataInputStream in) {
                try {
                    Tag raw = TAG_SYNC_CODEC.decode(in).get("v");
                    if (raw == null) {
                        return fallbackValue;
                    }
                    return codec.parse(ops, raw).result().orElse(fallbackValue);
                } catch (IOException | RuntimeException malformed) {
                    return fallbackValue;
                }
            }
        };
    }
}
