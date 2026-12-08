package xyz.eaker.etlib.ui.layout;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

import java.util.ArrayList;
import java.util.List;

/**
 * Fixed-column grid layout ideal for Minecraft inventories (9x3, 9x6, 3x3 crafting).
 */
public class Grid extends UIElement {

    private int columns = 9;
    private int cellWidth = 18;
    private int cellHeight = 18;
    private int gapX = 0;
    private int gapY = 0;

    public Grid columns(int columns) {
        this.columns = Math.max(1, columns);
        markLayoutDirty();
        return this;
    }

    public Grid cellSize(int width, int height) {
        this.cellWidth = width;
        this.cellHeight = height;
        markLayoutDirty();
        return this;
    }

    public Grid gap(int gapX, int gapY) {
        this.gapX = gapX;
        this.gapY = gapY;
        markLayoutDirty();
        return this;
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        List<UIElement> visibleChildren = new ArrayList<>();
        for (UIElement c : children) {
            if (c.isVisible()) visibleChildren.add(c);
        }
        int count = visibleChildren.size();
        if (count == 0) {
            return new Size(padding.horizontal(), padding.vertical());
        }

        Constraints cellConstraints = Constraints.tight(cellWidth, cellHeight);
        for (UIElement child : visibleChildren) {
            child.measure(cellConstraints);
        }

        int rows = (count + columns - 1) / columns;
        int actualCols = Math.min(columns, count);
        int w = actualCols * cellWidth + Math.max(0, actualCols - 1) * gapX + padding.horizontal();
        int h = rows * cellHeight + Math.max(0, rows - 1) * gapY + padding.vertical();
        return new Size(w, h);
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int idx = 0;
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            int col = idx % columns;
            int row = idx / columns;
            int x = padding.left() + col * (cellWidth + gapX);
            int y = padding.top() + row * (cellHeight + gapY);
            child.layout(x, y, globalX, globalY);
            idx++;
        }
    }
}
