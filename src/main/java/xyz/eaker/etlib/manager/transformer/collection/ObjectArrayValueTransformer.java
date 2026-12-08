package xyz.eaker.etlib.manager.transformer.collection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@link IETValueTransformer} for typed object arrays {@code E[]}.
 */
public final class ObjectArrayValueTransformer<E> implements IETValueTransformer<E[]> {

    private static final String VALUE_KEY = "v";

    private final Class<E> componentClass;
    private final IETValueTransformer<E> elementTransformer;

    public ObjectArrayValueTransformer(Class<E> componentClass, IETValueTransformer<E> elementTransformer) {
        this.componentClass = Objects.requireNonNull(componentClass, "componentClass");
        this.elementTransformer = Objects.requireNonNull(elementTransformer, "elementTransformer");
    }

    @Override
    public void save(ValueOutput output, String key, E[] value) {
        ValueOutput.ValueOutputList listOut = output.childrenList(key);
        for (E element : value) {
            ValueOutput child = listOut.addChild();
            CollectionElementIO.saveElement(child, VALUE_KEY, elementTransformer, element);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public E @Nullable [] load(ValueInput input, String key, E @Nullable [] existing) {
        Optional<ValueInput.ValueInputList> listInOpt = input.childrenList(key);
        if (listInOpt.isEmpty()) {
            return existing;
        }
        List<E> temp = new ArrayList<>();
        for (ValueInput child : listInOpt.get()) {
            temp.add(CollectionElementIO.loadElement(child, VALUE_KEY, elementTransformer));
        }
        E[] array = (E[]) Array.newInstance(componentClass, temp.size());
        for (int i = 0; i < temp.size(); i++) {
            array[i] = temp.get(i);
        }
        return array;
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, E[] value) {
        buf.writeVarInt(value.length);
        for (E element : value) {
            CollectionElementIO.writeElement(buf, elementTransformer, element);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public E[] readPacket(RegistryFriendlyByteBuf buf, E @Nullable [] existing) {
        int len = buf.readVarInt();
        E[] array = (E[]) Array.newInstance(componentClass, Math.max(0, len));
        for (int i = 0; i < len; i++) {
            array[i] = CollectionElementIO.readElement(buf, elementTransformer);
        }
        return array;
    }
}
