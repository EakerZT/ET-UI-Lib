package xyz.eaker.etlib.api;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Bidirectional persistence ({@link ValueOutput} / {@link ValueInput}) and network
 * ({@link RegistryFriendlyByteBuf}) value transformer shared by AutoManage and UI sync.
 *
 * @param <T> value type handled by this transformer
 */
public interface IETValueTransformer<T> {

    /**
     * Persists a non-null {@code value} into {@code output} under {@code key}.
     */
    void save(ValueOutput output, String key, T value);

    /**
     * Reads the value under {@code key} from {@code input}.
     *
     * <p>If {@code key} is absent in {@code input}, implementations must return {@code existing}
     * so field default values remain intact. Mutable types with {@link #supportsInPlace()} returning
     * {@code true} should update {@code existing} in place when non-null and return it.
     */
    @Nullable
    T load(ValueInput input, String key, @Nullable T existing);

    /**
     * Encodes a non-null {@code value} into {@code buf} for client synchronization.
     */
    void writePacket(RegistryFriendlyByteBuf buf, T value);

    /**
     * Decodes a synchronized value from {@code buf}.
     *
     * <p>Mutable types with {@link #supportsInPlace()} returning {@code true} should update
     * {@code existing} in place when non-null and return it.
     */
    @Nullable
    T readPacket(RegistryFriendlyByteBuf buf, @Nullable T existing);

    /**
     * Whether this transformer can deserialize directly into an existing non-null instance
     * without reassigning the field reference (required for {@code final} managed fields).
     */
    default boolean supportsInPlace() {
        return false;
    }
}
