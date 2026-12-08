package xyz.eaker.etlib.manager.transformer.collection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * In-place {@link IETValueTransformer} for {@link Map}{@code <K, V>}.
 */
public final class MapValueTransformer<K, V> implements IETValueTransformer<Map<K, V>> {

    private static final String KEY_FIELD = "k";
    private static final String VAL_FIELD = "v";

    private final IETValueTransformer<K> keyTransformer;
    private final IETValueTransformer<V> valueTransformer;

    public MapValueTransformer(IETValueTransformer<K> keyTransformer, IETValueTransformer<V> valueTransformer) {
        this.keyTransformer = Objects.requireNonNull(keyTransformer, "keyTransformer");
        this.valueTransformer = Objects.requireNonNull(valueTransformer, "valueTransformer");
    }

    @Override
    public void save(ValueOutput output, String key, Map<K, V> value) {
        ValueOutput.ValueOutputList listOut = output.childrenList(key);
        for (Map.Entry<K, V> entry : value.entrySet()) {
            ValueOutput child = listOut.addChild();
            CollectionElementIO.saveElement(child, KEY_FIELD, keyTransformer, entry.getKey());
            CollectionElementIO.saveElement(child, VAL_FIELD, valueTransformer, entry.getValue());
        }
    }

    @Override
    public @Nullable Map<K, V> load(ValueInput input, String key, @Nullable Map<K, V> existing) {
        Optional<ValueInput.ValueInputList> listInOpt = input.childrenList(key);
        if (listInOpt.isEmpty()) {
            return existing;
        }
        Map<K, V> decoded = new LinkedHashMap<>();
        for (ValueInput child : listInOpt.get()) {
            K entryKey = CollectionElementIO.loadElement(child, KEY_FIELD, keyTransformer);
            V entryVal = CollectionElementIO.loadElement(child, VAL_FIELD, valueTransformer);
            decoded.put(entryKey, entryVal);
        }
        return applyToTarget(existing, decoded);
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, Map<K, V> value) {
        buf.writeVarInt(value.size());
        for (Map.Entry<K, V> entry : value.entrySet()) {
            CollectionElementIO.writeElement(buf, keyTransformer, entry.getKey());
            CollectionElementIO.writeElement(buf, valueTransformer, entry.getValue());
        }
    }

    @Override
    public @Nullable Map<K, V> readPacket(RegistryFriendlyByteBuf buf, @Nullable Map<K, V> existing) {
        int size = buf.readVarInt();
        Map<K, V> decoded = new LinkedHashMap<>(Math.max(16, size * 2));
        for (int i = 0; i < size; i++) {
            K entryKey = CollectionElementIO.readElement(buf, keyTransformer);
            V entryVal = CollectionElementIO.readElement(buf, valueTransformer);
            decoded.put(entryKey, entryVal);
        }
        return applyToTarget(existing, decoded);
    }

    private Map<K, V> applyToTarget(@Nullable Map<K, V> existing, Map<K, V> decoded) {
        if (existing != null) {
            try {
                existing.clear();
                existing.putAll(decoded);
                return existing;
            } catch (UnsupportedOperationException unmodifiable) {
                return decoded;
            }
        }
        return decoded;
    }

    @Override
    public boolean supportsInPlace() {
        return true;
    }
}
