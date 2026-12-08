package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;

/**
 * Vertical pixel-level smooth ScrollView with scissor clipping and reactive scroll offset.
 * Can be paired with an external ScrollBar ear via the shared scrollRatio State.
 */
public class ScrollView extends UIElement {

    private final State<Float> scrollOffset = State.of(0f);
    private int contentHeight = 0;
    private int scrollStep = 12;

    public ScrollView() {
        clipChildren(true);
    }

    public State<Float> scrollOffsetState() {
        return scrollOffset;
    }

    public ScrollView scrollStep(int pixelsPerNotch) {
        this.scrollStep = Math.max(1, pixelsPerNotch);
        return this;
    }

    public int contentHeight() {
        return contentHeight;
    }

    public int maxScroll() {
        int viewportH = Math.max(0, measuredSize.height() - padding.vertical());
        return Math.max(0, contentHeight - viewportH);
    }

    public boolean canScroll() {
        return maxScroll() > 0;
    }

    public float scrollProgress() {
        int max = maxScroll();
        return max <= 0 ? 0f : Math.max(0f, Math.min(1f, scrollOffset.get() / max));
    }

    public void setScrollProgress(float progress) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        scrollOffset.set(clamped * maxScroll());
        markLayoutDirty();
    }

    public void scrollBy(float deltaPixels) {
        int max = maxScroll();
        float next = Math.max(0f, Math.min(max, scrollOffset.get() + deltaPixels));
        if (next != scrollOffset.get()) {
            scrollOffset.set(next);
            markLayoutDirty();
        }
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Constraints inner = constraints.deflate(padding);
        int maxW = inner.hasBoundedWidth() ? inner.maxW() : Constraints.UNBOUNDED;
        Constraints childConstraints = new Constraints(0, maxW, 0, Constraints.UNBOUNDED);

        int w = 0;
        int totalH = 0;
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            Size s = child.measure(childConstraints);
            w = Math.max(w, s.width() + child.margin().horizontal());
            totalH += s.height() + child.margin().vertical();
        }
        this.contentHeight = totalH;

        int viewportH = inner.hasBoundedHeight() ? Math.min(totalH, inner.maxH()) : totalH;
        // Clamp existing scroll offset if content shrank
        if (scrollOffset.get() > Math.max(0, totalH - viewportH)) {
            scrollOffset.set((float) Math.max(0, totalH - viewportH));
        }
        return new Size(w + padding.horizontal(), viewportH + padding.vertical());
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int offsetY = Math.round(scrollOffset.get());
        int cursorY = padding.top() - offsetY;
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            child.layout(
                    padding.left() + child.margin().left(),
                    cursorY + child.margin().top(),
                    globalX,
                    globalY
            );
            cursorY += child.measuredSize().height() + child.margin().vertical();
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (event instanceof IUIEvent.MouseScroll scroll && canScroll()) {
            scrollBy((float) (-scroll.deltaY() * scrollStep));
            scroll.consume();
            return;
        }
        super.onEvent(event);
    }
}
