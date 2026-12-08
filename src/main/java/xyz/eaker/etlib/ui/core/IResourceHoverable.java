package xyz.eaker.etlib.ui.core;

/**
 * Implemented by resource-displaying widgets (item slots, fluid slots, ghost slots,
 * virtual storage slots, multiblock output icons) so recipe viewers like JIV can query
 * the hovered resource uniformly on R/U keybinds.
 */
public interface IResourceHoverable {

    /**
     * Returns the currently displayed resource object (e.g. ItemStack, FluidStack, or custom key),
     * or {@code null} if empty.
     */
    Object hoveredResource();
}
