package xyz.eaker.etlib.manager.transformer.collection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

/**
 * Null-preserving element read/write helper shared by List, Set, Map, and ObjectArray transformers.
 */
final class CollectionElementIO {

    private static final String NULL_FLAG_SUFFIX = "_null";

    private CollectionElementIO() {}

    static <E> void saveElement(ValueOutput output, String key, IETValueTransformer<E> transformer, @Nullable E element) {
        if (element == null) {
            output.putBoolean(key + NULL_FLAG_SUFFIX, true);
        } else {
            transformer.save(output, key, element);
        }
    }

    static <E> @Nullable E loadElement(ValueInput input, String key, IETValueTransformer<E> transformer) {
        if (input.getBooleanOr(key + NULL_FLAG_SUFFIX, false)) {
            return null;
        }
        return transformer.load(input, key, null);
    }

    static <E> void writeElement(RegistryFriendlyByteBuf buf, IETValueTransformer<E> transformer, @Nullable E element) {
        if (element == null) {
            buf.writeBoolean(true);
        } else {
            buf.writeBoolean(false);
            transformer.writePacket(buf, element);
        }
    }

    static <E> @Nullable E readElement(RegistryFriendlyByteBuf buf, IETValueTransformer<E> transformer) {
        if (buf.readBoolean()) {
            return null;
        }
        return transformer.readPacket(buf, null);
    }
}
