package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.sync.SyncedRowWindow;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;

/**
 * Scrollable grid of real container {@link SlotWidget}s (or arbitrary fixed-size cells)
 * driven by a synchronized {@link SyncedRowWindow}.
 *
 * <p>Only cells belonging to {@code [topRow, topRow + visibleRows)} are marked visible and laid out
 * inside the grid viewport; off-window cells are hidden so {@code ETContainerScreen} automatically
 * moves their backing {@code ETSlot}s offscreen while server-side {@code activeWhen} enforces the
 * exact same visible row range.
 */
public class ScrollableSlotGrid extends UIElement {

    private final SyncedRowWindow window;
    private final List<UIElement> cells;
    private int cellWidth = 18;
    private int cellHeight = 18;
    private int gapX = 0;
    private int gapY = 0;

    public ScrollableSlotGrid(SyncedRowWindow window, List<? extends UIElement> cells) {
        this.window = Objects.requireNonNull(window, "window");
        Objects.requireNonNull(cells, "cells");
        this.cells = new ArrayList<>(cells);
        for (UIElement cell : this.cells) {
            if (cell != null) {
                addChild(cell);
            }
        }
        clipChildren(true);
        refreshVisibleRows();
        bindLifecycle(() -> window.topRowState().subscribe(ignored -> refreshVisibleRows()));
    }

    public static ScrollableSlotGrid ofKeys(SyncedRowWindow window, List<String> slotKeys, String groupName) {
        Objects.requireNonNull(slotKeys, "slotKeys");
        List<UIElement> widgets = new ArrayList<>(slotKeys.size());
        for (String key : slotKeys) {
            widgets.add(new SlotWidget(key, groupName));
        }
        return new ScrollableSlotGrid(window, widgets);
    }

    public static ScrollableSlotGrid of(SyncedRowWindow window, IntFunction<? extends UIElement> cellFactory) {
        Objects.requireNonNull(cellFactory, "cellFactory");
        int count = window.totalItems();
        List<UIElement> widgets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            widgets.add(cellFactory.apply(i));
        }
        return new ScrollableSlotGrid(window, widgets);
    }

    public ScrollableSlotGrid cellSize(int width, int height) {
        this.cellWidth = Math.max(1, width);
        this.cellHeight = Math.max(1, height);
        markLayoutDirty();
        return this;
    }

    public ScrollableSlotGrid gap(int gapX, int gapY) {
        this.gapX = Math.max(0, gapX);
        this.gapY = Math.max(0, gapY);
        markLayoutDirty();
        return this;
    }

    public SyncedRowWindow window() {
        return window;
    }

    public boolean canScroll() {
        return window.canScroll();
    }

    public float scrollProgress() {
        return window.scrollProgress();
    }

    public void setScrollProgress(float progress) {
        window.setScrollProgress(progress);
    }

    public void refreshVisibleRows() {
        int top = window.topRow();
        int cols = window.columns();
        int endRow = top + window.visibleRows();
        for (int i = 0; i < cells.size(); i++) {
            UIElement cell = cells.get(i);
            if (cell == null) continue;
            int row = i / cols;
            boolean vis = row >= top && row < endRow;
            cell.visible(vis);
        }
        markLayoutDirty();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int cols = window.columns();
        int rows = window.visibleRows();
        int w = cols * cellWidth + Math.max(0, cols - 1) * gapX;
        int h = rows * cellHeight + Math.max(0, rows - 1) * gapY;
        Constraints cellConstraints = Constraints.tight(cellWidth, cellHeight);
        for (UIElement cell : cells) {
            if (cell != null && cell.isVisible()) {
                cell.measure(cellConstraints);
            }
        }
        return new Size(w, h);
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int top = window.topRow();
        int cols = window.columns();
        int endRow = top + window.visibleRows();
        for (int i = 0; i < cells.size(); i++) {
            UIElement cell = cells.get(i);
            if (cell == null) continue;
            int row = i / cols;
            if (row < top || row >= endRow || !cell.isVisible()) {
                continue;
            }
            int col = i % cols;
            int localX = col * (cellWidth + gapX);
            int localY = (row - top) * (cellHeight + gapY);
            cell.layout(localX, localY, globalX, globalY);
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (event instanceof IUIEvent.MouseScroll scroll && window.canScroll()) {
            int delta = scroll.deltaY() < 0 ? 1 : (scroll.deltaY() > 0 ? -1 : 0);
            if (delta != 0) {
                window.scrollByRows(delta);
                scroll.consume();
                return;
            }
        }
        super.onEvent(event);
    }
}
