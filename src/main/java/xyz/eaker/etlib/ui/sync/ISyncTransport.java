package xyz.eaker.etlib.ui.sync;

/**
 * Network transport bridge between SyncManager and NeoForge 26.x CustomPacketPayload.
 */
public interface ISyncTransport {

    /** Server -> Client state delta packet. */
    void sendToClient(String key, byte[] payload);

    /** Client -> Server semantic action / RPC packet. */
    void sendToServer(String key, byte[] payload);
}
