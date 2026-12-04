package xyz.eaker.etuilib.layout;

import xyz.eaker.etuilib.core.Align;
import xyz.eaker.etuilib.core.Constraints;
import xyz.eaker.etuilib.core.Size;
import xyz.eaker.etuilib.core.UIElement;

/**
 * Overlapping stack container (like Flutter Stack / Android FrameLayout).
 */
public class Stack extends UIElement {

    private Align defaultAlign = Align.START;

    public Stack align(Align align) {
        this.defaultAlign = align;
        markLayoutDirty();
        return this;
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Constraints inner = constraints.deflate(padding);
        int maxW = 0;
        int maxH = 0;
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            Size s = child.measure(inner);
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
            Align align = child.alignSelf() != null ? child.alignSelf() : defaultAlign;
            int cw = child.measuredSize().width();
            int ch = child.measuredSize().height();
            int x = switch (align) {
                case CENTER -> padding.left() + (innerW - cw) / 2;
                case END -> padding.left() + innerW - cw - child.margin().right();
                case START, STRETCH -> padding.left() + child.margin().left();
            };
            int y = switch (align) {
                case CENTER -> padding.top() + (innerH - ch) / 2;
                case END -> padding.top() + innerH - ch - child.margin().bottom();
                case START, STRETCH -> padding.top() + child.margin().top();
            };
            child.layout(x, y, globalX, globalY);
        }
    }
}
