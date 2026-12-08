package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal linear layout supporting gap, cross-axis alignment, and flex weight distribution.
 */
public class Row extends UIElement {

    private int gap = 0;
    private Align alignCross = Align.START;

    public Row gap(int gap) {
        this.gap = gap;
        markLayoutDirty();
        return this;
    }

    public Row alignCross(Align alignCross) {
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
        int usedWidth = totalGap;
        int maxCross = 0;
        float totalWeight = 0f;

        // Pass 1: measure non-weighted children
        for (UIElement child : visibleChildren) {
            if (child.flexWeight() > 0f) {
                totalWeight += child.flexWeight();
                usedWidth += child.margin().horizontal();
            } else {
                Align effectiveAlign = child.alignSelf() != null ? child.alignSelf() : alignCross;
                int minChildH = (effectiveAlign == Align.STRETCH && inner.hasBoundedHeight())
                        ? Math.max(0, inner.maxH() - child.margin().vertical())
                        : 0;
                int maxChildH = inner.hasBoundedHeight()
                        ? Math.max(0, inner.maxH() - child.margin().vertical())
                        : Constraints.UNBOUNDED;
                Constraints childConstraints = new Constraints(
                        0,
                        inner.hasBoundedWidth() ? Math.max(0, inner.maxW() - usedWidth - child.margin().horizontal()) : Constraints.UNBOUNDED,
                        minChildH,
                        maxChildH
                );
                Size s = child.measure(childConstraints);
                usedWidth += s.width() + child.margin().horizontal();
                maxCross = Math.max(maxCross, s.height() + child.margin().vertical());
            }
        }

        // Pass 2: distribute remaining width among weighted children
        if (totalWeight > 0f) {
            int remaining = inner.hasBoundedWidth() ? Math.max(0, inner.maxW() - usedWidth) : 0;
            float remainingWeight = totalWeight;
            int remainingPixels = remaining;
            for (UIElement child : visibleChildren) {
                if (child.flexWeight() <= 0f) continue;
                int share = remainingWeight <= child.flexWeight()
                        ? remainingPixels
                        : Math.min(remainingPixels, Math.round(remainingPixels * (child.flexWeight() / remainingWeight)));
                remainingPixels = Math.max(0, remainingPixels - share);
                remainingWeight -= child.flexWeight();
                Align effectiveAlign = child.alignSelf() != null ? child.alignSelf() : alignCross;
                int minChildH = (effectiveAlign == Align.STRETCH && inner.hasBoundedHeight())
                        ? Math.max(0, inner.maxH() - child.margin().vertical())
                        : 0;
                int maxChildH = inner.hasBoundedHeight()
                        ? Math.max(0, inner.maxH() - child.margin().vertical())
                        : Constraints.UNBOUNDED;
                Constraints childConstraints = new Constraints(
                        share,
                        share,
                        minChildH,
                        maxChildH
                );
                Size s = child.measure(childConstraints);
                usedWidth += s.width();
                maxCross = Math.max(maxCross, s.height() + child.margin().vertical());
            }
        }

        return new Size(usedWidth + padding.horizontal(), maxCross + padding.vertical());
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int cursorX = padding.left();
        int innerHeight = Math.max(0, measuredSize.height() - padding.vertical());
        boolean first = true;

        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            if (!first) cursorX += gap;
            first = false;

            int x = cursorX + child.margin().left();
            Align effectiveAlign = child.alignSelf() != null ? child.alignSelf() : alignCross;
            int childH = child.measuredSize().height();
            int y = switch (effectiveAlign) {
                case CENTER -> padding.top() + (innerHeight - childH) / 2;
                case END -> padding.top() + innerHeight - childH - child.margin().bottom();
                case START, STRETCH -> padding.top() + child.margin().top();
            };

            child.layout(x, y, globalX, globalY);
            cursorX += child.measuredSize().width() + child.margin().horizontal();
        }
    }
}
