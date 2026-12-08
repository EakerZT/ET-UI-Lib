package xyz.eaker.etlib.api.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.neoforge.ETDynamicScreen;

/**
 * Declares a dynamic container UI directly on a domain object (such as a {@code BlockEntity}
 * or custom machine), avoiding per-screen {@link ETMenu} and {@link ETContainerScreen} subclasses.
 *
 * <p>{@link #buildUI(ETUIContext)} is executed on both server and client when the UI opens:
 * the server collects registered {@code SyncValue}/{@code SyncAction}/{@code ETSlot} bindings,
 * while the client additionally mounts the returned {@link UIElement} tree into {@link ETDynamicScreen}.
 *
 * @param <D> locator payload type resolved by an {@link ETUIFactory}
 */
@FunctionalInterface
public interface IETUIBaseHolder<D> {

    /**
     * Builds the declarative UI tree (typically {@code ETUI.window(...)}) and registers
     * any container slots or sync bindings on {@code ctx}.
     */
    UIElement buildUI(ETUIContext<D> ctx);

    /**
     * Checks whether {@code player} may continue interacting with this ETUI.
     */
    default boolean stillValid(Player player, D data) {
        return true;
    }

    /**
     * Optional vanilla container title sent in the open-screen packet.
     */
    default Component uiTitle(D data) {
        return Component.empty();
    }
}
