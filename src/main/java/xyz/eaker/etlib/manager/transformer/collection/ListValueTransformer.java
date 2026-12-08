package xyz.eaker.etlib.manager.transformer.collection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * In-place {@link IETValueTransformer} for {@link List}{@code <E>}.
 */
public final class ListValueTransformer<E> implements IETValueTransformer<List<E>> {

    private static final String VALUE_KEY = "v";

    private final IETValueTransformer<E> elementTransformer;

    public ListValueTransformer(IETValueTransformer<E> elementTransformer) {
        this.elementTransformer = Objects.requireNonNull(elementTransformer, "elementTransformer");
    }

    @Override
    public void save(ValueOutput output, String key, List<E> value) {
        ValueOutput.ValueOutputList listOut = output.childrenList(key);
        for (E element : value) {
            ValueOutput child = listOut.addChild();
            CollectionElementIO.saveElement(child, VALUE_KEY, elementTransformer, element);
        }
    }

    @Override
    public @Nullable List<E> load(ValueInput input, String key, @Nullable List<E> existing) {
        Optional<ValueInput.ValueInputList> listInOpt = input.childrenList(key);
        if (listInOpt.isEmpty()) {
            return existing;
        }
        List<E> decoded = new ArrayList<>();
        for (ValueInput child : listInOpt.get()) {
            decoded.add(CollectionElementIO.loadElement(child, VALUE_KEY, elementTransformer));
        }
        return applyToTarget(existing, decoded);
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, List<E> value) {
        buf.writeVarInt(value.size());
        for (E element : value) {
            CollectionElementIO.writeElement(buf, elementTransformer, element);
        }
    }

    @Override
    public @Nullable List<E> readPacket(RegistryFriendlyByteBuf buf, @Nullable List<E> existing) {
        int size = buf.readVarInt();
        List<E> decoded = new ArrayList<>(Math.max(0, size));
        for (int i = 0; i < size; i++) {
            decoded.add(CollectionElementIO.readElement(buf, elementTransformer));
        }
        return applyToTarget(existing, decoded);
    }

    private List<E> applyToTarget(@Nullable List<E> existing, List<E> decoded) {
        if (existing != null) {
            try {
                existing.clear();
                existing.addAll(decoded);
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
