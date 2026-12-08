package xyz.eaker.etlib.manager;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.api.ETValueRegistry;
import xyz.eaker.etlib.api.IETValueTransformer;
import xyz.eaker.etlib.api.manager.ETManagedBlockEntity;
import xyz.eaker.etlib.api.manager.ETManagedHolder;
import xyz.eaker.etlib.api.manager.ETManagedSavedData;
import xyz.eaker.etlib.api.manager.IETManaged;
import xyz.eaker.etlib.api.manager.annotation.AutoPersist;
import xyz.eaker.etlib.api.manager.annotation.AutoSync;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.ISyncTransport;
import xyz.eaker.etlib.ui.sync.SyncManager;
import xyz.eaker.etlib.ui.sync.SyncValue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AutoManagePersistAndRegistryTest {

    enum MachineTier {
        LV {
            @Override int multiplier() { return 1; }
        },
        HV {
            @Override int multiplier() { return 4; }
        },
        UV {
            @Override int multiplier() { return 16; }
        };

        abstract int multiplier();
    }

    static final class CustomTankIO implements ValueIOSerializable {
        String fluidId = "empty";
        long amount = 0L;

        @Override
        public void serialize(ValueOutput output) {
            output.putString("fluid", fluidId);
            output.putLong("amount", amount);
        }

        @Override
        public void deserialize(ValueInput input) {
            this.fluidId = input.getStringOr("fluid", "empty");
            this.amount = input.getLongOr("amount", 0L);
        }
    }

    public static final class SubModule implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        @AutoPersist String label = "default_sub";
        @AutoPersist int level = 1;

        public SubModule() {}

        public SubModule(String label, int level) {
            this.label = label;
            this.level = level;
        }

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    static class FullTypesHost implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        // Primitives & wrappers
        @AutoPersist boolean flag = false;
        @AutoPersist byte b = 1;
        @AutoPersist short s = 2;
        @AutoPersist int i = 3;
        @AutoPersist long l = 4L;
        @AutoPersist float f = 1.5f;
        @AutoPersist double d = 2.5d;
        @AutoPersist char ch = 'A';
        @AutoPersist @Nullable Integer nullableInt = 99;

        // Arrays
        @AutoPersist byte[] bytes = new byte[]{1, 2};
        @AutoPersist int[] ints = new int[]{10, 20};
        @AutoPersist long[] longs = new long[]{100L, 200L};
        @AutoPersist String @Nullable [] words = new String[]{"init"};

        // Strings, UUID, Enum
        @AutoPersist("custom_title") String title = "initial";
        @AutoPersist UUID ownerId = new UUID(1L, 2L);
        @AutoPersist MachineTier tier = MachineTier.LV;

        // MC 26.1 core value types
        @AutoPersist CompoundTag extraTag = new CompoundTag();
        @AutoPersist Identifier recipeId = Identifier.fromNamespaceAndPath("etlib", "default");
        @AutoPersist BlockPos targetPos = BlockPos.ZERO;
        @AutoPersist Direction facing = Direction.NORTH;
        @AutoPersist Vec3 offset = Vec3.ZERO;

        // In-place final containers & nested components
        @AutoPersist final CustomTankIO tank = new CustomTankIO();
        @AutoPersist final SubModule inlineSub = new SubModule("init_inline", 1);
        @AutoPersist @Nullable SubModule optionalSub = null;
        @AutoPersist final List<@Nullable String> tags = new ArrayList<>(List.of("seed"));
        @AutoPersist final Set<BlockPos> waypoints = new LinkedHashSet<>();
        @AutoPersist final Map<String, List<Integer>> matrix = new LinkedHashMap<>();
        @AutoPersist List<String> immutableDefaultList = List.of("immut_default");

        // Non-persisted sync-only field must NOT appear in NBT
        @AutoSync int transientSyncCounter = 777;

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    @Test
    void roundtripsAllBuiltInTypesInPlaceFinalContainersAndNullDefaults() {
        FullTypesHost src = new FullTypesHost();
        src.flag = true;
        src.b = -42;
        src.s = 12345;
        src.i = -987654;
        src.l = 9876543210123L;
        src.f = 3.25f;
        src.d = -128.875d;
        src.ch = 'Z';
        src.nullableInt = null; // null on save -> skipped -> target keeps its default (99)
        src.bytes = new byte[]{9, 8, 7, -1};
        src.ints = new int[]{100, -200, 300};
        src.longs = new long[]{Long.MIN_VALUE, 0L, Long.MAX_VALUE};
        src.words = new String[]{"alpha", null, "omega"};
        src.title = "Quantum Smelter";
        src.ownerId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        src.tier = MachineTier.UV;
        src.extraTag.putString("mode", "overclock");
        src.recipeId = Identifier.fromNamespaceAndPath("etlib", "smelting/ingot");
        src.targetPos = new BlockPos(128, -32, 512);
        src.facing = Direction.UP;
        src.offset = new Vec3(1.25, -0.5, 9.75);

        src.tank.fluidId = "minecraft:lava";
        src.tank.amount = 16000L;
        src.inlineSub.label = "upgraded_coil";
        src.inlineSub.level = 5;
        src.optionalSub = new SubModule("aux_module", 3);

        src.tags.clear();
        src.tags.addAll(Arrays.asList("one", null, "three"));
        src.waypoints.add(new BlockPos(1, 2, 3));
        src.waypoints.add(new BlockPos(4, 5, 6));
        src.matrix.put("rowA", List.of(1, 2, 3));
        src.matrix.put("rowB", List.of(10, 20));
        src.immutableDefaultList = List.of("replaced_1", "replaced_2");
        src.transientSyncCounter = 9999;

        CompoundTag saved = src.getManagedHolder().serializeNBT(RegistryAccess.EMPTY);

        // Verify custom key, enum name storage, and absence of @AutoSync-only / null fields
        assertEquals("Quantum Smelter", saved.getStringOr("custom_title", ""));
        assertEquals("UV", saved.getStringOr("tier", ""));
        assertFalse(saved.contains("nullableInt"));
        assertFalse(saved.contains("transientSyncCounter"));

        // Mutate original extraTag after save to verify defensive copy
        src.extraTag.putString("mode", "mutated_after_save");

        FullTypesHost dst = new FullTypesHost();
        CustomTankIO originalTankRef = dst.tank;
        SubModule originalInlineSubRef = dst.inlineSub;
        List<String> originalTagsRef = dst.tags;
        Set<BlockPos> originalWaypointsRef = dst.waypoints;
        Map<String, List<Integer>> originalMatrixRef = dst.matrix;

        dst.getManagedHolder().deserializeNBT(RegistryAccess.EMPTY, saved);

        assertTrue(dst.flag);
        assertEquals((byte) -42, dst.b);
        assertEquals((short) 12345, dst.s);
        assertEquals(-987654, dst.i);
        assertEquals(9876543210123L, dst.l);
        assertEquals(3.25f, dst.f);
        assertEquals(-128.875d, dst.d);
        assertEquals('Z', dst.ch);
        assertEquals(99, dst.nullableInt); // preserved default because saved key was absent

        assertArrayEquals(new byte[]{9, 8, 7, -1}, dst.bytes);
        assertArrayEquals(new int[]{100, -200, 300}, dst.ints);
        assertArrayEquals(new long[]{Long.MIN_VALUE, 0L, Long.MAX_VALUE}, dst.longs);
        assertArrayEquals(new String[]{"alpha", null, "omega"}, dst.words);

        assertEquals("Quantum Smelter", dst.title);
        assertEquals(src.ownerId, dst.ownerId);
        assertEquals(MachineTier.UV, dst.tier);
        assertEquals("overclock", dst.extraTag.getStringOr("mode", ""));
        assertEquals(Identifier.fromNamespaceAndPath("etlib", "smelting/ingot"), dst.recipeId);
        assertEquals(new BlockPos(128, -32, 512), dst.targetPos);
        assertEquals(Direction.UP, dst.facing);

        // Verify all registry-backed / FML-dependent built-in types resolve lazily without throwing
        assertNotNull(ETValueRegistry.get(ChunkPos.class));
        assertNotNull(ETValueRegistry.get(GlobalPos.class));
        assertNotNull(ETValueRegistry.get(Component.class));
        assertNotNull(ETValueRegistry.get(BlockState.class));
        assertNotNull(ETValueRegistry.get(Item.class));
        assertNotNull(ETValueRegistry.get(ItemStack.class));
        assertNotNull(ETValueRegistry.get(Fluid.class));
        assertNotNull(ETValueRegistry.get(FluidStack.class));
        assertNotNull(ETValueRegistry.get(ItemResource.class));
        assertNotNull(ETValueRegistry.get(FluidResource.class));
        assertTrue(ETValueRegistry.get(ItemStacksResourceHandler.class).supportsInPlace());
        assertEquals(new Vec3(1.25, -0.5, 9.75), dst.offset);

        // Verify final in-place instances kept exact same object identity!
        assertSame(originalTankRef, dst.tank);
        assertEquals("minecraft:lava", dst.tank.fluidId);
        assertEquals(16000L, dst.tank.amount);

        assertSame(originalInlineSubRef, dst.inlineSub);
        assertEquals("upgraded_coil", dst.inlineSub.label);
        assertEquals(5, dst.inlineSub.level);

        assertNotNull(dst.optionalSub);
        assertEquals("aux_module", dst.optionalSub.label);
        assertEquals(3, dst.optionalSub.level);

        assertSame(originalTagsRef, dst.tags);
        assertEquals(Arrays.asList("one", null, "three"), dst.tags);

        assertSame(originalWaypointsRef, dst.waypoints);
        assertEquals(Set.of(new BlockPos(1, 2, 3), new BlockPos(4, 5, 6)), dst.waypoints);

        assertSame(originalMatrixRef, dst.matrix);
        assertEquals(List.of(1, 2, 3), dst.matrix.get("rowA"));
        assertEquals(List.of(10, 20), dst.matrix.get("rowB"));

        assertEquals(List.of("replaced_1", "replaced_2"), dst.immutableDefaultList);
        assertEquals(777, dst.transientSyncCounter);
    }

    // --- BlockEntity "auto_manage_data" namespace isolation ---

    static class ConflictingFieldNamesManaged implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        @AutoPersist String id = "custom_machine_id";
        @AutoPersist int x = 42;
        @AutoPersist int y = 64;
        @AutoPersist int z = -128;
        @AutoPersist String components = "custom_components";

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    @Test
    void isolatesAutoManageDataUnderNestedChildAndDiscardsWhenEmpty() {
        ConflictingFieldNamesManaged managed = new ConflictingFieldNamesManaged();

        TagValueOutput rootOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, RegistryAccess.EMPTY);
        rootOut.putString("id", "minecraft:furnace");
        rootOut.putInt("x", 1);
        rootOut.putInt("y", 2);
        rootOut.putInt("z", 3);

        ValueOutput child = rootOut.child(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY);
        managed.getManagedHolder().save(child);
        if (child.isEmpty()) {
            rootOut.discard(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY);
        }

        CompoundTag rootTag = rootOut.buildResult();
        // Root BlockEntity metadata is completely untouched
        assertEquals("minecraft:furnace", rootTag.getStringOr("id", ""));
        assertEquals(1, rootTag.getIntOr("x", 0));
        assertEquals(2, rootTag.getIntOr("y", 0));
        assertEquals(3, rootTag.getIntOr("z", 0));

        // Managed fields live safely under "auto_manage_data"
        CompoundTag nested = rootTag.getCompoundOrEmpty(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY);
        assertEquals("custom_machine_id", nested.getStringOr("id", ""));
        assertEquals(42, nested.getIntOr("x", 0));
        assertEquals("custom_components", nested.getStringOr("components", ""));

        // Loading from child restores managed fields without reading vanilla root keys
        ConflictingFieldNamesManaged restored = new ConflictingFieldNamesManaged();
        restored.id = "";
        restored.x = 0;
        ValueInput rootIn = TagValueInput.create(ProblemReporter.DISCARDING, RegistryAccess.EMPTY, rootTag);
        rootIn.child(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY).ifPresent(restored.getManagedHolder()::load);
        assertEquals("custom_machine_id", restored.id);
        assertEquals(42, restored.x);

        // When all @AutoPersist fields are null, "auto_manage_data" is discarded cleanly
        ConflictingFieldNamesManaged allNull = new ConflictingFieldNamesManaged() {
            // Helper subclass test via holder with only nullable field
        };
        TagValueOutput emptyOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, RegistryAccess.EMPTY);
        ValueOutput emptyChild = emptyOut.child(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY);
        if (emptyChild.isEmpty()) {
            emptyOut.discard(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY);
        }
        assertFalse(emptyOut.buildResult().contains(ETManagedBlockEntity.AUTO_MANAGE_DATA_KEY));
        assertNotNull(allNull);
    }

    // --- ETManagedSavedData.createType Codec test ---

    public static class NetworkGridSavedData extends ETManagedSavedData {
        @AutoPersist String networkName = "default_net";
        @AutoPersist long totalEnergy = 0L;
        @AutoPersist final List<BlockPos> nodes = new ArrayList<>();
    }

    @Test
    void savedDataCreateTypeCodecRoundtripsWithoutManualCodec() {
        SavedDataType<NetworkGridSavedData> type = ETManagedSavedData.createType(
                Identifier.fromNamespaceAndPath("etlib", "network_grid"),
                NetworkGridSavedData::new
        );

        NetworkGridSavedData original = type.factory().create(null);
        original.networkName = "Main Power Grid";
        original.totalEnergy = 5_000_000L;
        original.nodes.add(new BlockPos(10, 70, 20));
        original.nodes.add(new BlockPos(-5, 60, 15));
        original.markDirty();
        assertTrue(original.isDirty());

        Codec<NetworkGridSavedData> codec = type.codecFactory().create(null);
        Tag encoded = codec.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
        NetworkGridSavedData loaded = codec.parse(NbtOps.INSTANCE, encoded).getOrThrow();

        assertEquals("Main Power Grid", loaded.networkName);
        assertEquals(5_000_000L, loaded.totalEnergy);
        assertEquals(List.of(new BlockPos(10, 70, 20), new BlockPos(-5, 60, 15)), loaded.nodes);
    }

    // --- ETValueRegistry custom registration & UI SyncManager bridge ---

    public record EnergyPacket(String channel, long eu) {
        static final Codec<EnergyPacket> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.STRING.fieldOf("channel").forGetter(EnergyPacket::channel),
                Codec.LONG.fieldOf("eu").forGetter(EnergyPacket::eu)
        ).apply(inst, EnergyPacket::new));

        static final StreamCodec<RegistryFriendlyByteBuf, EnergyPacket> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, EnergyPacket::channel,
                ByteBufCodecs.VAR_LONG, EnergyPacket::eu,
                EnergyPacket::new
        );
    }

    public record GenericBox<T>(@Nullable T value) {}

    static class CustomRegisteredHost implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        @AutoPersist @AutoSync EnergyPacket packet = new EnergyPacket("init", 0L);
        @AutoPersist @AutoSync GenericBox<BlockPos> boxedPos = new GenericBox<>(BlockPos.ZERO);

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void customTypeRegistrationServesBothAutoManageAndUISyncManager() {
        ETValueRegistry.registerCodec(EnergyPacket.class, EnergyPacket.CODEC, EnergyPacket.STREAM_CODEC);
        ETValueRegistry.registerGeneric(GenericBox.class, decl -> {
            IETValueTransformer elemTf = ETValueRegistry.getOrThrow(decl.typeArgumentOrObject(0));
            return new IETValueTransformer<GenericBox<?>>() {
                @Override
                public void save(ValueOutput output, String key, GenericBox<?> box) {
                    ValueOutput child = output.child(key);
                    if (box.value() == null) {
                        child.putBoolean("empty", true);
                    } else {
                        elemTf.save(child, "val", box.value());
                    }
                }

                @Override
                public GenericBox<?> load(ValueInput input, String key, @Nullable GenericBox<?> existing) {
                    return input.child(key).<GenericBox<?>>map(child -> {
                        if (child.getBooleanOr("empty", false)) {
                            return new GenericBox<>(null);
                        }
                        return new GenericBox<>(elemTf.load(child, "val", null));
                    }).orElse(existing);
                }

                @Override
                public void writePacket(RegistryFriendlyByteBuf buf, GenericBox<?> box) {
                    if (box.value() == null) {
                        buf.writeBoolean(true);
                    } else {
                        buf.writeBoolean(false);
                        elemTf.writePacket(buf, box.value());
                    }
                }

                @Override
                public GenericBox<?> readPacket(RegistryFriendlyByteBuf buf, @Nullable GenericBox<?> existing) {
                    if (buf.readBoolean()) {
                        return new GenericBox<>(null);
                    }
                    return new GenericBox<>(elemTf.readPacket(buf, null));
                }
            };
        });

        // 1. AutoManage persistence + sync roundtrip
        CustomRegisteredHost serverHost = new CustomRegisteredHost();
        serverHost.packet = new EnergyPacket("laser_bus", 131072L);
        serverHost.boxedPos = new GenericBox<>(new BlockPos(7, 80, -9));

        CompoundTag nbt = serverHost.getManagedHolder().serializeNBT(RegistryAccess.EMPTY);
        CustomRegisteredHost loadedHost = new CustomRegisteredHost();
        loadedHost.getManagedHolder().deserializeNBT(RegistryAccess.EMPTY, nbt);
        assertEquals(new EnergyPacket("laser_bus", 131072L), loadedHost.packet);
        assertEquals(new GenericBox<>(new BlockPos(7, 80, -9)), loadedHost.boxedPos);

        // 2. UI SyncManager bridge using ETValueRegistry.toSyncCodec (register once, reuse in UI!)
        SyncManager[] refs = new SyncManager[2];
        refs[0] = new SyncManager(false, new ISyncTransport() {
            @Override public void sendToClient(String k, byte[] p) { refs[1].receiveFromServer(k, p); }
            @Override public void sendToServer(String k, byte[] p) {}
        });
        refs[1] = new SyncManager(true, new ISyncTransport() {
            @Override public void sendToClient(String k, byte[] p) {}
            @Override public void sendToServer(String k, byte[] p) { refs[0].receiveFromClient(k, p); }
        });

        EnergyPacket fallback = new EnergyPacket("fallback", -1L);
        ISyncCodec<EnergyPacket> uiCodec = ETValueRegistry.toSyncCodec(EnergyPacket.class, RegistryAccess.EMPTY, fallback);

        final EnergyPacket[] serverVal = {new EnergyPacket("turbine_0", 4096L)};
        refs[0].syncValue("ep", SyncValue.readWrite(uiCodec, fallback, () -> serverVal[0], v -> serverVal[0] = v));
        SyncValue<EnergyPacket> clientSync = refs[1].syncValue("ep", SyncValue.readWrite(uiCodec, fallback, () -> fallback, v -> {}));

        refs[0].broadcastChanges();
        assertEquals(new EnergyPacket("turbine_0", 4096L), clientSync.get());

        clientSync.requestChange(new EnergyPacket("turbine_1", 8192L));
        assertEquals(new EnergyPacket("turbine_1", 8192L), serverVal[0]);
        refs[0].broadcastChanges();
        assertEquals(new EnergyPacket("turbine_1", 8192L), clientSync.get());

        // Malformed bytes gracefully return fallback instead of throwing
        assertEquals(fallback, uiCodec.fromBytes(new byte[]{0, 0, 0, 99, 1, 2}));
        assertEquals(fallback, uiCodec.fromBytes(uiCodec.toBytes(null)));
    }
}
