package xyz.eaker.etlib.ui.core;

import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Manages layered overlays (SidePanel, Popover, Modal, Tooltip) with automatic
 * viewport edge flipping, occlusion, and click-outside dismissal.
 */
public class OverlayStack {

    private final UIRoot root;
    private final Map<OverlayLayer, List<OverlayEntry>> layers = new EnumMap<>(OverlayLayer.class);

    public OverlayStack(UIRoot root) {
        this.root = root;
        for (OverlayLayer layer : OverlayLayer.values()) {
            layers.put(layer, new ArrayList<>());
        }
    }

    public OverlayEntry push(OverlayEntry entry) {
        entry.content().attachRoot(root);
        layers.get(entry.layer()).add(entry);
        root.markLayoutDirty();
        return entry;
    }

    public boolean remove(OverlayEntry entry) {
        List<OverlayEntry> list = layers.get(entry.layer());
        boolean removed = list.remove(entry);
        if (removed) {
            entry.content().attachRoot(null);
            entry.notifyDismissed();
            root.markLayoutDirty();
        }
        return removed;
    }

    public void clear(OverlayLayer layer) {
        List<OverlayEntry> list = layers.get(layer);
        if (list.isEmpty()) return;
        List<OverlayEntry> copy = new ArrayList<>(list);
        list.clear();
        for (OverlayEntry e : copy) {
            e.content().attachRoot(null);
            e.notifyDismissed();
        }
        root.markLayoutDirty();
    }

    public List<OverlayEntry> entries(OverlayLayer layer) {
        return List.copyOf(layers.get(layer));
    }

    public boolean hasOverlays(OverlayLayer layer) {
        return !layers.get(layer).isEmpty();
    }

    /**
     * Automatically dismisses any overlay whose {@link OverlayEntry#anchorElement()} has been
     * unmounted from {@link #root} or hidden (including via an invisible ancestor, e.g. tab switch).
     */
    public void pruneDetachedOverlays() {
        for (OverlayLayer layer : OverlayLayer.values()) {
            List<OverlayEntry> list = layers.get(layer);
            if (list.isEmpty()) continue;
            List<OverlayEntry> toRemove = null;
            for (OverlayEntry entry : list) {
                UIElement anchor = entry.anchorElement();
                if (anchor != null && (anchor.root() != root || !isEffectivelyVisible(anchor))) {
                    if (toRemove == null) toRemove = new ArrayList<>();
                    toRemove.add(entry);
                }
            }
            if (toRemove != null) {
                for (OverlayEntry entry : toRemove) {
                    remove(entry);
                }
            }
        }
    }

    private static boolean isEffectivelyVisible(UIElement element) {
        UIElement cur = element;
        while (cur != null) {
            if (!cur.isVisible()) return false;
            cur = cur.parent();
        }
        return true;
    }

    public void layoutAll(int screenWidth, int screenHeight) {
        pruneDetachedOverlays();
        Constraints screenConstraints = Constraints.loose(screenWidth, screenHeight);
        for (OverlayLayer layer : OverlayLayer.values()) {
            for (OverlayEntry entry : layers.get(layer)) {
                UIElement content = entry.content();
                Size size = content.measure(screenConstraints);
                Rect anchor = entry.anchorSupplier() != null ? entry.anchorSupplier().get() : null;

                int x;
                int y;
                if (anchor == null) {
                    // Center on screen (e.g. Modal Dialog)
                    x = (screenWidth - size.width()) / 2;
                    y = (screenHeight - size.height()) / 2;
                } else {
                    int[] pos = computeAnchoredPosition(anchor, size, entry.placement(), entry.offset(), screenWidth, screenHeight);
                    x = pos[0];
                    y = pos[1];
                }
                content.layout(x, y, 0, 0);
            }
        }
    }

    private int[] computeAnchoredPosition(
            Rect anchor,
            Size size,
            PopoverPlacement placement,
            int offset,
            int screenW,
            int screenH
    ) {
        int x;
        int y;
        PopoverPlacement resolved = placement != null ? placement : PopoverPlacement.BOTTOM;

        // Auto-flip if overflowing viewport edge
        switch (resolved) {
            case BOTTOM -> {
                if (anchor.bottom() + offset + size.height() > screenH && anchor.y() - offset - size.height() >= 0) {
                    resolved = PopoverPlacement.TOP;
                }
            }
            case TOP -> {
                if (anchor.y() - offset - size.height() < 0 && anchor.bottom() + offset + size.height() <= screenH) {
                    resolved = PopoverPlacement.BOTTOM;
                }
            }
            case RIGHT -> {
                if (anchor.right() + offset + size.width() > screenW && anchor.x() - offset - size.width() >= 0) {
                    resolved = PopoverPlacement.LEFT;
                }
            }
            case LEFT -> {
                if (anchor.x() - offset - size.width() < 0 && anchor.right() + offset + size.width() <= screenW) {
                    resolved = PopoverPlacement.RIGHT;
                }
            }
        }

        switch (resolved) {
            case BOTTOM -> {
                x = anchor.x();
                y = anchor.bottom() + offset;
            }
            case TOP -> {
                x = anchor.x();
                y = anchor.y() - offset - size.height();
            }
            case RIGHT -> {
                x = anchor.right() + offset;
                y = anchor.y();
            }
            case LEFT -> {
                x = anchor.x() - offset - size.width();
                y = anchor.y();
            }
            default -> {
                x = anchor.x();
                y = anchor.bottom() + offset;
            }
        }

        // Clamp within screen bounds
        x = Math.max(2, Math.min(x, Math.max(2, screenW - size.width() - 2)));
        y = Math.max(2, Math.min(y, Math.max(2, screenH - size.height() - 2)));
        return new int[]{x, y};
    }

    public void renderAll(IUICanvas canvas, int screenWidth, int screenHeight) {
        for (OverlayLayer layer : OverlayLayer.values()) {
            for (OverlayEntry entry : layers.get(layer)) {
                if (entry.dimBackground()) {
                    int scrim = entry.isModal()
                            ? canvas.theme().modalBackdrop()
                            : canvas.theme().popoverBackdrop();
                    canvas.fillRect(0, 0, screenWidth, screenHeight, scrim);
                }
                entry.content().render(canvas);
            }
        }
    }

    /**
     * Reverse hitTest from top-most overlay down.
     * Returns null if no overlay was hit (and no modal blocked the click).
     */
    public HitResult hitTest(double mx, double my) {
        OverlayLayer[] all = OverlayLayer.values();
        for (int li = all.length - 1; li >= 0; li--) {
            List<OverlayEntry> list = layers.get(all[li]);
            for (int i = list.size() - 1; i >= 0; i--) {
                OverlayEntry entry = list.get(i);
                UIElement hit = entry.content().hitTest(mx, my);
                if (hit != null) {
                    return new HitResult(hit, entry, false);
                }
                if (entry.dimBackground()) {
                    return new HitResult(null, entry, true);
                }
            }
        }
        return null;
    }

    /**
     * Dismisses dismissible pinned tooltips and popovers when clicking outside them.
     * Returns true if any overlay was dismissed.
     */
    public boolean dismissOutsideClick(double mx, double my) {
        boolean dismissedAny = dismissOutsideClickInLayer(OverlayLayer.TOOLTIP, mx, my);
        if (dismissedAny) {
            return true;
        }
        return dismissOutsideClickInLayer(OverlayLayer.POPOVER, mx, my);
    }

    private boolean dismissOutsideClickInLayer(OverlayLayer layer, double mx, double my) {
        List<OverlayEntry> list = layers.get(layer);
        if (list.isEmpty()) return false;

        boolean dismissedAny = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            OverlayEntry entry = list.get(i);
            if (!entry.dismissOnOutsideClick()) continue;
            if (!entry.content().globalRect().contains(mx, my)) {
                remove(entry);
                dismissedAny = true;
            } else {
                // Clicked inside this overlay; stop dismissing lower overlays
                break;
            }
        }
        return dismissedAny;
    }

    public record HitResult(UIElement element, OverlayEntry entry, boolean blockedByModal) {}
}
