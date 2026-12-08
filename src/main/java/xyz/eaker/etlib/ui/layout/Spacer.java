package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

/**
 * Flexible empty spacer that absorbs remaining space inside Row / Column.
 */
public class Spacer extends UIElement {

    public Spacer() {
        this(1f);
    }

    public Spacer(float weight) {
        weight(weight);
        hitTestable(false);
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int w = constraints.hasBoundedWidth() ? constraints.minW() : 0;
        int h = constraints.hasBoundedHeight() ? constraints.minH() : 0;
        return new Size(w, h);
    }
}
