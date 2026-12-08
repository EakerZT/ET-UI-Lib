package xyz.eaker.etlib.ui.neoforge;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import xyz.eaker.etlib.ui.widget.GhostFluidSlot;
import xyz.eaker.etlib.ui.widget.GhostItemSlot;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Default NeoForge bindings for {@link GhostItemSlot} and {@link GhostFluidSlot}:
 * automatically wires carried cursor stacks, empty-stack conversions, native item/fluid rendering,
 * vanilla tooltips, and standard fluid container extraction (while leaving domain filtering and
 * mod-specific container sampling to caller callbacks).
 */
public final class NeoForgeGhostSlots {

    private NeoForgeGhostSlots() {}

    /**
     * Creates a {@link GhostItemSlot} pre-wired for NeoForge {@link ItemStack}s.
     * {@code onSetSample} always receives a non-null {@link ItemStack} ({@link ItemStack#EMPTY} when cleared).
     */
    public static GhostItemSlot<ItemStack> itemSlot(
            Player player,
            Supplier<ItemStack> sampleSupplier,
            Consumer<ItemStack> onSetSample
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(sampleSupplier, "sampleSupplier");
        Objects.requireNonNull(onSetSample, "onSetSample");

        GhostItemSlot<ItemStack> slot = ETUI.ghostItemSlot(
                () -> {
                    ItemStack s = sampleSupplier.get();
                    return (s == null || s.isEmpty()) ? null : s;
                },
                stack -> onSetSample.accept((stack == null || stack.isEmpty()) ? ItemStack.EMPTY : stack.copyWithCount(1))
        );
        slot.acceptFilter(raw -> raw instanceof ItemStack s && !s.isEmpty())
                .carriedItemSupplier(() -> {
                    if (player.containerMenu == null) return null;
                    ItemStack carried = player.containerMenu.getCarried();
                    return carried.isEmpty() ? null : carried;
                })
                .dropConverter(raw -> raw instanceof ItemStack s && !s.isEmpty() ? s.copyWithCount(1) : null);
        slot.tooltipItemContext(slot::hoveredResource);
        return slot;
    }

    /**
     * Creates a {@link GhostFluidSlot} pre-wired for NeoForge {@link FluidStack}s using default
     * fluid extraction (direct {@link FluidStack}/{@link FluidResource}, NeoForge {@link Capabilities.Fluid#ITEM},
     * and vanilla {@link BucketItem}).
     */
    public static GhostFluidSlot<FluidStack> fluidSlot(
            Player player,
            Supplier<FluidStack> sampleSupplier,
            Consumer<FluidStack> onSetSample
    ) {
        return fluidSlot(player, sampleSupplier, onSetSample, null);
    }

    /**
     * Creates a {@link GhostFluidSlot} pre-wired for NeoForge {@link FluidStack}s with an optional
     * mod-specific item fluid extractor invoked before standard NeoForge/vanilla extraction.
     * {@code onSetSample} always receives a non-null {@link FluidStack} ({@link FluidStack#EMPTY} when cleared).
     */
    public static GhostFluidSlot<FluidStack> fluidSlot(
            Player player,
            Supplier<FluidStack> sampleSupplier,
            Consumer<FluidStack> onSetSample,
            Function<ItemStack, FluidStack> customItemExtractor
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(sampleSupplier, "sampleSupplier");
        Objects.requireNonNull(onSetSample, "onSetSample");

        GhostFluidSlot<FluidStack> slot = ETUI.ghostFluidSlot(
                () -> {
                    FluidStack f = sampleSupplier.get();
                    return (f == null || f.isEmpty()) ? null : f;
                },
                fluid -> onSetSample.accept((fluid == null || fluid.isEmpty()) ? FluidStack.EMPTY : fluid.copy())
        );
        slot.carriedStackSupplier(() -> {
                    if (player.containerMenu == null) return null;
                    ItemStack carried = player.containerMenu.getCarried();
                    return carried.isEmpty() ? null : carried;
                })
                .fluidExtractor(raw -> extractFluid(raw, customItemExtractor));
        slot.richTooltip(() -> {
            FluidStack f = sampleSupplier.get();
            return (f != null && !f.isEmpty()) ? List.of(f.getHoverName()) : List.of();
        });
        return slot;
    }

    public static FluidStack extractFluid(Object raw, Function<ItemStack, FluidStack> customItemExtractor) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof FluidStack stack) {
            return stack.isEmpty() ? null : stack.copy();
        }
        if (raw instanceof FluidResource resource) {
            return resource.isEmpty() ? null : resource.toStack(1000);
        }
        if (raw instanceof ItemStack item && !item.isEmpty()) {
            if (customItemExtractor != null) {
                FluidStack custom = customItemExtractor.apply(item);
                if (custom != null && !custom.isEmpty()) {
                    return custom;
                }
            }
            ResourceHandler<FluidResource> handler = item.getCapability(Capabilities.Fluid.ITEM, ItemAccess.forStack(item.copyWithCount(1)));
            if (handler != null) {
                for (int i = 0; i < handler.size(); i++) {
                    FluidResource res = handler.getResource(i);
                    long amt = handler.getAmountAsLong(i);
                    if (!res.isEmpty() && amt > 0) {
                        return res.toStack((int) Math.min(Integer.MAX_VALUE, amt));
                    }
                }
            }
            if (item.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY) {
                return new FluidStack(bucket.content, 1000);
            }
        }
        return null;
    }
}
