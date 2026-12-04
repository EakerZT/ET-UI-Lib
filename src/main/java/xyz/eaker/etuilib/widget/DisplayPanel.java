package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.layout.Column;
import xyz.eaker.etuilib.layout.ScrollView;
import xyz.eaker.etuilib.render.ThemeSlot;
import xyz.eaker.etuilib.render.IUICanvas;

/**
 * Recessed dark information display panel (e.g. multiblock controller status screen).
 * Uses {@link ThemeSlot#INPUT} or procedural dark recessed border and optionally wraps content
 * in a vertical {@link ScrollView}.
 */
public class DisplayPanel extends Column {

    private final ScrollView scrollView;
    private final Column contentColumn;

    public DisplayPanel() {
        this(true);
    }

    public DisplayPanel(boolean scrollable) {
        padding(4);
        if (scrollable) {
            this.contentColumn = new Column().gap(2);
            this.scrollView = new ScrollView();
            this.scrollView.weight(1f);
            this.scrollView.addChild(contentColumn);
            super.addChild(scrollView);
        } else {
            this.scrollView = null;
            this.contentColumn = null;
        }
    }

    public ScrollView scrollView() {
        return scrollView;
    }

    public DisplayPanel addLine(UIElement element) {
        if (contentColumn != null) {
            contentColumn.addChild(element);
        } else {
            super.addChild(element);
        }
        return this;
    }

    public DisplayPanel clearLines() {
        if (contentColumn != null) {
            contentColumn.clearChildren();
        } else {
            super.clearChildren();
        }
        return this;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        if (background != null) return;
        int tint = effectiveTint();
        if (!canvas.drawThemed(ThemeSlot.INPUT, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint)) {
            var t = canvas.theme();
            canvas.fillRect(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBg());
            canvas.drawBorder(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBorder());
        }
    }
}
