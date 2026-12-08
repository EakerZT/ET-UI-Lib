package xyz.eaker.etlib.api.manager;

import org.jspecify.annotations.Nullable;

/**
 * Core interface implemented by any object whose fields participate in ETLib AutoManage
 * ({@link ETManagedBlockEntity}, {@link ETManagedSavedData}, or nested component objects).
 */
public interface IETManaged {

    /**
     * Returns this instance's {@link ETManagedHolder}. Must consistently return the same holder
     * instance for the lifetime of this object.
     */
    ETManagedHolder getManagedHolder();

    /**
     * Optional parent {@link IETManaged} host for nested component objects.
     * When non-null, calling {@link #markSyncDirty(String...)} on this child automatically bubbles
     * up to mark the corresponding parent {@code @AutoSync} field dirty.
     */
    default @Nullable IETManaged getParentSyncObject() {
        return null;
    }

    /**
     * Marks one or more {@code @AutoSync} fields dirty for incremental client synchronization.
     * Does NOT mark chunk/world persistence dirty (orthogonal to {@code BlockEntity#setChanged()}).
     */
    default void markSyncDirty(String... fieldNames) {
        getManagedHolder().markSyncDirty(fieldNames);
    }

    /**
     * Marks every {@code @AutoSync} field on this object dirty for client synchronization.
     */
    default void markAllSyncDirty() {
        getManagedHolder().markAllSyncDirty();
    }

    /**
     * Callback invoked on the root managed object whenever one or more {@code @AutoSync} fields
     * are marked dirty on the server.
     */
    default void onManagedSyncRequested() {
    }

    /**
     * Callback invoked on the client when at least one {@code @AutoSync @AutoRerender} field
     * changed during packet deserialization.
     */
    default void scheduleRenderUpdate() {
    }
}
