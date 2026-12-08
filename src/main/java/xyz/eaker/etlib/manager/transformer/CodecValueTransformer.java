package xyz.eaker.etlib.manager.transformer;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * {@link IETValueTransformer} backed by a Mojang {@link Codec} for persistence and a
 * {@link StreamCodec} for network packets.
 */
public final class CodecValueTransformer<T> implements IETValueTransformer<T> {

    private final Codec<T> codec;
    private final StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec;
    private final @Nullable UnaryOperator<T> copier;

    public CodecValueTransformer(Codec<T> codec) {
        this(codec, ByteBufCodecs.fromCodecWithRegistriesTrusted(codec), null);
    }

    public CodecValueTransformer(Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec) {
        this(codec, streamCodec, null);
    }

    public CodecValueTransformer(
            Codec<T> codec,
            StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec,
            @Nullable UnaryOperator<T> copier
    ) {
        this.codec = Objects.requireNonNull(codec, "codec");
        this.streamCodec = Objects.requireNonNull(streamCodec, "streamCodec");
        this.copier = copier;
    }

    @Override
    public void save(ValueOutput output, String key, T value) {
        T toStore = copier != null ? copier.apply(value) : value;
        output.store(key, codec, toStore);
    }

    @Override
    public @Nullable T load(ValueInput input, String key, @Nullable T existing) {
        return input.read(key, codec)
                .map(v -> copier != null ? copier.apply(v) : v)
                .orElse(existing);
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, T value) {
        streamCodec.encode(buf, value);
    }

    @Override
    public @Nullable T readPacket(RegistryFriendlyByteBuf buf, @Nullable T existing) {
        T decoded = streamCodec.decode(buf);
        return copier != null && decoded != null ? copier.apply(decoded) : decoded;
    }
}
