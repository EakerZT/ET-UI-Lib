package xyz.eaker.etlib.ui.sync;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Pure C2S semantic action / RPC handler (e.g. "clear crafting grid", "cycle voltage tier").
 */
public class SyncAction<T> implements ISyncHandler {

    private final ISyncCodec<T> codec;
    private final Consumer<T> serverHandler;
    private String boundKey;
    private SyncManager manager;

    public SyncAction(ISyncCodec<T> codec, Consumer<T> serverHandler) {
        this.codec = Objects.requireNonNull(codec);
        this.serverHandler = Objects.requireNonNull(serverHandler);
    }

    public static SyncAction<Void> of(Runnable serverHandler) {
        Objects.requireNonNull(serverHandler);
        return new SyncAction<>(ISyncCodec.UNIT, ignored -> serverHandler.run());
    }

    void bind(String key, SyncManager manager) {
        this.boundKey = key;
        this.manager = manager;
    }

    public void invoke() {
        invoke(null);
    }

    public void invoke(T payload) {
        if (manager == null || boundKey == null) {
            throw new IllegalStateException("SyncAction is not registered in a SyncManager");
        }
        manager.sendActionToServer(boundKey, codec.toBytes(payload));
    }

    @Override
    public void detectAndSendChanges(String key, ISyncTransport transport, boolean forceInitial) {
        // Actions are C2S only
    }

    @Override
    public void readFromServer(byte[] payload) {
        // Actions are C2S only
    }

    @Override
    public void handleClientAction(byte[] payload) {
        serverHandler.accept(codec.fromBytes(payload));
    }
}
