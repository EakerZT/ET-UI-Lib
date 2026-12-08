package xyz.eaker.etlib.ui.sync;

import xyz.eaker.etlib.ui.core.State;

import java.util.Objects;

/**
 * Server-authoritative visible row window backed by a bidirectional {@link SyncValue}{@code <Integer>}.
 *
 * <p>Drives both server-side slot activation ({@link #isItemVisible(int)}) and client-side
 * wheel/scrollbar scrolling from the same synchronized {@code topRow} index.
 */
public final class SyncedRowWindow {

    private final SyncManager syncManager;
    private final int totalItems;
    private final int columns;
    private final int visibleRows;
    private final int totalRows;
    private final int maxTopRow;
    private final SyncValue<Integer> topRowSync;
    private int serverTopRow = 0;

    public SyncedRowWindow(SyncManager syncManager, String syncKey, int totalItems, int columns, int visibleRows) {
        this.syncManager = Objects.requireNonNull(syncManager, "syncManager");
        Objects.requireNonNull(syncKey, "syncKey");
        this.totalItems = Math.max(0, totalItems);
        this.columns = Math.max(1, columns);
        this.visibleRows = Math.max(1, visibleRows);
        this.totalRows = this.totalItems == 0 ? 0 : (this.totalItems + this.columns - 1) / this.columns;
        this.maxTopRow = Math.max(0, this.totalRows - this.visibleRows);
        this.topRowSync = syncManager.syncValue(
                syncKey,
                SyncValue.readWrite(
                        ISyncCodec.INT,
                        0,
                        () -> this.serverTopRow,
                        requested -> this.serverTopRow = clampRow(requested != null ? requested : 0)
                )
        );
    }

    public int totalItems() {
        return totalItems;
    }

    public int columns() {
        return columns;
    }

    public int visibleRows() {
        return visibleRows;
    }

    public int totalRows() {
        return totalRows;
    }

    public int maxTopRow() {
        return maxTopRow;
    }

    public boolean canScroll() {
        return maxTopRow > 0;
    }

    public int topRow() {
        int raw = syncManager.isClient() ? topRowSync.get() : serverTopRow;
        return clampRow(raw);
    }

    public State<Integer> topRowState() {
        return topRowSync.state();
    }

    public void setTopRow(int row) {
        int clamped = clampRow(row);
        if (clamped == topRow()) {
            return;
        }
        if (syncManager.isClient()) {
            topRowSync.requestChange(clamped);
        } else {
            serverTopRow = clamped;
        }
    }

    public void scrollByRows(int deltaRows) {
        if (deltaRows == 0 || !canScroll()) {
            return;
        }
        setTopRow(topRow() + deltaRows);
    }

    public float scrollProgress() {
        if (maxTopRow <= 0) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, (float) topRow() / maxTopRow));
    }

    public void setScrollProgress(float progress) {
        if (maxTopRow <= 0) {
            return;
        }
        float clamped = Math.max(0f, Math.min(1f, progress));
        setTopRow(Math.round(clamped * maxTopRow));
    }

    public boolean isRowVisible(int row) {
        int top = topRow();
        return row >= top && row < top + visibleRows;
    }

    public boolean isItemVisible(int itemIndex) {
        if (itemIndex < 0 || itemIndex >= totalItems) {
            return false;
        }
        return isRowVisible(itemIndex / columns);
    }

    private int clampRow(int row) {
        return Math.max(0, Math.min(maxTopRow, row));
    }
}
