package xyz.eaker.etlib.api.ui;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import xyz.eaker.etlib.ui.render.UITheme;

import java.util.Objects;
import xyz.eaker.etlib.ui.neoforge.ETDynamicMenu;
import xyz.eaker.etlib.ui.neoforge.ETDynamicScreen;

/**
 * Extensible factory bridging a lightweight locator payload {@code D} (such as a {@link ETPosUIData})
 * to an {@link IETUIBaseHolder} on both server and client, sharing ETLib's single generic
 * {@link ETDynamicMenu} and {@link ETDynamicScreen}.
 *
 * <p>Downstream mods can implement custom factories (for example a {@code MachineUIFactory})
 * and register them via {@link ETUIManager#registerFactory(ETUIFactory)}.
 */
public abstract class ETUIFactory<D> {

    private final Identifier id;

    protected ETUIFactory(Identifier id) {
        this.id = Objects.requireNonNull(id, "factory id");
    }

    public final Identifier id() {
        return id;
    }

    /**
     * Writes the locator data into the open-menu buffer on the server.
     */
    public abstract void writeData(D data, RegistryFriendlyByteBuf buf);

    /**
     * Reconstructs the locator data from the open-menu buffer on the client.
     */
    public abstract D readData(Player player, RegistryFriendlyByteBuf buf);

    /**
     * Resolves the {@link IETUIBaseHolder} on either server or client from {@code data}.
     * Return {@code null} if the target object is missing or invalid.
     */
    public abstract IETUIBaseHolder<D> resolveHolder(D data);

    /**
     * Checks whether {@code player} may continue interacting with the opened ETUI.
     */
    public boolean canInteractWith(Player player, D data) {
        IETUIBaseHolder<D> holder = resolveHolder(data);
        return holder != null && holder.stillValid(player, data);
    }

    /**
     * When {@code true} (the default), {@link ETDynamicMenu#stillValid(Player)} verifies that
     * {@code player} remains in the same {@link net.minecraft.world.level.Level} and that
     * {@link #resolveHolder(Object)} still resolves to the exact same holder instance captured
     * when the menu opened. Override to {@code false} only for factories that construct fresh
     * stateless holder wrappers on each call.
     */
    public boolean requireSameHolderInstance() {
        return true;
    }

    /**
     * Returns the container title sent to the client.
     */
    public Component title(D data) {
        IETUIBaseHolder<D> holder = resolveHolder(data);
        return holder != null ? holder.uiTitle(data) : Component.empty();
    }

    /**
     * Optional per-screen theme override (used when {@link ETUIContext#theme()} is not set).
     */
    public UITheme theme(D data) {
        return null;
    }

    /**
     * Opens the dynamic UI on the server for {@code player}.
     */
    public void open(ServerPlayer player, D data) {
        ETUIManager.open(this, player, data);
    }

    /**
     * Convenience overload safe to call from shared server/client interaction callbacks
     * (such as {@code Block.useWithoutItem}): opens on the server and safely no-ops on the client.
     *
     * @return {@code true} if opened on the server, {@code false} on the client
     */
    public boolean open(Player player, D data) {
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, data);
            return true;
        }
        return false;
    }
}
