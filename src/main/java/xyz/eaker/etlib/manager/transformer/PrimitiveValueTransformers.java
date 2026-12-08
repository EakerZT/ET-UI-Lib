package xyz.eaker.etlib.manager.transformer;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.BiConsumer;

/**
 * Built-in fast {@link IETValueTransformer} implementations for Java primitives, boxed primitives,
 * {@link String}, and primitive arrays.
 */
public final class PrimitiveValueTransformers {

    private static final Codec<byte[]> BYTE_ARRAY_CODEC = Codec.BYTE_BUFFER.xmap(
            buf -> {
                ByteBuffer dup = buf.duplicate();
                byte[] out = new byte[dup.remaining()];
                dup.get(out);
                return out;
            },
            ByteBuffer::wrap
    );

    private static final Codec<long[]> LONG_ARRAY_CODEC = Codec.LONG_STREAM.xmap(
            java.util.stream.LongStream::toArray,
            Arrays::stream
    );

    private PrimitiveValueTransformers() {}

    public static final IETValueTransformer<Boolean> BOOLEAN = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Boolean value) {
            output.putBoolean(key, value);
        }

        @Override
        public @Nullable Boolean load(ValueInput input, String key, @Nullable Boolean existing) {
            return input.read(key, Codec.BOOL).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Boolean value) {
            buf.writeBoolean(value);
        }

        @Override
        public Boolean readPacket(RegistryFriendlyByteBuf buf, @Nullable Boolean existing) {
            return buf.readBoolean();
        }
    };

    public static final IETValueTransformer<Byte> BYTE = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Byte value) {
            output.putByte(key, value);
        }

        @Override
        public @Nullable Byte load(ValueInput input, String key, @Nullable Byte existing) {
            return input.read(key, Codec.BYTE).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Byte value) {
            buf.writeByte(value);
        }

        @Override
        public Byte readPacket(RegistryFriendlyByteBuf buf, @Nullable Byte existing) {
            return buf.readByte();
        }
    };

    public static final IETValueTransformer<Short> SHORT = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Short value) {
            output.putShort(key, value);
        }

        @Override
        public @Nullable Short load(ValueInput input, String key, @Nullable Short existing) {
            return input.read(key, Codec.SHORT).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Short value) {
            buf.writeShort(value);
        }

        @Override
        public Short readPacket(RegistryFriendlyByteBuf buf, @Nullable Short existing) {
            return buf.readShort();
        }
    };

    public static final IETValueTransformer<Integer> INT = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Integer value) {
            output.putInt(key, value);
        }

        @Override
        public @Nullable Integer load(ValueInput input, String key, @Nullable Integer existing) {
            return input.getInt(key).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Integer value) {
            buf.writeVarInt(value);
        }

        @Override
        public Integer readPacket(RegistryFriendlyByteBuf buf, @Nullable Integer existing) {
            return buf.readVarInt();
        }
    };

    public static final IETValueTransformer<Long> LONG = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Long value) {
            output.putLong(key, value);
        }

        @Override
        public @Nullable Long load(ValueInput input, String key, @Nullable Long existing) {
            return input.getLong(key).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Long value) {
            buf.writeVarLong(value);
        }

        @Override
        public Long readPacket(RegistryFriendlyByteBuf buf, @Nullable Long existing) {
            return buf.readVarLong();
        }
    };

    public static final IETValueTransformer<Float> FLOAT = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Float value) {
            output.putFloat(key, value);
        }

        @Override
        public @Nullable Float load(ValueInput input, String key, @Nullable Float existing) {
            return input.read(key, Codec.FLOAT).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Float value) {
            buf.writeFloat(value);
        }

        @Override
        public Float readPacket(RegistryFriendlyByteBuf buf, @Nullable Float existing) {
            return buf.readFloat();
        }
    };

    public static final IETValueTransformer<Double> DOUBLE = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Double value) {
            output.putDouble(key, value);
        }

        @Override
        public @Nullable Double load(ValueInput input, String key, @Nullable Double existing) {
            return input.read(key, Codec.DOUBLE).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Double value) {
            buf.writeDouble(value);
        }

        @Override
        public Double readPacket(RegistryFriendlyByteBuf buf, @Nullable Double existing) {
            return buf.readDouble();
        }
    };

    public static final IETValueTransformer<Character> CHAR = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, Character value) {
            output.putInt(key, value);
        }

        @Override
        public @Nullable Character load(ValueInput input, String key, @Nullable Character existing) {
            return input.getInt(key).map(v -> (char) v.intValue()).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, Character value) {
            buf.writeChar(value);
        }

        @Override
        public Character readPacket(RegistryFriendlyByteBuf buf, @Nullable Character existing) {
            return buf.readChar();
        }
    };

    public static final IETValueTransformer<String> STRING = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, String value) {
            output.putString(key, value);
        }

        @Override
        public @Nullable String load(ValueInput input, String key, @Nullable String existing) {
            return input.getString(key).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, String value) {
            buf.writeUtf(value);
        }

        @Override
        public String readPacket(RegistryFriendlyByteBuf buf, @Nullable String existing) {
            return buf.readUtf();
        }
    };

    public static final IETValueTransformer<byte[]> BYTE_ARRAY = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, byte[] value) {
            output.store(key, BYTE_ARRAY_CODEC, value.clone());
        }

        @Override
        public byte @Nullable [] load(ValueInput input, String key, byte @Nullable [] existing) {
            return input.read(key, BYTE_ARRAY_CODEC).map(byte[]::clone).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, byte[] value) {
            buf.writeByteArray(value);
        }

        @Override
        public byte[] readPacket(RegistryFriendlyByteBuf buf, byte @Nullable [] existing) {
            return buf.readByteArray();
        }
    };

    public static final IETValueTransformer<int[]> INT_ARRAY = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, int[] value) {
            output.putIntArray(key, value.clone());
        }

        @Override
        public int @Nullable [] load(ValueInput input, String key, int @Nullable [] existing) {
            return input.getIntArray(key).map(int[]::clone).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, int[] value) {
            buf.writeVarIntArray(value);
        }

        @Override
        public int[] readPacket(RegistryFriendlyByteBuf buf, int @Nullable [] existing) {
            return buf.readVarIntArray();
        }
    };

    public static final IETValueTransformer<long[]> LONG_ARRAY = new IETValueTransformer<>() {
        @Override
        public void save(ValueOutput output, String key, long[] value) {
            output.store(key, LONG_ARRAY_CODEC, value.clone());
        }

        @Override
        public long @Nullable [] load(ValueInput input, String key, long @Nullable [] existing) {
            return input.read(key, LONG_ARRAY_CODEC).map(long[]::clone).orElse(existing);
        }

        @Override
        public void writePacket(RegistryFriendlyByteBuf buf, long[] value) {
            buf.writeLongArray(value);
        }

        @Override
        public long[] readPacket(RegistryFriendlyByteBuf buf, long @Nullable [] existing) {
            return buf.readLongArray();
        }
    };

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerAll(BiConsumer<Class<?>, IETValueTransformer<?>> sink) {
        BiConsumer raw = sink;
        raw.accept(boolean.class, BOOLEAN);
        raw.accept(Boolean.class, BOOLEAN);
        raw.accept(byte.class, BYTE);
        raw.accept(Byte.class, BYTE);
        raw.accept(short.class, SHORT);
        raw.accept(Short.class, SHORT);
        raw.accept(int.class, INT);
        raw.accept(Integer.class, INT);
        raw.accept(long.class, LONG);
        raw.accept(Long.class, LONG);
        raw.accept(float.class, FLOAT);
        raw.accept(Float.class, FLOAT);
        raw.accept(double.class, DOUBLE);
        raw.accept(Double.class, DOUBLE);
        raw.accept(char.class, CHAR);
        raw.accept(Character.class, CHAR);
        raw.accept(String.class, STRING);
        raw.accept(byte[].class, BYTE_ARRAY);
        raw.accept(int[].class, INT_ARRAY);
        raw.accept(long[].class, LONG_ARRAY);
    }
}
