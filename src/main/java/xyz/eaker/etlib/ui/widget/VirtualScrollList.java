package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.ObservableList;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Virtualized vertical scroll list / grid that materializes and mounts ONLY the rows currently
 * visible within the viewport. Supports thousands of items (e.g. warehouse terminals or logistics
 * target lists) with O(visible) memory and layout cost, and pairs directly with {@link ScrollBar}.
 */
public class VirtualScrollList<T> extends UIElement {

    private final Supplier<List<T>> dataSupplier;
    private final BiFunction<Integer, T, UIElement> itemBuilder;
    private final State<Float> scrollOffset = State.of(0f);

    private int columns = 1;
    private int rowHeight = 18;
    private int colGap = 0;
    private int rowGap = 0;
    private int scrollStep = 18;
    private int contentHeight = 0;

    // Cache of currently mounted visible item indices -> widget
    private final Map<Integer, UIElement> mountedItems = new HashMap<>();
    private final Map<Integer, T> mountedData = new HashMap<>();
    private int firstVisibleIndex = 0;
    private int lastVisibleIndex = -1;

    public VirtualScrollList(ObservableList<T> items, BiFunction<Integer, T, UIElement> itemBuilder) {
        this(items::view, itemBuilder);
    }

    public VirtualScrollList(Supplier<List<T>> dataSupplier, BiFunction<Integer, T, UIElement> itemBuilder) {
        this.dataSupplier = Objects.requireNonNull(dataSupplier);
        this.itemBuilder = Objects.requireNonNull(itemBuilder);
        clipChildren(true);
        bindEffect(() -> {
            // Track reactive list/state reads so data mutations automatically invalidate layout
            List<T> snapshot = this.dataSupplier.get();
            if (snapshot != null) {
                snapshot.size();
            }
            markLayoutDirty();
        });
    }

    public VirtualScrollList<T> columns(int columns) {
        this.columns = Math.max(1, columns);
        markLayoutDirty();
        return this;
    }

    public VirtualScrollList<T> rowHeight(int rowHeight) {
        this.rowHeight = Math.max(1, rowHeight);
        this.scrollStep = Math.max(1, rowHeight);
        markLayoutDirty();
        return this;
    }

    public VirtualScrollList<T> gap(int colGap, int rowGap) {
        this.colGap = Math.max(0, colGap);
        this.rowGap = Math.max(0, rowGap);
        markLayoutDirty();
        return this;
    }

    public VirtualScrollList<T> scrollStep(int pixelsPerNotch) {
        this.scrollStep = Math.max(1, pixelsPerNotch);
        return this;
    }

    public State<Float> scrollOffsetState() {
        return scrollOffset;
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
        return max <= 0 ? 0f : Math.max(0f, Math.min(1f, scrollOffset.peek() / max));
    }

    public void setScrollProgress(float progress) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        scrollOffset.set(clamped * maxScroll());
        markLayoutDirty();
    }

    public void scrollBy(float deltaPixels) {
        int max = maxScroll();
        float next = Math.max(0f, Math.min(max, scrollOffset.peek() + deltaPixels));
        if (next != scrollOffset.peek()) {
            scrollOffset.set(next);
            markLayoutDirty();
        }
    }

    public int mountedItemCount() {
        return mountedItems.size();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        List<T> items = dataSupplier.get();
        int count = items != null ? items.size() : 0;
        int totalRows = count == 0 ? 0 : (count + columns - 1) / columns;
        int rowStride = rowHeight + rowGap;
        this.contentHeight = totalRows == 0 ? 0 : totalRows * rowStride - rowGap;

        Constraints inner = constraints.deflate(padding);
        int viewportW = inner.hasBoundedWidth() ? inner.maxW() : columns * rowHeight + Math.max(0, columns - 1) * colGap;
        int viewportH = inner.hasBoundedHeight() ? Math.min(contentHeight, inner.maxH()) : contentHeight;
        if (fixedHeight != null) {
            viewportH = Math.max(0, fixedHeight - padding.vertical());
        }

        int maxScroll = Math.max(0, contentHeight - viewportH);
        if (scrollOffset.peek() > maxScroll) {
            scrollOffset.set((float) maxScroll);
        }

        int offsetY = Math.round(scrollOffset.peek());
        int firstRow = rowStride > 0 ? Math.max(0, offsetY / rowStride) : 0;
        int lastRow = rowStride > 0 ? Math.min(Math.max(0, totalRows - 1), (offsetY + viewportH) / rowStride) : -1;

        this.firstVisibleIndex = totalRows == 0 ? 0 : firstRow * columns;
        this.lastVisibleIndex = totalRows == 0 ? -1 : Math.min(count - 1, (lastRow + 1) * columns - 1);

        syncVisibleChildren(items, viewportW);

        return new Size(viewportW + padding.horizontal(), viewportH + padding.vertical());
    }

    private void syncVisibleChildren(List<T> items, int viewportW) {
        int cellW = columns == 1
                ? viewportW
                : Math.max(1, (viewportW - Math.max(0, columns - 1) * colGap) / columns);
        Constraints cellConstraints = Constraints.tight(cellW, rowHeight);

        // Unmount out-of-range or data-changed children
        var it = mountedItems.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            int idx = entry.getKey();
            boolean inRange = items != null && idx >= firstVisibleIndex && idx <= lastVisibleIndex && idx < items.size();
            boolean sameItem = inRange && Objects.equals(mountedData.get(idx), items.get(idx));
            if (!sameItem) {
                removeChild(entry.getValue());
                it.remove();
                mountedData.remove(idx);
            }
        }

        if (items == null || lastVisibleIndex < firstVisibleIndex) return;

        for (int idx = firstVisibleIndex; idx <= lastVisibleIndex; idx++) {
            T data = items.get(idx);
            UIElement child = mountedItems.get(idx);
            if (child == null) {
                child = itemBuilder.apply(idx, data);
                if (child == null) continue;
                mountedItems.put(idx, child);
                mountedData.put(idx, data);
                addChild(child);
            }
            child.measure(cellConstraints);
        }
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int viewportW = Math.max(0, measuredSize.width() - padding.horizontal());
        int cellW = columns == 1
                ? viewportW
                : Math.max(1, (viewportW - Math.max(0, columns - 1) * colGap) / columns);
        int offsetY = Math.round(scrollOffset.peek());
        int rowStride = rowHeight + rowGap;

        for (Map.Entry<Integer, UIElement> entry : mountedItems.entrySet()) {
            int idx = entry.getKey();
            UIElement child = entry.getValue();
            int row = idx / columns;
            int col = idx % columns;
            int relX = padding.left() + col * (cellW + colGap);
            int relY = padding.top() + row * rowStride - offsetY;
            child.layout(relX, relY, globalX, globalY);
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
