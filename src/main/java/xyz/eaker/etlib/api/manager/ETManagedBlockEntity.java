package xyz.eaker.etlib.api.manager;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.manager.network.ETChunkSyncBatcher;

import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * Base {@link BlockEntity} with declarative AutoManage persistence ({@code @AutoPersist})
 * and dual-mode client synchronization ({@code @AutoSync}, {@code @AutoRerender}, {@code @OnClientFieldChange}).
 *
 * <p>All {@code @AutoPersist} fields are isolated inside the nested {@value #AUTO_MANAGE_DATA_KEY}
 * child node so managed field names never collide with vanilla or NeoForge root block entity keys
 * ({@code id}, {@code x}, {@code y}, {@code z}, {@code components}, {@code NeoForgeData}, etc.).
 */
public abstract class ETManagedBlockEntity extends BlockEntity implements IETManaged {

    /**
     * Child node key isolating managed persistent fields inside {@link ValueOutput} / {@link ValueInput}.
     */
    public static final String AUTO_MANAGE_DATA_KEY = "auto_manage_data";

    /**
     * Dedicated tag key isolating binary initial/direct sync bytes inside {@code UpdateTag}.
     */
    public static final String AUTO_MANAGE_SYNC_KEY = "auto_manage_sync";

    private static final Codec<byte[]> SYNC_BYTES_CODEC = Codec.BYTE_BUFFER.xmap(
            buf -> {
                ByteBuffer dup = buf.duplicate();
                byte[] bytes = new byte[dup.remaining()];
                dup.get(bytes);
                return bytes;
            },
            ByteBuffer::wrap
    );

    private static volatile ETSyncMode defaultSyncMode = ETSyncMode.CHUNK_BATCH;

    private final ETManagedHolder managedHolder;

    protected ETManagedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
        this.managedHolder = new ETManagedHolder(this);
    }

    public static ETSyncMode getDefaultSyncMode() {
        return defaultSyncMode;
    }

    public static void setDefaultSyncMode(ETSyncMode mode) {
        defaultSyncMode = Objects.requireNonNull(mode, "mode");
    }

    @Override
    public final ETManagedHolder getManagedHolder() {
        return managedHolder;
    }

    /**
     * Returns the incremental sync strategy for this block entity (defaults to {@link #getDefaultSyncMode()},
     * initially {@link ETSyncMode#CHUNK_BATCH}). Subclasses may override per block entity.
     */
    public ETSyncMode getSyncMode() {
        return defaultSyncMode;
    }

    /**
     * Marks this block entity dirty for chunk persistence ({@link #setChanged()}).
     */
    public void markDirty() {
        setChanged();
    }

    /**
     * Convenience helper that marks both chunk persistence dirty ({@link #setChanged()})
     * and the given {@code @AutoSync} field(s) dirty for client synchronization.
     */
    public void markDirty(String... syncFieldNames) {
        setChanged();
        if (syncFieldNames != null && syncFieldNames.length > 0) {
            markSyncDirty(syncFieldNames);
        }
    }

    // --- Persistence (isolated under "auto_manage_data") ---

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (managedHolder.hasPersistFields()) {
            ValueOutput child = output.child(AUTO_MANAGE_DATA_KEY);
            managedHolder.save(child);
            if (child.isEmpty()) {
                output.discard(AUTO_MANAGE_DATA_KEY);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        if (managedHolder.hasPersistFields()) {
            input.child(AUTO_MANAGE_DATA_KEY).ifPresent(managedHolder::load);
        }
    }

    // --- Initial Chunk Sync & Direct Packet Sync ---

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (managedHolder.hasSyncFields()) {
            RegistryAccess access = registries instanceof RegistryAccess ra ? ra : currentRegistryAccess();
            byte[] syncBytes = managedHolder.writeFullSyncBytes(access);
            if (syncBytes.length > 0) {
                tag.putByteArray(AUTO_MANAGE_SYNC_KEY, syncBytes);
            }
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(ValueInput input) {
        if (managedHolder.hasSyncFields()) {
            input.read(AUTO_MANAGE_SYNC_KEY, SYNC_BYTES_CODEC)
                    .ifPresent(bytes -> managedHolder.readSyncBytes(bytes, currentRegistryAccess()));
        }
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        if (!managedHolder.hasSyncFields()) {
            return null;
        }
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ValueInput valueInput) {
        handleUpdateTag(valueInput);
    }

    @Override
    public void onManagedSyncRequested() {
        if (!(this.level instanceof ServerLevel serverLevel) || this.isRemoved()) {
            return;
        }
        if (getSyncMode() == ETSyncMode.CHUNK_BATCH) {
            ETChunkSyncBatcher.enqueue(serverLevel, this);
        } else {
            managedHolder.clearDirtySyncFields();
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void scheduleRenderUpdate() {
        if (this.level != null && this.level.isClientSide()) {
            requestModelDataUpdate();
            BlockState state = getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_IMMEDIATE);
        }
    }

    private RegistryAccess currentRegistryAccess() {
        return this.level != null ? this.level.registryAccess() : RegistryAccess.EMPTY;
    }
}
