package xyz.eaker.etlib.ui.neoforge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.UITheme;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Supplier;
import xyz.eaker.etlib.api.ui.ETMenu;
import xyz.eaker.etlib.api.ui.ETSlot;
import xyz.eaker.etlib.api.ui.ETUIContext;
import xyz.eaker.etlib.api.ui.ETUIFactory;
import xyz.eaker.etlib.api.ui.ETUIManager;
import xyz.eaker.etlib.api.ui.IETUIBaseHolder;
import xyz.eaker.etlib.neoforge.ETLibMod;

/**
 * Single generic {@link ETMenu} automatically registered by {@link ETLibMod} to host
 * any {@link ETUIFactory} + {@link IETUIBaseHolder} UI on both server and client.
 */
public final class ETDynamicMenu extends ETMenu {

    private static final Logger LOGGER = LoggerFactory.getLogger(ETDynamicMenu.class);

    private final ETUIFactory<Object> factory;
    private final Object data;
    private final Level initialLevel;
    private final IETUIBaseHolder<?> initialHolder;
    private final UIElement builtUI;
    private final UITheme theme;

    @SuppressWarnings("unchecked")
    public <D> ETDynamicMenu(int containerId, Inventory playerInventory, ETUIFactory<D> factory, D data) {
        super(ETLibMod.DYNAMIC_MENU.get(), containerId, playerInventory.player);
        this.factory = (ETUIFactory<Object>) Objects.requireNonNull(factory, "factory");
        this.data = Objects.requireNonNull(data, "data");
        this.initialLevel = player.level();

        boolean isClient = initialLevel.isClientSide();
        IETUIBaseHolder<D> holder = factory.resolveHolder(data);
        this.initialHolder = holder;
        if (holder == null) {
            LOGGER.warn("ETUIFactory {} could not resolve holder on {} for data {}",
                    factory.id(), isClient ? "client" : "server", data);
            this.builtUI = isClient ? ETUI.column() : null;
            this.theme = null;
            return;
        }

        ETUIContext<D> ctx = new ETUIContext<>(
                data,
                player,
                playerInventory,
                isClient,
                this.syncManager,
                new ETUIContext.ISlotRegistrar() {
                    @Override
                    public <S extends Slot> S addGroupedSlot(S slot, String groupName) {
                        return ETDynamicMenu.this.addGroupedSlot(slot, groupName);
                    }

                    @Override
                    public ETSlot addNamedSlot(String key, ETSlot slot, String groupName) {
                        return ETDynamicMenu.this.addNamedSlot(key, slot, groupName);
                    }

                    @Override
                    public ETSlot getOrCreateSlot(String key, Supplier<ETSlot> factory, String groupName) {
                        return ETDynamicMenu.this.getOrCreateSlot(key, factory, groupName);
                    }

                    @Override
                    public void addPlayerInventorySlots(Inventory inv) {
                        ETDynamicMenu.this.addPlayerInventorySlots(inv);
                    }
                },
                new ETUIContext.IMenuHooks() {
                    @Override
                    public Runnable addSlotClickHandler(ETMenu.ISlotClickHandler handler) {
                        return ETDynamicMenu.this.addSlotClickHandler(handler);
                    }

                    @Override
                    public Runnable addPickAllPredicate(BiPredicate<ItemStack, Slot> predicate) {
                        return ETDynamicMenu.this.addPickAllPredicate(predicate);
                    }

                    @Override
                    public Runnable addQuickMoveHandler(ETMenu.IQuickMoveHandler handler) {
                        return ETDynamicMenu.this.addQuickMoveHandler(handler);
                    }

                    @Override
                    public Runnable addBroadcastListener(Runnable listener) {
                        return ETDynamicMenu.this.addBroadcastListener(listener);
                    }

                    @Override
                    public Runnable addCloseListener(Consumer<Player> listener) {
                        return ETDynamicMenu.this.addCloseListener(listener);
                    }
                }
        );

        UIElement root = holder.buildUI(ctx);
        this.builtUI = isClient ? (root != null ? root : ETUI.column()) : null;
        this.theme = ctx.theme() != null ? ctx.theme() : factory.theme(data);
    }

    /**
     * Client-side network factory invoked by NeoForge's {@code IMenuTypeExtension}.
     */
    public static ETDynamicMenu fromNetwork(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        Identifier factoryId = buf.readIdentifier();
        ETUIFactory<?> rawFactory = ETUIManager.factory(factoryId);
        if (rawFactory == null) {
            throw new IllegalStateException("Unknown ETUIFactory id received from server: " + factoryId);
        }
        return createFromFactory(containerId, playerInventory, rawFactory, buf);
    }

    private static <D> ETDynamicMenu createFromFactory(
            int containerId,
            Inventory playerInventory,
            ETUIFactory<D> factory,
            RegistryFriendlyByteBuf buf
    ) {
        D data = factory.readData(playerInventory.player, buf);
        return new ETDynamicMenu(containerId, playerInventory, factory, data);
    }

    public UIElement builtUI() {
        return builtUI;
    }

    public UITheme theme() {
        return theme;
    }

    public ETUIFactory<?> factory() {
        return factory;
    }

    public Object data() {
        return data;
    }

    @Override
    public boolean stillValid(Player player) {
        if (initialHolder == null) {
            return false;
        }
        if (factory.requireSameHolderInstance()) {
            if (player.level() != initialLevel) {
                return false;
            }
            if (factory.resolveHolder(data) != initialHolder) {
                return false;
            }
        }
        return factory.canInteractWith(player, data);
    }
}
