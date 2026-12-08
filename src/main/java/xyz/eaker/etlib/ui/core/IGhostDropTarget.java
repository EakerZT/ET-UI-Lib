package xyz.eaker.etlib.ui.core;

/**
 * Implemented by widgets (e.g. ghost item/fluid slots) that can accept dragged ingredients
 * from recipe viewers such as JIV.
 */
public interface IGhostDropTarget {

    /**
     * Global bounds of the drop target (used for drop highlight and hit-testing).
     */
    Rect dropBounds();

    /**
     * Returns true if this target is currently visible, enabled, and within clip bounds.
     */
    boolean canAcceptDrop(Object ingredient);

    /**
     * Applies the dropped ingredient (e.g. sends a C2S filter update).
     *
     * @return true if the drop was accepted.
     */
    boolean acceptDrop(Object ingredient);
}
