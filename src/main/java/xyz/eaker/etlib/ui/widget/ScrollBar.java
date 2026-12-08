package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.layout.ScrollView;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Vertical scrollbar widget (works both standalone and inside a protruding WindowFrame scroll ear).
 * Binds to a normalized progress State [0.0, 1.0].
 */
public class ScrollBar extends UIElement {

    public static final int DEFAULT_TRACK_WIDTH = 14;
    public static final int VANILLA_THUMB_WIDTH = 12;
    public static final int VANILLA_THUMB_HEIGHT = 15;

    private final State<Float> progress;
    private Integer thumbHeightOverride;

    public ScrollBar(State<Float> progress) {
        this.progress = progress;
        width(DEFAULT_TRACK_WIDTH);
    }

    /**
     * Creates a ScrollBar bidirectionally synchronized with a ScrollView's scroll offset.
     */
    public static ScrollBar boundTo(ScrollView scrollView) {
        State<Float> progress = State.of(scrollView.scrollProgress());
        AtomicBoolean syncing = new AtomicBoolean(false);
        ScrollBar bar = new ScrollBar(progress);
        bar.enabledWhen(scrollView::canScroll);

        bar.bindLifecycle(() -> {
            Runnable unsubProgress = progress.subscribe(p -> {
                if (syncing.compareAndSet(false, true)) {
                    try {
                        scrollView.setScrollProgress(p != null ? p : 0f);
                    } finally {
                        syncing.set(false);
                    }
                }
            });
            Runnable unsubOffset = scrollView.scrollOffsetState().subscribe(offset -> {
                if (syncing.compareAndSet(false, true)) {
                    try {
                        progress.set(scrollView.scrollProgress());
                    } finally {
                        syncing.set(false);
                    }
                }
            });
            return () -> {
                unsubProgress.run();
                unsubOffset.run();
            };
        });

        return bar;
    }

    /**
     * Creates a ScrollBar bidirectionally synchronized with a {@link ScrollableSlotGrid}.
     */
    public static ScrollBar boundTo(ScrollableSlotGrid grid) {
        State<Float> progress = State.of(grid.scrollProgress());
        AtomicBoolean syncing = new AtomicBoolean(false);
        ScrollBar bar = new ScrollBar(progress);
        bar.enabledWhen(grid::canScroll);

        bar.bindLifecycle(() -> {
            Runnable unsubProgress = progress.subscribe(p -> {
                if (syncing.compareAndSet(false, true)) {
                    try {
                        grid.setScrollProgress(p != null ? p : 0f);
                    } finally {
                        syncing.set(false);
                    }
                }
            });
            Runnable unsubRow = grid.window().topRowState().subscribe(row -> {
                if (syncing.compareAndSet(false, true)) {
                    try {
                        progress.set(grid.scrollProgress());
                    } finally {
                        syncing.set(false);
                    }
                }
            });
            return () -> {
                unsubProgress.run();
                unsubRow.run();
            };
        });

        return bar;
    }

    /**
     * Creates a ScrollBar bidirectionally synchronized with a {@link VirtualScrollList}.
     */
    public static ScrollBar boundTo(VirtualScrollList<?> list) {
        State<Float> progress = State.of(list.scrollProgress());
        AtomicBoolean syncing = new AtomicBoolean(false);
        ScrollBar bar = new ScrollBar(progress);
        bar.enabledWhen(list::canScroll);

        bar.bindLifecycle(() -> {
            Runnable unsubProgress = progress.subscribe(p -> {
                if (syncing.compareAndSet(false, true)) {
                    try {
                        list.setScrollProgress(p != null ? p : 0f);
                    } finally {
                        syncing.set(false);
                    }
                }
            });
            Runnable unsubOffset = list.scrollOffsetState().subscribe(offset -> {
                if (syncing.compareAndSet(false, true)) {
                    try {
                        progress.set(list.scrollProgress());
                    } finally {
                        syncing.set(false);
                    }
                }
            });
            return () -> {
                unsubProgress.run();
                unsubOffset.run();
            };
        });

        return bar;
    }

    public ScrollBar thumbHeight(int thumbHeight) {
        this.thumbHeightOverride = Math.max(4, thumbHeight);
        return this;
    }

    private xyz.eaker.etlib.ui.render.UITheme activeTheme() {
        return root != null ? root.theme() : xyz.eaker.etlib.ui.render.UITheme.global();
    }

    private int resolvedThumbHeight(xyz.eaker.etlib.ui.render.UITheme t) {
        return thumbHeightOverride != null ? thumbHeightOverride : t.scrollbarThumbHeight();
    }

    public State<Float> progressState() {
        return progress;
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int h = constraints.hasBoundedHeight() ? constraints.maxH() : 108;
        return new Size(DEFAULT_TRACK_WIDTH, h);
    }

    @Override
    public xyz.eaker.etlib.ui.core.UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        if (!isEffectivelyEnabled()) return xyz.eaker.etlib.ui.core.UICursor.NOT_ALLOWED;
        if (root != null && root.pressedElement() == this) {
            return xyz.eaker.etlib.ui.core.UICursor.RESIZE_NS;
        }
        return xyz.eaker.etlib.ui.core.UICursor.POINTER;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        int tint = effectiveTint();
        // Track
        if (!canvas.drawThemed(xyz.eaker.etlib.ui.render.ThemeSlot.SCROLLBAR_TRACK, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint)) {
            canvas.drawSlotBackground(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint);
        }

        // Thumb (vanilla 12x15 creative scroller sprite by default, centered in track)
        var t = canvas.theme();
        boolean active = isEffectivelyEnabled();
        int trackPad = t.scrollbarTrackPadding();
        int thumbH = resolvedThumbHeight(t);
        int thumbW = Math.min(t.scrollbarThumbWidth(), Math.max(1, globalRect.width() - trackPad * 2));
        int thumbX = globalRect.x() + (globalRect.width() - thumbW) / 2;
        int trackH = Math.max(1, globalRect.height() - trackPad * 2 - thumbH);
        int thumbY = globalRect.y() + trackPad + Math.round(clamp01(progress.get()) * trackH);
        String thumbSlot = active
                ? xyz.eaker.etlib.ui.render.ThemeSlot.SCROLLBAR_THUMB
                : xyz.eaker.etlib.ui.render.ThemeSlot.SCROLLBAR_THUMB_DISABLED;
        if (!canvas.drawThemed(thumbSlot, thumbX, thumbY, thumbW, thumbH)) {
            canvas.drawBevelPanel(
                    thumbX,
                    thumbY,
                    thumbW,
                    thumbH,
                    active ? t.panelBg() : t.buttonDisabledBg(),
                    t.panelLight(), t.panelDark(), t.panelBorder()
            );
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (!isEffectivelyEnabled()) {
            if (event instanceof IUIEvent.MouseDown || event instanceof IUIEvent.MouseDrag || event instanceof IUIEvent.MouseScroll) {
                event.consume();
            }
            return;
        }
        if (event instanceof IUIEvent.MouseDown down) {
            updateFromMouseY(down.mouseY());
            down.consume();
            return;
        }
        if (event instanceof IUIEvent.MouseDrag drag) {
            updateFromMouseY(drag.mouseY());
            drag.consume();
            return;
        }
        if (event instanceof IUIEvent.MouseScroll scroll) {
            float next = clamp01(progress.get() - (float) scroll.deltaY() * 0.1f);
            progress.set(next);
            scroll.consume();
            return;
        }
        super.onEvent(event);
    }

    private void updateFromMouseY(double mouseY) {
        var t = activeTheme();
        int trackPad = t.scrollbarTrackPadding();
        int thumbH = resolvedThumbHeight(t);
        int usable = Math.max(1, globalRect.height() - trackPad * 2 - thumbH);
        float ratio = (float) ((mouseY - globalRect.y() - trackPad - thumbH / 2.0) / usable);
        progress.set(clamp01(ratio));
    }

    private static float clamp01(Float v) {
        if (v == null) return 0f;
        return Math.max(0f, Math.min(1f, v));
    }
}
