package xyz.eaker.etlib.manager.transformer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.ETValueRegistry;
import xyz.eaker.etlib.api.IETValueTransformer;
import xyz.eaker.etlib.api.manager.IETManaged;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.Optional;

/**
 * In-place {@link IETValueTransformer} for nested {@link IETManaged} component objects.
 */
public final class ManagedObjectTransformer<T extends IETManaged> implements IETValueTransformer<T> {

    private final Class<T> targetClass;
    private final @Nullable MethodHandle noArgCtor;

    public ManagedObjectTransformer(Class<T> targetClass) {
        this.targetClass = targetClass;
        this.noArgCtor = findNoArgConstructor(targetClass);
    }

    private static @Nullable MethodHandle findNoArgConstructor(Class<?> clazz) {
        try {
            return ETValueRegistry.lookupFor(clazz).findConstructor(clazz, MethodType.methodType(void.class));
        } catch (ReflectiveOperationException ignored) {
            try {
                Constructor<?> ctor = clazz.getDeclaredConstructor();
                ctor.setAccessible(true);
                return ETValueRegistry.lookupFor(clazz).unreflectConstructor(ctor);
            } catch (ReflectiveOperationException ignored2) {
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private T ensureInstance(@Nullable T existing) {
        if (existing != null) {
            return existing;
        }
        if (noArgCtor != null) {
            try {
                return (T) noArgCtor.invoke();
            } catch (Throwable t) {
                throw new IllegalStateException("Failed to instantiate IETManaged " + targetClass.getName(), t);
            }
        }
        throw new IllegalStateException(
                "IETManaged field of type " + targetClass.getName()
                        + " is null and has no accessible no-arg constructor; initialize the field with a non-null instance");
    }

    @Override
    public void save(ValueOutput output, String key, T value) {
        ValueOutput child = output.child(key);
        value.getManagedHolder().save(child);
    }

    @Override
    public @Nullable T load(ValueInput input, String key, @Nullable T existing) {
        Optional<ValueInput> childOpt = input.child(key);
        if (childOpt.isEmpty()) {
            return existing;
        }
        T target = ensureInstance(existing);
        target.getManagedHolder().load(childOpt.get());
        return target;
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, T value) {
        value.getManagedHolder().writeFullSyncPacket(buf);
        value.getManagedHolder().clearDirtySyncFields();
    }

    @Override
    public @Nullable T readPacket(RegistryFriendlyByteBuf buf, @Nullable T existing) {
        T target = ensureInstance(existing);
        target.getManagedHolder().readSyncPacket(buf);
        return target;
    }

    @Override
    public boolean supportsInPlace() {
        return true;
    }
}
