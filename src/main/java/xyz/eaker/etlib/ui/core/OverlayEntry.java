package xyz.eaker.etlib.ui.core;

import java.util.function.Supplier;

/**
 * Represents a floating overlay element (Popover, Dialog, SidePanel, Tooltip).
 */
public final class OverlayEntry {

    private final OverlayLayer layer;
    private final UIElement content;
    private final UIElement anchorElement;
    private final Supplier<Rect> anchorSupplier;
    private final PopoverPlacement placement;
    private final int offset;
    private final boolean dismissOnOutsideClick;
    private final boolean modal;
    private final boolean dimBackground;
    private final Runnable onDismiss;

    public OverlayEntry(
            OverlayLayer layer,
            UIElement content,
            Supplier<Rect> anchorSupplier,
            PopoverPlacement placement,
            int offset,
            boolean dismissOnOutsideClick,
            boolean modal,
            Runnable onDismiss
    ) {
        this(layer, content, anchorSupplier, placement, offset, dismissOnOutsideClick, modal, modal, onDismiss);
    }

    public OverlayEntry(
            OverlayLayer layer,
            UIElement content,
            Supplier<Rect> anchorSupplier,
            PopoverPlacement placement,
            int offset,
            boolean dismissOnOutsideClick,
            boolean modal,
            boolean dimBackground,
            Runnable onDismiss
    ) {
        this(layer, content, null, anchorSupplier, placement, offset, dismissOnOutsideClick, modal, dimBackground, onDismiss);
    }

    public OverlayEntry(
            OverlayLayer layer,
            UIElement content,
            UIElement anchorElement,
            Supplier<Rect> anchorSupplier,
            PopoverPlacement placement,
            int offset,
            boolean dismissOnOutsideClick,
            boolean modal,
            boolean dimBackground,
            Runnable onDismiss
    ) {
        this.layer = layer;
        this.content = content;
        this.anchorElement = anchorElement;
        this.anchorSupplier = anchorSupplier != null ? anchorSupplier : (anchorElement != null ? anchorElement::globalRect : null);
        this.placement = placement;
        this.offset = offset;
        this.dismissOnOutsideClick = dismissOnOutsideClick;
        this.modal = modal;
        this.dimBackground = dimBackground;
        this.onDismiss = onDismiss;
    }

    public OverlayLayer layer() {
        return layer;
    }

    public UIElement content() {
        return content;
    }

    /**
     * Optional anchor element whose mount/visibility lifecycle controls automatic dismissal
     * of this overlay when the anchor is unmounted (e.g. tab switch) or hidden.
     */
    public UIElement anchorElement() {
        return anchorElement;
    }

    public Supplier<Rect> anchorSupplier() {
        return anchorSupplier;
    }

    public PopoverPlacement placement() {
        return placement;
    }

    public int offset() {
        return offset;
    }

    public boolean dismissOnOutsideClick() {
        return dismissOnOutsideClick;
    }

    public boolean isModal() {
        return modal;
    }

    public boolean dimBackground() {
        return dimBackground || modal;
    }

    public void notifyDismissed() {
        if (onDismiss != null) {
            onDismiss.run();
        }
    }
}
