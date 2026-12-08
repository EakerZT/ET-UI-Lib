package xyz.eaker.etlib.api.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import xyz.eaker.etlib.ui.neoforge.ETDynamicMenu;
import xyz.eaker.etlib.ui.neoforge.ETDynamicScreen;

/**
 * Central registry and opener for {@link ETUIFactory} instances backed by ETLib's
 * single generic {@link ETDynamicMenu} and {@link ETDynamicScreen}.
 *
 * <p>{@link ETBlockEntityUIFactory#INSTANCE} is registered automatically. Downstream mods
 * can register custom factories (such as a {@code MachineUIFactory}) via
 * {@link #registerFactory(ETUIFactory)}.
 */
public final class ETUIManager {

    private static final Map<Identifier, ETUIFactory<?>> FACTORIES = new ConcurrentHashMap<>();

    static {
        registerFactory(ETBlockEntityUIFactory.INSTANCE);
    }

    private ETUIManager() {}

    /**
     * Registers a custom {@link ETUIFactory}. Must be called on both server and client
     * (e.g. during mod initialization) before opening any UI with that factory.
     */
    public static <D, F extends ETUIFactory<D>> F registerFactory(F factory) {
        Objects.requireNonNull(factory, "factory");
        ETUIFactory<?> existing = FACTORIES.putIfAbsent(factory.id(), factory);
        if (existing != null && existing != factory) {
            throw new IllegalArgumentException("Duplicate ETUIFactory id: " + factory.id());
        }
        return factory;
    }

    public static ETUIFactory<?> factory(Identifier id) {
        return id != null ? FACTORIES.get(id) : null;
    }

    public static Collection<ETUIFactory<?>> factories() {
        return Collections.unmodifiableCollection(FACTORIES.values());
    }

    /**
     * Removes a registered factory (primarily intended for tests).
     */
    public static void unregisterFactory(Identifier id) {
        if (id != null) {
            FACTORIES.remove(id);
        }
    }

    /**
     * Opens a dynamic UI on the server using {@code factory} and {@code data}.
     */
    public static <D> void open(ETUIFactory<D> factory, ServerPlayer player, D data) {
        Objects.requireNonNull(factory, "factory");
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(data, "data");

        if (FACTORIES.get(factory.id()) != factory) {
            throw new IllegalStateException("ETUIFactory is not registered in ETUIManager: " + factory.id());
        }
        IETUIBaseHolder<D> holder = factory.resolveHolder(data);
        if (holder == null) {
            throw new IllegalArgumentException(
                    "Factory " + factory.id() + " could not resolve an IETUIBaseHolder for data: " + data);
        }

        Component title = factory.title(data);
        if (title == null) {
            title = Component.empty();
        }
        SimpleMenuProvider provider = new SimpleMenuProvider(
                (containerId, playerInventory, p) -> new ETDynamicMenu(containerId, playerInventory, factory, data),
                title
        );
        player.openMenu(provider, buf -> {
            buf.writeIdentifier(factory.id());
            factory.writeData(data, buf);
        });
    }

    /**
     * Convenience overload safe to call on either logical side: opens on the server
     * and safely no-ops on the client.
     */
    public static <D> boolean open(ETUIFactory<D> factory, Player player, D data) {
        if (player instanceof ServerPlayer serverPlayer) {
            open(factory, serverPlayer, data);
            return true;
        }
        return false;
    }
}
