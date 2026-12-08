package xyz.eaker.etlib.api.manager;

import com.mojang.serialization.Codec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Base MC 26.1 {@link SavedData} driven by {@code @AutoPersist} fields and integrated with
 * {@link SavedDataType} codecs via {@link #createType}.
 *
 * <p>Client sync annotations ({@code @AutoSync}, {@code @AutoRerender}, {@code @OnClientFieldChange})
 * are rejected fail-fast on {@link SavedData} subclasses.
 */
public abstract class ETManagedSavedData extends SavedData implements IETManaged {

    private final ETManagedHolder managedHolder;

    protected ETManagedSavedData() {
        this.managedHolder = new ETManagedHolder(this);
    }

    @Override
    public final ETManagedHolder getManagedHolder() {
        return managedHolder;
    }

    /**
     * Marks this world saved data dirty for disk persistence ({@link #setDirty()}).
     */
    public void markDirty() {
        setDirty();
    }

    public void save(ValueOutput output) {
        managedHolder.save(output);
    }

    public void load(ValueInput input) {
        managedHolder.load(input);
    }

    /**
     * Creates a MC 26.1 {@link SavedDataType} that automatically persists all {@code @AutoPersist}
     * fields of {@code T} without writing manual {@link Codec} boilerplate.
     */
    public static <T extends ETManagedSavedData> SavedDataType<T> createType(
            Identifier id,
            Supplier<T> constructor
    ) {
        Objects.requireNonNull(constructor, "constructor");
        return createType(id, ignored -> constructor.get(), null);
    }

    /**
     * Creates a level-aware MC 26.1 {@link SavedDataType} backed by AutoManage {@code @AutoPersist}.
     */
    public static <T extends ETManagedSavedData> SavedDataType<T> createType(
            Identifier id,
            SavedDataType.Factory<T> factory
    ) {
        return createType(id, factory, null);
    }

    /**
     * Creates a level-aware MC 26.1 {@link SavedDataType} with an optional {@link DataFixTypes}.
     */
    public static <T extends ETManagedSavedData> SavedDataType<T> createType(
            Identifier id,
            SavedDataType.Factory<T> factory,
            @Nullable DataFixTypes dataFixType
    ) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(factory, "factory");

        SavedDataType.Factory<Codec<T>> codecFactory = level -> {
            HolderLookup.Provider registries = level != null ? level.registryAccess() : RegistryAccess.EMPTY;
            return CompoundTag.CODEC.xmap(
                    tag -> {
                        T instance = factory.create(level);
                        instance.getManagedHolder().deserializeNBT(registries, tag);
                        return instance;
                    },
                    data -> data.getManagedHolder().serializeNBT(registries)
            );
        };
        return new SavedDataType<>(id, factory, codecFactory, dataFixType);
    }
}
