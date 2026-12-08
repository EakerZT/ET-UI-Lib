package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical linear layout supporting gap, cross-axis alignment, and flex weight distribution.
 */
public class Column extends UIElement {

    private int gap = 0;
    private Align alignCross = Align.START;

    public Column gap(int gap) {
        this.gap = gap;
        markLayoutDirty();
        return this;
    }

    public Column alignCross(Align alignCross) {
        this.alignCross = alignCross;
        markLayoutDirty();
        return this;
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Constraints inner = constraints.deflate(padding);
        List<UIElement> visibleChildren = new ArrayList<>();
        for (UIElement c : children) {
            if (c.isVisible()) visibleChildren.add(c);
        }
        if (visibleChildren.isEmpty()) {
            return new Size(padding.horizontal(), padding.vertical());
        }

        int totalGap = gap * Math.max(0, visibleChildren.size() - 1);
        int usedHeight = totalGap;
        int maxCross = 0;
        float totalWeight = 0f;

        // Pass 1: measure non-weighted children
        for (UIElement child : visibleChildren) {
            if (child.flexWeight() > 0f) {
                totalWeight += child.flexWeight();
                usedHeight += child.margin().vertical();
            } else {
                Align effectiveAlign = child.alignSelf() != null ? child.alignSelf() : alignCross;
                int minChildW = (effectiveAlign == Align.STRETCH && inner.hasBoundedWidth())
                        ? Math.max(0, inner.maxW() - child.margin().horizontal())
                        : 0;
                int maxChildW = inner.hasBoundedWidth()
                        ? Math.max(0, inner.maxW() - child.margin().horizontal())
                        : Constraints.UNBOUNDED;
                Constraints childConstraints = new Constraints(
                        minChildW,
                        maxChildW,
                        0,
                        inner.hasBoundedHeight() ? Math.max(0, inner.maxH() - usedHeight - child.margin().vertical()) : Constraints.UNBOUNDED
                );
                Size s = child.measure(childConstraints);
                usedHeight += s.height() + child.margin().vertical();
                maxCross = Math.max(maxCross, s.width() + child.margin().horizontal());
            }
        }

        // Pass 2: distribute remaining height among weighted children
        if (totalWeight > 0f) {
            int remaining = inner.hasBoundedHeight() ? Math.max(0, inner.maxH() - usedHeight) : 0;
            float remainingWeight = totalWeight;
            int remainingPixels = remaining;
            for (UIElement child : visibleChildren) {
                if (child.flexWeight() <= 0f) continue;
                int share = remainingWeight <= child.flexWeight()
                        ? remainingPixels
                        : Math.min(remainingPixels, Math.round(remainingPixels * (child.flexWeight() / remainingWeight)));
                remainingPixels = Math.max(0, remainingPixels - share);
                remainingWeight -= child.flexWeight();
                Constraints childConstraints = new Constraints(
                        0,
                        inner.hasBoundedWidth() ? Math.max(0, inner.maxW() - child.margin().horizontal()) : Constraints.UNBOUNDED,
                        share,
                        share
                );
                Size s = child.measure(childConstraints);
                usedHeight += s.height();
                maxCross = Math.max(maxCross, s.width() + child.margin().horizontal());
            }
        }

        return new Size(maxCross + padding.horizontal(), usedHeight + padding.vertical());
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int cursorY = padding.top();
        int innerWidth = Math.max(0, measuredSize.width() - padding.horizontal());
        boolean first = true;

        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            if (!first) cursorY += gap;
            first = false;

            int y = cursorY + child.margin().top();
            Align effectiveAlign = child.alignSelf() != null ? child.alignSelf() : alignCross;
            int childW = child.measuredSize().width();
            int x = switch (effectiveAlign) {
                case CENTER -> padding.left() + (innerWidth - childW) / 2;
                case END -> padding.left() + innerWidth - childW - child.margin().right();
                case START, STRETCH -> padding.left() + child.margin().left();
            };

            child.layout(x, y, globalX, globalY);
            cursorY += child.measuredSize().height() + child.margin().vertical();
        }
    }
}
