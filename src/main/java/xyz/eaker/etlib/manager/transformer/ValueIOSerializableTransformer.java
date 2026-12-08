package xyz.eaker.etlib.manager.transformer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.ETValueRegistry;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.Optional;

/**
 * In-place {@link IETValueTransformer} for any NeoForge 26.1 {@link ValueIOSerializable}
 * (such as {@code ItemStacksResourceHandler} and {@code FluidStacksResourceHandler}).
 *
 * <p>Supports both direct zero-overhead {@link ValueOutput}/{@link ValueInput} child persistence
 * and network packet synchronization bridged through {@link TagValueOutput}/{@link TagValueInput}.
 */
public final class ValueIOSerializableTransformer<T extends ValueIOSerializable> implements IETValueTransformer<T> {

    private final Class<T> targetClass;
    private final @Nullable MethodHandle noArgCtor;

    public ValueIOSerializableTransformer(Class<T> targetClass) {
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
                throw new IllegalStateException("Failed to instantiate ValueIOSerializable " + targetClass.getName(), t);
            }
        }
        throw new IllegalStateException(
                "ValueIOSerializable field of type " + targetClass.getName()
                        + " is null and has no accessible no-arg constructor; initialize the field with a non-null instance");
    }

    @Override
    public void save(ValueOutput output, String key, T value) {
        ValueOutput child = output.child(key);
        value.serialize(child);
    }

    @Override
    public @Nullable T load(ValueInput input, String key, @Nullable T existing) {
        Optional<ValueInput> childOpt = input.child(key);
        if (childOpt.isEmpty()) {
            return existing;
        }
        T target = ensureInstance(existing);
        target.deserialize(childOpt.get());
        return target;
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, T value) {
        TagValueOutput tagOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, buf.registryAccess());
        value.serialize(tagOut);
        ByteBufCodecs.TRUSTED_COMPOUND_TAG.encode(buf, tagOut.buildResult());
    }

    @Override
    public @Nullable T readPacket(RegistryFriendlyByteBuf buf, @Nullable T existing) {
        CompoundTag tag = ByteBufCodecs.TRUSTED_COMPOUND_TAG.decode(buf);
        T target = ensureInstance(existing);
        ValueInput tagIn = TagValueInput.create(ProblemReporter.DISCARDING, buf.registryAccess(), tag != null ? tag : new CompoundTag());
        target.deserialize(tagIn);
        return target;
    }

    @Override
    public boolean supportsInPlace() {
        return true;
    }
}
