package xyz.eaker.etlib.manager.transformer.collection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * In-place {@link IETValueTransformer} for {@link Set}{@code <E>}.
 */
public final class SetValueTransformer<E> implements IETValueTransformer<Set<E>> {

    private static final String VALUE_KEY = "v";

    private final IETValueTransformer<E> elementTransformer;

    public SetValueTransformer(IETValueTransformer<E> elementTransformer) {
        this.elementTransformer = Objects.requireNonNull(elementTransformer, "elementTransformer");
    }

    @Override
    public void save(ValueOutput output, String key, Set<E> value) {
        ValueOutput.ValueOutputList listOut = output.childrenList(key);
        for (E element : value) {
            ValueOutput child = listOut.addChild();
            CollectionElementIO.saveElement(child, VALUE_KEY, elementTransformer, element);
        }
    }

    @Override
    public @Nullable Set<E> load(ValueInput input, String key, @Nullable Set<E> existing) {
        Optional<ValueInput.ValueInputList> listInOpt = input.childrenList(key);
        if (listInOpt.isEmpty()) {
            return existing;
        }
        Set<E> decoded = new LinkedHashSet<>();
        for (ValueInput child : listInOpt.get()) {
            decoded.add(CollectionElementIO.loadElement(child, VALUE_KEY, elementTransformer));
        }
        return applyToTarget(existing, decoded);
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, Set<E> value) {
        buf.writeVarInt(value.size());
        for (E element : value) {
            CollectionElementIO.writeElement(buf, elementTransformer, element);
        }
    }

    @Override
    public @Nullable Set<E> readPacket(RegistryFriendlyByteBuf buf, @Nullable Set<E> existing) {
        int size = buf.readVarInt();
        Set<E> decoded = new LinkedHashSet<>(Math.max(16, size * 2));
        for (int i = 0; i < size; i++) {
            decoded.add(CollectionElementIO.readElement(buf, elementTransformer));
        }
        return applyToTarget(existing, decoded);
    }

    private Set<E> applyToTarget(@Nullable Set<E> existing, Set<E> decoded) {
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
