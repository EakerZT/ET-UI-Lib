package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Overlapping stack container (like Flutter Stack / Android FrameLayout).
 * Supports per-child 2D alignment via {@link #put(UIElement, Align, Align)}.
 */
public class Stack extends UIElement {

    private record StackAlign(Align x, Align y) {}

    private Align defaultAlign = Align.START;
    private final Map<UIElement, StackAlign> childAlignments = new HashMap<>();

    public Stack align(Align align) {
        this.defaultAlign = align != null ? align : Align.START;
        markLayoutDirty();
        return this;
    }

    public Stack put(UIElement child) {
        Objects.requireNonNull(child, "child must not be null");
        if (!children.contains(child)) {
            addChild(child);
        }
        return this;
    }

    public Stack put(UIElement child, Align alignX, Align alignY) {
        Objects.requireNonNull(child, "child must not be null");
        childAlignments.put(child, new StackAlign(
                alignX != null ? alignX : defaultAlign,
                alignY != null ? alignY : defaultAlign
        ));
        if (!children.contains(child)) {
            addChild(child);
        } else {
            markLayoutDirty();
        }
        return this;
    }

    @Override
    public boolean removeChild(UIElement child) {
        childAlignments.remove(child);
        return super.removeChild(child);
    }

    @Override
    public void clearChildren() {
        childAlignments.clear();
        super.clearChildren();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Constraints inner = constraints.deflate(padding);
        int availW = inner.hasBoundedWidth() ? inner.maxW() : Constraints.UNBOUNDED;
        int availH = inner.hasBoundedHeight() ? inner.maxH() : Constraints.UNBOUNDED;
        int maxW = 0;
        int maxH = 0;
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            StackAlign sa = childAlignments.get(child);
            Align fallback = child.alignSelf() != null ? child.alignSelf() : defaultAlign;
            Align ax = sa != null ? sa.x() : fallback;
            Align ay = sa != null ? sa.y() : fallback;
            int childMaxW = inner.hasBoundedWidth() ? Math.max(0, availW - child.margin().horizontal()) : Constraints.UNBOUNDED;
            int childMaxH = inner.hasBoundedHeight() ? Math.max(0, availH - child.margin().vertical()) : Constraints.UNBOUNDED;
            int childMinW = (ax == Align.STRETCH && inner.hasBoundedWidth()) ? childMaxW : 0;
            int childMinH = (ay == Align.STRETCH && inner.hasBoundedHeight()) ? childMaxH : 0;
            Size s = child.measure(new Constraints(childMinW, childMaxW, childMinH, childMaxH));
            maxW = Math.max(maxW, s.width() + child.margin().horizontal());
            maxH = Math.max(maxH, s.height() + child.margin().vertical());
        }
        return new Size(maxW + padding.horizontal(), maxH + padding.vertical());
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int innerW = Math.max(0, measuredSize.width() - padding.horizontal());
        int innerH = Math.max(0, measuredSize.height() - padding.vertical());
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            StackAlign sa = childAlignments.get(child);
            Align fallback = child.alignSelf() != null ? child.alignSelf() : defaultAlign;
            Align ax = sa != null ? sa.x() : fallback;
            Align ay = sa != null ? sa.y() : fallback;
            int cw = child.measuredSize().width();
            int ch = child.measuredSize().height();
            int x = switch (ax) {
                case CENTER -> padding.left() + (innerW - cw) / 2;
                case END -> padding.left() + innerW - cw - child.margin().right();
                case START, STRETCH -> padding.left() + child.margin().left();
            };
            int y = switch (ay) {
                case CENTER -> padding.top() + (innerH - ch) / 2;
                case END -> padding.top() + innerH - ch - child.margin().bottom();
                case START, STRETCH -> padding.top() + child.margin().top();
            };
            child.layout(x, y, globalX, globalY);
        }
    }
}
