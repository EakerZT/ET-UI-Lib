package xyz.eaker.etlib.ui.core;

/**
 * Render/hitTest z-layers managed by UIRoot.
 * Render order: BASE -> SIDE_OVERLAY -> POPOVER -> TOOLTIP.
 * HitTest order: reverse (TOOLTIP -> POPOVER -> SIDE_OVERLAY -> BASE).
 */
public enum OverlayLayer {
    /** Future EndlessTech built-in recipe viewer / side panel. */
    SIDE_OVERLAY,
    /** Popovers, context menus, dropdowns, modal dialogs. */
    POPOVER,
    /** Hover tooltips (typically non-hit-testable). */
    TOOLTIP
}
