package xyz.eaker.etlib.ui.sync;

/**
 * Unit of client-server synchronization registered inside a SyncManager.
 */
public interface ISyncHandler {

    /**
     * Called every tick on the server (e.g. inside AbstractContainerMenu#broadcastChanges).
     * Sends a delta packet via transport only when the underlying server value changed.
     */
    void detectAndSendChanges(String key, ISyncTransport transport, boolean forceInitial);

    /**
     * Called on the client when an S2C delta packet arrives for this handler.
     */
    void readFromServer(byte[] payload);

    /**
     * Called on the server when a C2S action packet arrives for this handler.
     */
    default void handleClientAction(byte[] payload) {}
}
