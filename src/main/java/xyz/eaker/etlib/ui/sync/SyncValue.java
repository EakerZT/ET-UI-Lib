package xyz.eaker.etlib.ui.sync;

import xyz.eaker.etlib.ui.core.State;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Reactive server-authoritative value synced S2C on change, with optional C2S request updates.
 * Client UI widgets simply read/subscribe to {@link #state()}.
 */
public class SyncValue<T> implements ISyncHandler {

    private final ISyncCodec<T> codec;
    private final Supplier<T> serverGetter;
    private final Consumer<T> serverSetter;
    private final State<T> clientState;

    private T lastSentValue;
    private boolean initialized = false;
    private String boundKey;
    private SyncManager manager;

    public SyncValue(ISyncCodec<T> codec, T initialValue, Supplier<T> serverGetter, Consumer<T> serverSetter) {
        this.codec = Objects.requireNonNull(codec);
        this.serverGetter = serverGetter;
        this.serverSetter = serverSetter;
        this.clientState = State.of(initialValue);
    }

    public static <T> SyncValue<T> readOnly(ISyncCodec<T> codec, T initial, Supplier<T> serverGetter) {
        return new SyncValue<>(codec, initial, serverGetter, null);
    }

    public static <T> SyncValue<T> readWrite(ISyncCodec<T> codec, T initial, Supplier<T> serverGetter, Consumer<T> serverSetter) {
        return new SyncValue<>(codec, initial, serverGetter, serverSetter);
    }

    void bind(String key, SyncManager manager) {
        this.boundKey = key;
        this.manager = manager;
    }

    public State<T> state() {
        return clientState;
    }

    public T get() {
        return clientState.get();
    }

    /**
     * Called by client UI to request a value change on the server.
     * Server validates/applies it in {@link #handleClientAction(byte[])} and syncs back via S2C.
     */
    public void requestChange(T desiredValue) {
        if (manager == null || boundKey == null) {
            throw new IllegalStateException("SyncValue is not registered in a SyncManager");
        }
        manager.sendActionToServer(boundKey, codec.toBytes(desiredValue));
    }

    @Override
    public void detectAndSendChanges(String key, ISyncTransport transport, boolean forceInitial) {
        if (serverGetter == null) return;
        T current = serverGetter.get();
        if (forceInitial || !initialized || !Objects.equals(lastSentValue, current)) {
            lastSentValue = current;
            initialized = true;
            transport.sendToClient(key, codec.toBytes(current));
        }
    }

    @Override
    public void readFromServer(byte[] payload) {
        T decoded = codec.fromBytes(payload);
        clientState.set(decoded);
    }

    @Override
    public void handleClientAction(byte[] payload) {
        if (serverSetter == null) return;
        T decoded = codec.fromBytes(payload);
        serverSetter.accept(decoded);
    }
}
