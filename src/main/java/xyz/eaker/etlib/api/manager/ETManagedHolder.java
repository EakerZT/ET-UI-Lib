package xyz.eaker.etlib.api.manager;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.eaker.etlib.manager.ETManagedClassData;
import xyz.eaker.etlib.manager.ETManagedFieldData;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Per-instance AutoManage state holder responsible for {@link ValueOutput}/{@link ValueInput}
 * persistence, dirty sync tracking, nested child sync bubbling, and binary packet serialization.
 */
public final class ETManagedHolder {

    private static final Logger LOGGER = LoggerFactory.getLogger(ETManagedHolder.class);
    private static final int RESULT_CHANGED = 1;
    private static final int RESULT_RERENDER = 2;

    private final IETManaged owner;
    private final ETManagedClassData classData;
    private final BitSet dirtySyncBits;
    private volatile @Nullable IETManaged autoBoundParent;

    public ETManagedHolder(IETManaged owner) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.classData = ETManagedClassData.of(owner.getClass());
        this.dirtySyncBits = new BitSet(this.classData.syncFields().size());
    }

    public IETManaged owner() {
        return owner;
    }

    public ETManagedClassData classData() {
        return classData;
    }

    public boolean hasPersistFields() {
        return !classData.persistFields().isEmpty();
    }

    public boolean hasSyncFields() {
        return !classData.syncFields().isEmpty();
    }

    private void linkNestedChildren() {
        for (ETManagedFieldData field : classData.nestedManagedSyncFields()) {
            Object val = field.get(owner);
            if (val instanceof IETManaged child) {
                child.getManagedHolder().bindParentIfAbsent(owner);
            }
        }
    }

    void bindParentIfAbsent(IETManaged parent) {
        if (this.autoBoundParent == null && parent != this.owner) {
            this.autoBoundParent = parent;
        }
    }

    private @Nullable IETManaged resolveParent() {
        IETManaged explicit = owner.getParentSyncObject();
        return explicit != null ? explicit : autoBoundParent;
    }

    // --- Persistence (ValueOutput / ValueInput + NBT convenience) ---

    /**
     * Saves all non-null {@code @AutoPersist} fields into {@code output}.
     * {@code null} field values are skipped.
     */
    public void save(ValueOutput output) {
        Objects.requireNonNull(output, "output");
        linkNestedChildren();
        for (ETManagedFieldData field : classData.persistFields()) {
            Object value = field.get(owner);
            if (value == null) {
                continue;
            }
            field.transformer().save(output, field.persistKey(), value);
        }
    }

    /**
     * Loads all {@code @AutoPersist} fields from {@code input} in parent-first order.
     * Missing keys leave the field's current default value untouched.
     */
    public void load(ValueInput input) {
        Objects.requireNonNull(input, "input");
        for (ETManagedFieldData field : classData.persistFields()) {
            Object existing = field.get(owner);
            if (field.isFinal()) {
                if (existing == null) {
                    throw new IllegalStateException(
                            "Final @AutoPersist field '" + field.declaringClass().getSimpleName()
                                    + "." + field.fieldName() + "' must be initialized to a non-null instance.");
                }
                Object loaded = field.transformer().load(input, field.persistKey(), existing);
                if (loaded != existing) {
                    throw new IllegalStateException(
                            "Final @AutoPersist field '" + field.declaringClass().getSimpleName()
                                    + "." + field.fieldName() + "' could not be updated in place (ensure it uses a mutable instance).");
                }
            } else {
                Object loaded = field.transformer().load(input, field.persistKey(), existing);
                if (loaded != existing) {
                    if (loaded == null && field.isPrimitive()) {
                        continue;
                    }
                    field.set(owner, loaded);
                }
            }
        }
        linkNestedChildren();
    }

    /**
     * Convenience bridge serializing all {@code @AutoPersist} fields to a {@link CompoundTag}
     * (useful for item stack storage and unit tests).
     */
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        Objects.requireNonNull(registries, "registries");
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        save(output);
        return output.buildResult();
    }

    /**
     * Convenience bridge deserializing {@code @AutoPersist} fields from a {@link CompoundTag}.
     */
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        Objects.requireNonNull(registries, "registries");
        Objects.requireNonNull(tag, "tag");
        ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
        load(input);
    }

    // --- Manual Dirty Marking & Parent Bubbling ---

    /**
     * Marks one or more {@code @AutoSync} fields dirty and notifies the root host.
     */
    public void markSyncDirty(String... fieldNames) {
        Objects.requireNonNull(fieldNames, "fieldNames");
        if (fieldNames.length == 0) {
            return;
        }
        linkNestedChildren();
        boolean markedAny = false;
        synchronized (dirtySyncBits) {
            for (String name : fieldNames) {
                List<ETManagedFieldData> matches = classData.syncFieldsNamed(name);
                if (matches.isEmpty()) {
                    ETManagedFieldData nonSync = classData.field(name);
                    if (nonSync != null) {
                        throw new IllegalArgumentException(
                                "Field '" + classData.targetClass().getSimpleName() + "." + name
                                        + "' is not annotated with @AutoSync");
                    }
                    throw new IllegalArgumentException(
                            "Unknown @AutoSync field '" + name + "' on " + classData.targetClass().getName());
                }
                for (ETManagedFieldData field : matches) {
                    dirtySyncBits.set(field.syncIndex());
                }
                markedAny = true;
            }
        }
        if (markedAny) {
            notifySyncRequested();
        }
    }

    /**
     * Marks all {@code @AutoSync} fields on this object dirty and notifies the root host.
     */
    public void markAllSyncDirty() {
        int count = classData.syncFields().size();
        if (count == 0) {
            return;
        }
        linkNestedChildren();
        synchronized (dirtySyncBits) {
            dirtySyncBits.set(0, count);
        }
        notifySyncRequested();
    }

    private void notifySyncRequested() {
        IETManaged parent = resolveParent();
        if (parent != null) {
            parent.getManagedHolder().onChildSyncDirty(owner);
        }
        owner.onManagedSyncRequested();
    }

    private void onChildSyncDirty(IETManaged child) {
        boolean matched = false;
        synchronized (dirtySyncBits) {
            for (ETManagedFieldData field : classData.nestedManagedSyncFields()) {
                if (field.get(owner) == child) {
                    dirtySyncBits.set(field.syncIndex());
                    matched = true;
                }
            }
        }
        if (matched) {
            notifySyncRequested();
        }
    }

    public boolean hasDirtySyncFields() {
        synchronized (dirtySyncBits) {
            return !dirtySyncBits.isEmpty();
        }
    }

    public boolean isFieldSyncDirty(String fieldName) {
        List<ETManagedFieldData> matches = classData.syncFieldsNamed(fieldName);
        if (matches.isEmpty()) {
            return false;
        }
        synchronized (dirtySyncBits) {
            for (ETManagedFieldData field : matches) {
                if (dirtySyncBits.get(field.syncIndex())) {
                    return true;
                }
            }
            return false;
        }
    }

    public void clearDirtySyncFields() {
        synchronized (dirtySyncBits) {
            dirtySyncBits.clear();
        }
        for (ETManagedFieldData field : classData.nestedManagedSyncFields()) {
            Object val = field.get(owner);
            if (val instanceof IETManaged child) {
                child.getManagedHolder().clearDirtySyncFields();
            }
        }
    }

    // --- Binary Sync Packet Encoding & Decoding ---

    /**
     * Writes all {@code @AutoSync} fields into {@code buf} (used for initial chunk sync,
     * {@link ETSyncMode#DIRECT}, and nested {@link IETManaged} components).
     */
    public void writeFullSyncPacket(RegistryFriendlyByteBuf buf) {
        Objects.requireNonNull(buf, "buf");
        linkNestedChildren();
        List<ETManagedFieldData> fields = classData.syncFields();
        buf.writeVarInt(fields.size());
        for (ETManagedFieldData field : fields) {
            writeSingleSyncField(buf, field);
        }
    }

    /**
     * Writes only currently dirty {@code @AutoSync} fields into {@code buf} and clears dirty flags.
     */
    public void writeDirtySyncPacket(RegistryFriendlyByteBuf buf) {
        Objects.requireNonNull(buf, "buf");
        linkNestedChildren();
        BitSet snapshot;
        synchronized (dirtySyncBits) {
            if (dirtySyncBits.isEmpty()) {
                buf.writeVarInt(0);
                return;
            }
            snapshot = (BitSet) dirtySyncBits.clone();
            dirtySyncBits.clear();
        }

        buf.writeVarInt(snapshot.cardinality());
        for (int idx = snapshot.nextSetBit(0); idx >= 0; idx = snapshot.nextSetBit(idx + 1)) {
            ETManagedFieldData field = classData.syncFieldByIndex(idx);
            if (field != null) {
                writeSingleSyncField(buf, field);
            }
        }
    }

    private void writeSingleSyncField(RegistryFriendlyByteBuf buf, ETManagedFieldData field) {
        buf.writeVarInt(field.syncIndex());
        Object value = field.get(owner);
        if (value == null) {
            buf.writeBoolean(true);
        } else {
            buf.writeBoolean(false);
            field.transformer().writePacket(buf, value);
        }
    }

    /**
     * Encodes all {@code @AutoSync} fields into a standalone {@code byte[]} payload.
     */
    public byte[] writeFullSyncBytes(RegistryAccess registries) {
        if (!hasSyncFields()) {
            return new byte[0];
        }
        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(raw, registries != null ? registries : RegistryAccess.EMPTY);
            writeFullSyncPacket(buf);
            byte[] out = new byte[raw.readableBytes()];
            raw.readBytes(out);
            return out;
        } finally {
            raw.release();
        }
    }

    /**
     * Encodes dirty {@code @AutoSync} fields into a standalone {@code byte[]} payload and clears dirty flags.
     * Returns an empty array if no fields were dirty.
     */
    public byte[] writeDirtySyncBytes(RegistryAccess registries) {
        if (!hasDirtySyncFields()) {
            return new byte[0];
        }
        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(raw, registries != null ? registries : RegistryAccess.EMPTY);
            writeDirtySyncPacket(buf);
            byte[] out = new byte[raw.readableBytes()];
            raw.readBytes(out);
            return out;
        } finally {
            raw.release();
        }
    }

    /**
     * Decodes a full or incremental sync stream from {@code buf}, invoking
     * {@code @OnClientFieldChange} callbacks and {@link IETManaged#scheduleRenderUpdate()} as needed.
     */
    public void readSyncPacket(RegistryFriendlyByteBuf buf) {
        readSyncPacketInternal(buf);
    }

    /**
     * Decodes a standalone {@code byte[]} sync payload on the client.
     */
    public void readSyncBytes(byte[] bytes, RegistryAccess registries) {
        if (bytes == null || bytes.length == 0) {
            return;
        }
        ByteBuf raw = Unpooled.wrappedBuffer(bytes);
        try {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(raw, registries != null ? registries : RegistryAccess.EMPTY);
            readSyncPacketInternal(buf);
        } finally {
            raw.release();
        }
    }

    private int readSyncPacketInternal(RegistryFriendlyByteBuf buf) {
        int fieldCount = buf.readVarInt();
        boolean anyChanged = false;
        boolean shouldRerender = false;

        for (int i = 0; i < fieldCount; i++) {
            int syncIndex = buf.readVarInt();
            ETManagedFieldData field = classData.syncFieldByIndex(syncIndex);
            if (field == null) {
                LOGGER.warn("Received out-of-range @AutoSync field index {} on {} (max {})",
                        syncIndex, classData.targetClass().getName(), classData.syncFields().size() - 1);
                break;
            }

            boolean isNull = buf.readBoolean();
            Object currentVal = field.get(owner);

            if (isNull) {
                if (field.isFinal()) {
                    throw new IllegalStateException(
                            "Cannot synchronize null into final field '"
                                    + field.declaringClass().getSimpleName() + "." + field.fieldName() + "'");
                }
                Object snapshotOld = snapshotForComparison(currentVal);
                field.set(owner, null);
                if (snapshotOld != null) {
                    anyChanged = true;
                    field.fireClientChange(owner, snapshotOld, null);
                    if (field.isRerender()) {
                        shouldRerender = true;
                    }
                }
                continue;
            }

            // Nested IETManaged existing instance: recursively decode so child callbacks & rerender flags propagate
            if (currentVal instanceof IETManaged existingChild) {
                existingChild.getManagedHolder().bindParentIfAbsent(owner);
                int childResult = existingChild.getManagedHolder().readSyncPacketInternal(buf);
                boolean childChanged = (childResult & RESULT_CHANGED) != 0;
                boolean childRerender = (childResult & RESULT_RERENDER) != 0;
                if (childChanged) {
                    anyChanged = true;
                    field.fireClientChange(owner, existingChild, existingChild);
                    if (field.isRerender()) {
                        shouldRerender = true;
                    }
                }
                if (childRerender) {
                    shouldRerender = true;
                }
                continue;
            }

            if (field.supportsInPlace() && currentVal != null) {
                Object snapshotOld = snapshotForComparison(currentVal);
                Object updated = field.transformer().readPacket(buf, currentVal);
                if (field.isFinal()) {
                    if (updated != currentVal) {
                        throw new IllegalStateException(
                                "Final @AutoSync field '" + field.declaringClass().getSimpleName()
                                        + "." + field.fieldName() + "' could not be updated in place (ensure it uses a mutable instance).");
                    }
                } else if (updated != currentVal) {
                    field.set(owner, updated);
                }
                // For mutable collections (List/Set/Map), snapshotOld accurately reflects pre-mutation contents;
                // for opaque ValueIOSerializable objects (where snapshotOld == updated), treat packet arrival as changed.
                boolean changed = (snapshotOld == updated) || !areValuesEqual(snapshotOld, updated);
                if (changed) {
                    anyChanged = true;
                    field.fireClientChange(owner, snapshotOld, updated);
                    if (field.isRerender()) {
                        shouldRerender = true;
                    }
                }
            } else {
                if (field.isFinal()) {
                    throw new IllegalStateException(
                            "Final @AutoSync field '" + field.declaringClass().getSimpleName()
                                    + "." + field.fieldName() + "' must be initialized to a non-null instance.");
                }
                Object decoded = field.transformer().readPacket(buf, null);
                field.set(owner, decoded);
                if (decoded instanceof IETManaged newChild) {
                    newChild.getManagedHolder().bindParentIfAbsent(owner);
                    for (ETManagedFieldData childField : newChild.getManagedHolder().classData().syncFields()) {
                        if (childField.isRerender() && childField.get(newChild) != null) {
                            shouldRerender = true;
                            break;
                        }
                    }
                }
                if (!areValuesEqual(currentVal, decoded)) {
                    anyChanged = true;
                    field.fireClientChange(owner, currentVal, decoded);
                    if (field.isRerender()) {
                        shouldRerender = true;
                    }
                }
            }
        }

        if (shouldRerender) {
            owner.scheduleRenderUpdate();
        }
        int result = 0;
        if (anyChanged) result |= RESULT_CHANGED;
        if (shouldRerender) result |= RESULT_RERENDER;
        return result;
    }

    private static @Nullable Object snapshotForComparison(@Nullable Object value) {
        if (value instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        if (value instanceof Set<?> set) {
            return new LinkedHashSet<>(set);
        }
        if (value instanceof Map<?, ?> map) {
            return new LinkedHashMap<>(map);
        }
        return value;
    }

    private static boolean areValuesEqual(@Nullable Object a, @Nullable Object b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        if (a instanceof ItemStack s1 && b instanceof ItemStack s2) {
            return ItemStack.matches(s1, s2);
        }
        if (a instanceof FluidStack f1 && b instanceof FluidStack f2) {
            return FluidStack.matches(f1, f2);
        }
        return Objects.deepEquals(a, b);
    }
}
