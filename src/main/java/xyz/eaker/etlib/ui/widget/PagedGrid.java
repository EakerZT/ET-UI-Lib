package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.ObservableList;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Exclusion-aware paged grid widget designed for recipe viewers (e.g. JIV ingredient/bookmark lists).
 *
 * <p>Computes grid cells within its bounds, skips any cell intersecting external exclusion rectangles
 * (such as potion effects, side panels, or {@code WindowFrame} ears), and materializes only the
 * current page's items with O(pageSize) cost.
 */
public class PagedGrid<T> extends UIElement {

    private final Supplier<List<T>> dataSupplier;
    private final BiFunction<Integer, T, UIElement> itemBuilder;
    private final State<Integer> currentPage = State.of(0);
    private final State<Integer> totalPages = State.of(1);

    private int cellWidth = 18;
    private int cellHeight = 18;
    private int gapX = 0;
    private int gapY = 0;
    private boolean wheelPaging = true;
    private boolean wrapPages = true;
    private Supplier<List<Rect>> exclusionRectsSupplier;

    private final List<int[]> localCellOffsets = new ArrayList<>();
    private final Map<Integer, UIElement> mountedSlots = new HashMap<>();
    private final Map<Integer, T> mountedData = new HashMap<>();
    private int pageStartIndex = 0;

    public PagedGrid(ObservableList<T> items, BiFunction<Integer, T, UIElement> itemBuilder) {
        this(items::view, itemBuilder);
    }

    public PagedGrid(Supplier<List<T>> dataSupplier, BiFunction<Integer, T, UIElement> itemBuilder) {
        this.dataSupplier = Objects.requireNonNull(dataSupplier, "dataSupplier must not be null");
        this.itemBuilder = Objects.requireNonNull(itemBuilder, "itemBuilder must not be null");
        clipChildren(true);
        bindEffect(() -> {
            List<T> snapshot = this.dataSupplier.get();
            if (snapshot != null) {
                snapshot.size();
            }
            markLayoutDirty();
        });
        bindEffect(() -> {
            currentPage.get();
            markLayoutDirty();
        });
    }

    public PagedGrid<T> cellSize(int width, int height) {
        this.cellWidth = Math.max(1, width);
        this.cellHeight = Math.max(1, height);
        markLayoutDirty();
        return this;
    }

    public PagedGrid<T> gap(int gapX, int gapY) {
        this.gapX = Math.max(0, gapX);
        this.gapY = Math.max(0, gapY);
        markLayoutDirty();
        return this;
    }

    public PagedGrid<T> exclusionRects(Supplier<List<Rect>> exclusionRectsSupplier) {
        this.exclusionRectsSupplier = exclusionRectsSupplier;
        markLayoutDirty();
        return this;
    }

    public PagedGrid<T> wheelPaging(boolean enabled) {
        this.wheelPaging = enabled;
        return this;
    }

    public PagedGrid<T> wrapPages(boolean wrap) {
        this.wrapPages = wrap;
        return this;
    }

    public State<Integer> currentPageState() {
        return currentPage;
    }

    public State<Integer> totalPagesState() {
        return totalPages;
    }

    public int currentPage() {
        return currentPage.get();
    }

    public int totalPages() {
        return totalPages.get();
    }

    public int pageSize() {
        return localCellOffsets.size();
    }

    public int mountedItemCount() {
        return mountedSlots.size();
    }

    public void setPage(int page) {
        int maxPage = Math.max(0, totalPages.peek() - 1);
        int clamped = Math.max(0, Math.min(maxPage, page));
        if (clamped != currentPage.peek()) {
            currentPage.set(clamped);
            markLayoutDirty();
        }
    }

    public void nextPage() {
        int total = Math.max(1, totalPages.peek());
        int cur = currentPage.peek();
        int next = cur + 1;
        if (next >= total) {
            next = wrapPages ? 0 : total - 1;
        }
        if (next != cur) {
            currentPage.set(next);
            markLayoutDirty();
        }
    }

    public void prevPage() {
        int total = Math.max(1, totalPages.peek());
        int cur = currentPage.peek();
        int prev = cur - 1;
        if (prev < 0) {
            prev = wrapPages ? total - 1 : 0;
        }
        if (prev != cur) {
            currentPage.set(prev);
            markLayoutDirty();
        }
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Constraints inner = constraints.deflate(padding);
        int w = inner.hasBoundedWidth() ? inner.maxW() : cellWidth;
        int h = inner.hasBoundedHeight() ? inner.maxH() : cellHeight;
        if (fixedWidth != null) {
            w = Math.max(0, fixedWidth - padding.horizontal());
        }
        if (fixedHeight != null) {
            h = Math.max(0, fixedHeight - padding.vertical());
        }
        return new Size(w + padding.horizontal(), h + padding.vertical());
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int innerW = Math.max(0, measuredSize.width() - padding.horizontal());
        int innerH = Math.max(0, measuredSize.height() - padding.vertical());
        int strideX = cellWidth + gapX;
        int strideY = cellHeight + gapY;
        int cols = strideX > 0 ? Math.max(0, (innerW + gapX) / strideX) : 0;
        int rows = strideY > 0 ? Math.max(0, (innerH + gapY) / strideY) : 0;

        List<Rect> exclusions = exclusionRectsSupplier != null ? exclusionRectsSupplier.get() : null;
        localCellOffsets.clear();
        for (int r = 0; r < rows; r++) {
            int relY = padding.top() + r * strideY;
            int absY = globalY + relY;
            for (int c = 0; c < cols; c++) {
                int relX = padding.left() + c * strideX;
                int absX = globalX + relX;
                Rect cellGlobal = new Rect(absX, absY, cellWidth, cellHeight);
                if (!intersectsAny(cellGlobal, exclusions)) {
                    localCellOffsets.add(new int[]{relX, relY});
                }
            }
        }

        List<T> items = dataSupplier.get();
        int totalItems = items != null ? items.size() : 0;
        int slotsPerPage = localCellOffsets.size();
        int pages = slotsPerPage <= 0 ? 1 : Math.max(1, (totalItems + slotsPerPage - 1) / slotsPerPage);
        if (totalPages.peek() != pages) {
            totalPages.set(pages);
        }

        int page = currentPage.peek();
        if (page >= pages) {
            page = pages - 1;
            currentPage.set(page);
        } else if (page < 0) {
            page = 0;
            currentPage.set(0);
        }

        this.pageStartIndex = page * slotsPerPage;
        int visibleCount = slotsPerPage <= 0 ? 0 : Math.min(slotsPerPage, Math.max(0, totalItems - pageStartIndex));

        syncPageChildren(items, visibleCount);

        Constraints cellConstraints = Constraints.tight(cellWidth, cellHeight);
        for (int slot = 0; slot < visibleCount; slot++) {
            UIElement child = mountedSlots.get(slot);
            if (child == null) continue;
            child.measure(cellConstraints);
            int[] pos = localCellOffsets.get(slot);
            child.layout(pos[0], pos[1], globalX, globalY);
        }
    }

    private void syncPageChildren(List<T> items, int visibleCount) {
        // Remove slots out of range or whose backing item changed
        var it = mountedSlots.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            int slot = entry.getKey();
            boolean inRange = items != null && slot >= 0 && slot < visibleCount;
            int dataIdx = pageStartIndex + slot;
            boolean sameItem = inRange && dataIdx < items.size() && Objects.equals(mountedData.get(slot), items.get(dataIdx));
            if (!sameItem) {
                removeChild(entry.getValue());
                it.remove();
                mountedData.remove(slot);
            }
        }

        if (items == null || visibleCount <= 0) return;
        for (int slot = 0; slot < visibleCount; slot++) {
            if (!mountedSlots.containsKey(slot)) {
                int dataIdx = pageStartIndex + slot;
                T data = items.get(dataIdx);
                UIElement child = itemBuilder.apply(dataIdx, data);
                if (child != null) {
                    mountedSlots.put(slot, child);
                    mountedData.put(slot, data);
                    addChild(child);
                }
            }
        }
    }

    private static boolean intersectsAny(Rect rect, List<Rect> exclusions) {
        if (exclusions == null || exclusions.isEmpty()) return false;
        for (Rect ex : exclusions) {
            if (ex != null && ex.width() > 0 && ex.height() > 0 && rect.intersects(ex)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (event instanceof IUIEvent.MouseScroll scroll && wheelPaging && totalPages.peek() > 1) {
            if (scroll.deltaY() > 0) {
                prevPage();
            } else if (scroll.deltaY() < 0) {
                nextPage();
            }
            scroll.consume();
            return;
        }
        super.onEvent(event);
    }
}
