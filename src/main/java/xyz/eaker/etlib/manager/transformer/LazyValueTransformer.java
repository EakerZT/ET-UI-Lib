package xyz.eaker.etlib.manager.transformer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Defers creation of the delegate {@link IETValueTransformer} until first serialization/network use
 * so referencing classes with registry-backed static fields (e.g. {@code ItemStack}, {@code BlockState})
 * never triggers Minecraft bootstrap errors during headless unit test startup.
 */
public final class LazyValueTransformer<T> implements IETValueTransformer<T> {

    private final Supplier<IETValueTransformer<T>> factory;
    private final boolean inPlace;
    private volatile @Nullable IETValueTransformer<T> resolved;

    public LazyValueTransformer(Supplier<IETValueTransformer<T>> factory) {
        this(factory, false);
    }

    public LazyValueTransformer(Supplier<IETValueTransformer<T>> factory, boolean inPlace) {
        this.factory = Objects.requireNonNull(factory, "factory");
        this.inPlace = inPlace;
    }

    private IETValueTransformer<T> delegate() {
        IETValueTransformer<T> local = resolved;
        if (local == null) {
            synchronized (this) {
                local = resolved;
                if (local == null) {
                    local = Objects.requireNonNull(factory.get(), "Lazy transformer factory returned null");
                    resolved = local;
                }
            }
        }
        return local;
    }

    @Override
    public void save(ValueOutput output, String key, T value) {
        delegate().save(output, key, value);
    }

    @Override
    public @Nullable T load(ValueInput input, String key, @Nullable T existing) {
        return delegate().load(input, key, existing);
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, T value) {
        delegate().writePacket(buf, value);
    }

    @Override
    public @Nullable T readPacket(RegistryFriendlyByteBuf buf, @Nullable T existing) {
        return delegate().readPacket(buf, existing);
    }

    @Override
    public boolean supportsInPlace() {
        IETValueTransformer<T> local = resolved;
        return local != null ? local.supportsInPlace() : inPlace;
    }
}
