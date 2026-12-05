package xyz.eaker.etuilib.neoforge;

import com.mojang.serialization.Codec;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import xyz.eaker.etuilib.sync.ISyncCodec;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Objects;

/**
 * Registry-aware {@link ISyncCodec} factories for Minecraft/NeoForge types
 * ({@link CompoundTag}, {@link ItemStack}, {@link FluidStack}, {@link ItemResource}, {@link FluidResource}).
 */
public final class NeoForgeSyncCodecs {

    private static final long MAX_TAG_BYTES = 256 * 1024;

    private NeoForgeSyncCodecs() {}

    /**
     * Binary {@link CompoundTag} sync codec (bounded to 256 KB per payload).
     */
    public static final ISyncCodec<CompoundTag> TAG = new ISyncCodec<>() {
        @Override
        public void encode(DataOutputStream out, CompoundTag value) throws IOException {
            NbtIo.write(value != null ? value : new CompoundTag(), out);
        }

        @Override
        public CompoundTag decode(DataInputStream in) throws IOException {
            return NbtIo.read(in, NbtAccounter.create(MAX_TAG_BYTES));
        }
    };

    /**
     * Wraps any Mojang {@link Codec} with {@link RegistryOps} backed by {@code registries}.
     * Returns {@code null} on malformed payloads rather than crashing the network thread.
     */
    public static <T> ISyncCodec<T> registry(Codec<T> codec, HolderLookup.Provider registries) {
        return registry(codec, registries, null);
    }

    /**
     * Wraps any Mojang {@link Codec} with {@link RegistryOps}, falling back to {@code fallbackValue}
     * if decoding fails or the tag is missing.
     */
    public static <T> ISyncCodec<T> registry(Codec<T> codec, HolderLookup.Provider registries, T fallbackValue) {
        Objects.requireNonNull(codec, "codec");
        Objects.requireNonNull(registries, "registries");
        RegistryOps<net.minecraft.nbt.Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        return new ISyncCodec<>() {
            @Override
            public void encode(DataOutputStream out, T value) throws IOException {
                CompoundTag wrapper = new CompoundTag();
                if (value != null) {
                    wrapper.put("v", codec.encodeStart(ops, value).getOrThrow());
                }
                TAG.encode(out, wrapper);
            }

            @Override
            public T decode(DataInputStream in) {
                try {
                    net.minecraft.nbt.Tag raw = TAG.decode(in).get("v");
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

    public static ISyncCodec<ItemStack> itemStack(HolderLookup.Provider registries) {
        return registry(ItemStack.OPTIONAL_CODEC, registries, ItemStack.EMPTY);
    }

    public static ISyncCodec<FluidStack> fluidStack(HolderLookup.Provider registries) {
        return registry(FluidStack.OPTIONAL_CODEC, registries, FluidStack.EMPTY);
    }

    public static ISyncCodec<ItemResource> itemResource(HolderLookup.Provider registries) {
        return registry(ItemResource.OPTIONAL_CODEC, registries, ItemResource.EMPTY);
    }

    public static ISyncCodec<FluidResource> fluidResource(HolderLookup.Provider registries) {
        return registry(FluidResource.OPTIONAL_CODEC, registries, FluidResource.EMPTY);
    }
}
