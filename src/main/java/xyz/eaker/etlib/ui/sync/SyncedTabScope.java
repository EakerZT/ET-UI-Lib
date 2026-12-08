package xyz.eaker.etlib.ui.sync;

import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.widget.DynamicTabController;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Server-authoritative active tab coordinator backed by a bidirectional {@link SyncValue}{@code <String>}.
 *
 * <p>Provides a single source of truth for which tab is active on both server and client so
 * tab-scoped slots, Shift-click routing, and {@link SyncAction} handlers all validate against
 * the same server active tab ID.
 */
public final class SyncedTabScope {

    private final SyncManager syncManager;
    private final Predicate<String> canSelectTab;
    private final SyncValue<String> activeTabSync;
    private String serverActiveTab;

    public SyncedTabScope(SyncManager syncManager, String syncKey, String initialTabId) {
        this(syncManager, syncKey, initialTabId, null);
    }

    public SyncedTabScope(
            SyncManager syncManager,
            String syncKey,
            String initialTabId,
            Predicate<String> canSelectTab
    ) {
        this.syncManager = Objects.requireNonNull(syncManager, "syncManager");
        Objects.requireNonNull(syncKey, "syncKey");
        this.serverActiveTab = initialTabId != null ? initialTabId : "";
        this.canSelectTab = canSelectTab != null ? canSelectTab : id -> id != null && !id.isEmpty();
        this.activeTabSync = syncManager.syncValue(
                syncKey,
                SyncValue.readWrite(
                        ISyncCodec.STRING,
                        this.serverActiveTab,
                        () -> this.serverActiveTab,
                        requested -> {
                            if (requested != null && this.canSelectTab.test(requested)) {
                                this.serverActiveTab = requested;
                            }
                        }
                )
        );
    }

    /**
     * Returns the currently active tab ID (authoritative on server, synced on client).
     */
    public String activeTabId() {
        return syncManager.isClient() ? activeTabSync.get() : serverActiveTab;
    }

    /**
     * Reactive client-side state of the synced active tab ID.
     */
    public State<String> activeTabState() {
        return activeTabSync.state();
    }

    /**
     * Returns {@code true} if {@code tabId} is the currently active tab.
     */
    public boolean isActive(String tabId) {
        return tabId != null && tabId.equals(activeTabId());
    }

    /**
     * Requests switching to {@code tabId}. On client, sends a sync update to the server;
     * on server, updates immediately if permitted by {@code canSelectTab}.
     */
    public void select(String tabId) {
        if (tabId == null) {
            return;
        }
        if (syncManager.isClient()) {
            activeTabSync.requestChange(tabId);
        } else if (canSelectTab.test(tabId)) {
            serverActiveTab = tabId;
        }
    }

    /**
     * Registers a tab-scoped {@link SyncAction} that only executes on the server when {@code tabId}
     * is the active tab.
     */
    public <T> SyncAction<T> tabAction(String tabId, String key, ISyncCodec<T> codec, Consumer<T> handler) {
        Objects.requireNonNull(tabId, "tabId");
        Objects.requireNonNull(handler, "handler");
        return syncManager.syncTabAction(tabId, key, new SyncAction<>(codec, payload -> {
            if (isActive(tabId)) {
                handler.accept(payload);
            }
        }));
    }

    /**
     * Registers a parameterless tab-scoped {@link SyncAction} guarded by {@link #isActive(String)}.
     */
    public SyncAction<Void> tabAction(String tabId, String key, Runnable handler) {
        Objects.requireNonNull(tabId, "tabId");
        Objects.requireNonNull(handler, "handler");
        return syncManager.syncTabAction(tabId, key, SyncAction.of(() -> {
            if (isActive(tabId)) {
                handler.run();
            }
        }));
    }

    /**
     * Registers a tab-namespaced {@link SyncValue}.
     */
    public <T> SyncValue<T> tabValue(String tabId, String key, SyncValue<T> value) {
        return syncManager.syncTabValue(tabId, key, value);
    }

    /**
     * Bidirectionally binds a client {@link DynamicTabController} to this synced tab scope.
     * Returns an unregister handle.
     */
    public Runnable bindController(DynamicTabController controller) {
        Objects.requireNonNull(controller, "controller");
        AtomicBoolean syncing = new AtomicBoolean(false);

        String initial = activeTabId();
        if (initial != null && !initial.isEmpty()) {
            syncing.set(true);
            try {
                controller.select(initial);
            } finally {
                syncing.set(false);
            }
        }

        Runnable unsubController = controller.activeTabId().subscribe(id -> {
            if (id != null && syncing.compareAndSet(false, true)) {
                try {
                    select(id);
                } finally {
                    syncing.set(false);
                }
            }
        });

        Runnable unsubSync = activeTabSync.state().subscribe(id -> {
            if (id != null && syncing.compareAndSet(false, true)) {
                try {
                    controller.select(id);
                } finally {
                    syncing.set(false);
                }
            }
        });

        return () -> {
            unsubController.run();
            unsubSync.run();
        };
    }
}
