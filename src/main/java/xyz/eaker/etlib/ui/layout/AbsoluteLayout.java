package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Pixel-exact and edge-pinned positioning container.
 *
 * <p>Designed for two key use cases:
 * <ul>
 *   <li>Recipe layouts where slots, arrows, flames, and custom drawables live at exact {@code (x, y)} coordinates</li>
 *   <li>Full-screen overlays (e.g. JIV ingredient/bookmark sidebars) positioned via dynamic {@link Rect} suppliers or edge pins</li>
 * </ul>
 */
public class AbsoluteLayout extends UIElement {

    public sealed interface IPlacement permits FixedPos, Pinned, DynamicRect {}

    public record FixedPos(int x, int y) implements IPlacement {}

    public record Pinned(Integer left, Integer top, Integer right, Integer bottom) implements IPlacement {}

    public record DynamicRect(Supplier<Rect> boundsSupplier) implements IPlacement {}

    private final Map<UIElement, IPlacement> placements = new HashMap<>();
    private final Map<UIElement, Rect> resolvedRects = new HashMap<>();

    public AbsoluteLayout() {
        hitTestable(false);
    }

    /**
     * Adds a child positioned at exact local coordinates {@code (x, y)}.
     */
    public AbsoluteLayout put(UIElement child, int x, int y) {
        Objects.requireNonNull(child, "child must not be null");
        placements.put(child, new FixedPos(x, y));
        if (!children.contains(child)) {
            addChild(child);
        } else {
            markLayoutDirty();
        }
        return this;
    }

    /**
     * Adds a child whose local bounding rectangle (x, y, width, height) is supplied dynamically on each layout pass.
     */
    public AbsoluteLayout put(UIElement child, Supplier<Rect> boundsSupplier) {
        Objects.requireNonNull(child, "child must not be null");
        Objects.requireNonNull(boundsSupplier, "boundsSupplier must not be null");
        placements.put(child, new DynamicRect(boundsSupplier));
        if (!children.contains(child)) {
            addChild(child);
        } else {
            markLayoutDirty();
        }
        return this;
    }

    /**
     * Adds a child pinned relative to the container's inner edges (null = unconstrained on that edge).
     */
    public AbsoluteLayout putPinned(UIElement child, Integer left, Integer top, Integer right, Integer bottom) {
        Objects.requireNonNull(child, "child must not be null");
        placements.put(child, new Pinned(left, top, right, bottom));
        if (!children.contains(child)) {
            addChild(child);
        } else {
            markLayoutDirty();
        }
        return this;
    }

    public AbsoluteLayout setPosition(UIElement child, int x, int y) {
        return put(child, x, y);
    }

    @Override
    public boolean removeChild(UIElement child) {
        placements.remove(child);
        resolvedRects.remove(child);
        return super.removeChild(child);
    }

    @Override
    public void clearChildren() {
        placements.clear();
        resolvedRects.clear();
        super.clearChildren();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        resolvedRects.clear();
        Constraints inner = constraints.deflate(padding);
        int availW = inner.hasBoundedWidth() ? inner.maxW() : Constraints.UNBOUNDED;
        int availH = inner.hasBoundedHeight() ? inner.maxH() : Constraints.UNBOUNDED;

        boolean tightW = constraints.hasBoundedWidth() && constraints.minW() == constraints.maxW();
        boolean tightH = constraints.hasBoundedHeight() && constraints.minH() == constraints.maxH();

        int maxRight = 0;
        int maxBottom = 0;

        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            IPlacement p = placements.getOrDefault(child, new FixedPos(0, 0));

            if (p instanceof DynamicRect dr) {
                Rect r = dr.boundsSupplier().get();
                if (r == null) {
                    r = Rect.ZERO;
                }
                int w = Math.max(0, r.width());
                int h = Math.max(0, r.height());
                Size s = child.measure(Constraints.tight(w, h));
                resolvedRects.put(child, new Rect(r.x(), r.y(), s.width(), s.height()));
                maxRight = Math.max(maxRight, r.x() + s.width());
                maxBottom = Math.max(maxBottom, r.y() + s.height());
            } else if (p instanceof Pinned pin) {
                Integer wPinned = (pin.left() != null && pin.right() != null && tightW)
                        ? Math.max(0, availW - pin.left() - pin.right())
                        : null;
                Integer hPinned = (pin.top() != null && pin.bottom() != null && tightH)
                        ? Math.max(0, availH - pin.top() - pin.bottom())
                        : null;

                int maxChildW = wPinned != null
                        ? wPinned
                        : (inner.hasBoundedWidth()
                                ? Math.max(0, availW - (pin.left() != null ? pin.left() : 0) - (pin.right() != null ? pin.right() : 0))
                                : Constraints.UNBOUNDED);
                int maxChildH = hPinned != null
                        ? hPinned
                        : (inner.hasBoundedHeight()
                                ? Math.max(0, availH - (pin.top() != null ? pin.top() : 0) - (pin.bottom() != null ? pin.bottom() : 0))
                                : Constraints.UNBOUNDED);

                Constraints childConstraints = new Constraints(
                        wPinned != null ? wPinned : 0,
                        maxChildW,
                        hPinned != null ? hPinned : 0,
                        maxChildH
                );
                Size s = child.measure(childConstraints);

                int leftPad = pin.left() != null ? pin.left() : 0;
                int rightPad = pin.right() != null ? pin.right() : 0;
                int topPad = pin.top() != null ? pin.top() : 0;
                int bottomPad = pin.bottom() != null ? pin.bottom() : 0;
                maxRight = Math.max(maxRight, leftPad + s.width() + rightPad);
                maxBottom = Math.max(maxBottom, topPad + s.height() + bottomPad);
            } else if (p instanceof FixedPos fp) {
                int maxChildW = inner.hasBoundedWidth() ? Math.max(0, availW - fp.x()) : Constraints.UNBOUNDED;
                int maxChildH = inner.hasBoundedHeight() ? Math.max(0, availH - fp.y()) : Constraints.UNBOUNDED;
                Size s = child.measure(Constraints.loose(maxChildW, maxChildH));
                resolvedRects.put(child, new Rect(fp.x(), fp.y(), s.width(), s.height()));
                maxRight = Math.max(maxRight, fp.x() + s.width());
                maxBottom = Math.max(maxBottom, fp.y() + s.height());
            }
        }

        int desiredW = tightW ? constraints.maxW() : maxRight + padding.horizontal();
        int desiredH = tightH ? constraints.maxH() : maxBottom + padding.vertical();
        return new Size(desiredW, desiredH);
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int innerW = Math.max(0, measuredSize.width() - padding.horizontal());
        int innerH = Math.max(0, measuredSize.height() - padding.vertical());
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            IPlacement p = placements.getOrDefault(child, new FixedPos(0, 0));
            if (p instanceof Pinned pin) {
                Size s = child.measuredSize();
                int x;
                if (pin.left() != null) {
                    x = pin.left();
                } else if (pin.right() != null) {
                    x = Math.max(0, innerW - pin.right() - s.width());
                } else {
                    x = 0;
                }
                int y;
                if (pin.top() != null) {
                    y = pin.top();
                } else if (pin.bottom() != null) {
                    y = Math.max(0, innerH - pin.bottom() - s.height());
                } else {
                    y = 0;
                }
                child.layout(padding.left() + x, padding.top() + y, globalX, globalY);
            } else {
                Rect r = resolvedRects.getOrDefault(child, Rect.ZERO);
                child.layout(padding.left() + r.x(), padding.top() + r.y(), globalX, globalY);
            }
        }
    }
}
