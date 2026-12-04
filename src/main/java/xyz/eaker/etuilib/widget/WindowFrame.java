package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.Align;
import xyz.eaker.etuilib.core.Constraints;
import xyz.eaker.etuilib.core.Rect;
import xyz.eaker.etuilib.core.Size;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.core.IUIEvent;
import xyz.eaker.etuilib.render.IDrawable;
import xyz.eaker.etuilib.render.ThemeSlot;
import xyz.eaker.etuilib.render.IUICanvas;
import xyz.eaker.etuilib.render.UITheme;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Centered Minecraft window frame with protruding attachments:
 * - topLeft: title ear (e.g. "终端面板", "调试能源仓")
 * - topRight: dynamic tab strip with seamless selected-tab border merging
 * - left: external vertical toolbar (e.g. filter/sort buttons)
 * - right: conditional scroll ear (hides when items fit on 1 page WITHOUT shifting window centering)
 */
public class WindowFrame extends UIElement {

    private UITheme activeTheme() {
        return root != null ? root.theme() : UITheme.global();
    }

    private int panelOverlap() {
        return activeTheme().panelOverlap();
    }

    private int innerCornerSize() {
        return activeTheme().innerCornerSize();
    }

    private int tabWidth = 22;
    private int tabHeight = 22;
    private int tabGap = 2;
    private int tabIconWidth = 16;
    private int tabIconHeight = 16;
    private Align tabAlign = Align.END;
    private int tabOffsetX = 0;

    private int leftTabWidth = 22;
    private int leftTabHeight = 22;
    private int leftTabGap = 2;
    private int leftTabOffsetY = 6;
    private int leftTabIconWidth = 16;
    private int leftTabIconHeight = 16;

    private final UIElement mainPanel = new UIElement()
            .occupiesScreenSpace(true)
            .background((canvas, r) ->
                    canvas.drawStandardPanel(
                            r.x(), r.y(), r.width(), r.height(),
                            effectiveTint(),
                            computeMainPanelStraightCornerMask(r)
                    ));
    private record LeftEarEntry(UIElement element, int offset, boolean fromBottom) {}

    private UIElement titleEar;
    private UIElement topAttachment;
    private UIElement leftAttachment;
    private final List<LeftEarEntry> leftEars = new ArrayList<>();
    private UIElement rightAttachment;
    private DynamicTabController tabController;
    private final List<TabButton> tabButtons = new ArrayList<>();
    private DynamicTabController leftTabController;
    private final List<TabButton> leftTabButtons = new ArrayList<>();

    private int topAttachmentOffsetX = 0;
    private int topAttachmentOffsetY = 0;
    private int panelOffsetY = 0;
    private int leftAttachmentOffsetY = 20;
    private int leftAttachmentGap = 3;
    private int rightAttachmentOffsetY = 24;

    public WindowFrame() {
        clipChildren(false);
        hitTestable(false);
        addChild(mainPanel);
    }

    public UIElement mainPanel() {
        return mainPanel;
    }

    public WindowFrame body(UIElement content) {
        mainPanel.clearChildren();
        mainPanel.addChild(content);
        markLayoutDirty();
        return this;
    }

    public WindowFrame titleTab(String title) {
        return titleTab(title, null);
    }

    public WindowFrame titleTab(String title, Integer textColor) {
        return titleTab(new Label(title), textColor);
    }

    public WindowFrame richTitleTab(Object richTitle) {
        return richTitleTab(richTitle, null);
    }

    public WindowFrame richTitleTab(Object richTitle, Integer textColor) {
        return titleTab(Label.ofRich(richTitle), textColor);
    }

    private WindowFrame titleTab(Label label, Integer textColor) {
        if (titleEar != null) {
            removeChild(titleEar);
        }
        if (textColor != null) {
            label.color(textColor);
        }
        UIElement ear = new UIElement()
                .padding(activeTheme().earPadding())
                .occupiesScreenSpace(true)
                .background((canvas, r) -> {
                    int tint = effectiveTint();
                    if (!canvas.drawThemed(ThemeSlot.TITLE_EAR, r.x(), r.y(), r.width(), r.height(), tint)) {
                        int overlap = canvas.theme().panelOverlap();
                        canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), tint);
                        if (overlap > 0) {
                            canvas.fillRect(r.x() + 2, r.bottom() - overlap, r.width() - 4, overlap, canvas.theme().panelBg());
                        }
                    }
                });
        ear.addChild(label);
        ear.zIndex(1);
        this.titleEar = ear;
        addChild(ear);
        markLayoutDirty();
        return this;
    }

    public WindowFrame leftAttachment(UIElement element, int offsetY, int gapFromPanel) {
        if (this.leftAttachment != null) {
            removeChild(this.leftAttachment);
        }
        this.leftAttachment = element;
        this.leftAttachmentOffsetY = offsetY;
        this.leftAttachmentGap = gapFromPanel;
        if (element != null) {
            element.occupiesScreenSpace(true);
            addChild(element);
        }
        markLayoutDirty();
        return this;
    }

    /**
     * Attaches a seamless protruding ear to the left edge of {@link #mainPanel} at {@code panelY + offsetY}.
     * Multiple left ears may be attached (e.g. top-left recipe catalysts + bottom-left action buttons).
     */
    public WindowFrame addLeftEar(UIElement element, int offsetY) {
        if (element == null) return this;
        element.zIndex(1);
        element.occupiesScreenSpace(true);
        leftEars.add(new LeftEarEntry(element, offsetY, false));
        addChild(element);
        markLayoutDirty();
        return this;
    }

    /**
     * Attaches a seamless protruding ear to the left edge of {@link #mainPanel} anchored from the bottom
     * ({@code bottomOffset = 0} aligns flush with {@code panel.bottom()}).
     */
    public WindowFrame addLeftEarBottom(UIElement element, int bottomOffset) {
        if (element == null) return this;
        element.zIndex(1);
        element.occupiesScreenSpace(true);
        leftEars.add(new LeftEarEntry(element, bottomOffset, true));
        addChild(element);
        markLayoutDirty();
        return this;
    }

    public WindowFrame clearLeftEars() {
        for (LeftEarEntry entry : leftEars) {
            removeChild(entry.element());
        }
        leftEars.clear();
        markLayoutDirty();
        return this;
    }

    public WindowFrame rightAttachment(UIElement element, int offsetY) {
        if (this.rightAttachment != null) {
            removeChild(this.rightAttachment);
        }
        this.rightAttachment = element;
        this.rightAttachmentOffsetY = offsetY;
        if (element != null) {
            element.zIndex(1);
            element.occupiesScreenSpace(true);
            addChild(element);
        }
        markLayoutDirty();
        return this;
    }

    public WindowFrame topAttachment(UIElement element, int offsetX) {
        return topAttachment(element, offsetX, 0);
    }

    public WindowFrame topAttachment(UIElement element, int offsetX, int offsetY) {
        if (this.topAttachment != null) {
            removeChild(this.topAttachment);
        }
        this.topAttachment = element;
        this.topAttachmentOffsetX = offsetX;
        this.topAttachmentOffsetY = offsetY;
        if (element != null) {
            element.zIndex(1);
            element.occupiesScreenSpace(true);
            addChild(element);
        }
        markLayoutDirty();
        return this;
    }

    public WindowFrame topAttachmentOffsetY(int offsetY) {
        this.topAttachmentOffsetY = offsetY;
        markLayoutDirty();
        return this;
    }

    public WindowFrame panelOffsetY(int offsetY) {
        this.panelOffsetY = offsetY;
        markLayoutDirty();
        return this;
    }

    public WindowFrame tabSize(int width, int height) {
        this.tabWidth = Math.max(8, width);
        this.tabHeight = Math.max(8, height);
        for (TabButton btn : tabButtons) {
            btn.size(this.tabWidth, this.tabHeight);
        }
        markLayoutDirty();
        return this;
    }

    public WindowFrame tabGap(int gap) {
        this.tabGap = Math.max(0, gap);
        markLayoutDirty();
        return this;
    }

    public WindowFrame tabIconSize(int width, int height) {
        this.tabIconWidth = Math.max(1, width);
        this.tabIconHeight = Math.max(1, height);
        for (TabButton btn : tabButtons) {
            btn.iconSize(this.tabIconWidth, this.tabIconHeight);
        }
        return this;
    }

    public WindowFrame tabAlign(Align align) {
        this.tabAlign = align != null ? align : Align.END;
        markLayoutDirty();
        return this;
    }

    public WindowFrame tabOffsetX(int offsetX) {
        if (this.tabOffsetX != offsetX) {
            this.tabOffsetX = offsetX;
            markLayoutDirty();
        }
        return this;
    }

    public WindowFrame leftTabSize(int width, int height) {
        this.leftTabWidth = Math.max(8, width);
        this.leftTabHeight = Math.max(8, height);
        for (TabButton btn : leftTabButtons) {
            btn.size(this.leftTabWidth, this.leftTabHeight);
        }
        markLayoutDirty();
        return this;
    }

    public WindowFrame leftTabGap(int gap) {
        this.leftTabGap = Math.max(0, gap);
        markLayoutDirty();
        return this;
    }

    public WindowFrame leftTabOffsetY(int offsetY) {
        this.leftTabOffsetY = offsetY;
        markLayoutDirty();
        return this;
    }

    public WindowFrame leftTabIconSize(int width, int height) {
        this.leftTabIconWidth = Math.max(1, width);
        this.leftTabIconHeight = Math.max(1, height);
        for (TabButton btn : leftTabButtons) {
            btn.iconSize(this.leftTabIconWidth, this.leftTabIconHeight);
        }
        return this;
    }

    public WindowFrame leftTabs(DynamicTabController controller) {
        this.leftTabController = controller;
        rebuildLeftTabButtons();
        bindEffect(() -> {
            controller.tabs().view();
            rebuildLeftTabButtons();
        });
        bindEffect(() -> {
            controller.activeTabId().get();
            updateTabZIndices();
        });
        return this;
    }

    public WindowFrame topRightTabs(DynamicTabController controller) {
        this.tabController = controller;
        rebuildTabButtons();
        bindEffect(() -> {
            controller.tabs().view();
            rebuildTabButtons();
        });
        bindEffect(() -> {
            controller.activeTabId().get();
            updateTabZIndices();
        });
        return this;
    }

    private void rebuildTabButtons() {
        for (TabButton btn : tabButtons) {
            removeChild(btn);
        }
        tabButtons.clear();
        if (tabController == null) return;

        for (TabEntry entry : tabController.tabs().view()) {
            TabButton btn = new TabButton(entry, tabController, tabWidth, tabHeight, tabIconWidth, tabIconHeight, false);
            tabButtons.add(btn);
            addChild(btn);
        }
        updateTabZIndices();
        markLayoutDirty();
    }

    private void rebuildLeftTabButtons() {
        for (TabButton btn : leftTabButtons) {
            removeChild(btn);
        }
        leftTabButtons.clear();
        if (leftTabController == null) return;

        for (TabEntry entry : leftTabController.tabs().view()) {
            TabButton btn = new TabButton(entry, leftTabController, leftTabWidth, leftTabHeight, leftTabIconWidth, leftTabIconHeight, true);
            leftTabButtons.add(btn);
            addChild(btn);
        }
        updateTabZIndices();
        markLayoutDirty();
    }

    private void updateTabZIndices() {
        // 3-pass layering: unselected tabs (-1) < mainPanel (0) < selected tab & scroll ear (+1)
        mainPanel.zIndex(0);
        if (titleEar != null) titleEar.zIndex(1);
        if (rightAttachment != null) rightAttachment.zIndex(1);
        for (LeftEarEntry entry : leftEars) {
            entry.element().zIndex(1);
        }
        if (tabController != null) {
            String activeId = tabController.activeTabId().get();
            for (TabButton btn : tabButtons) {
                boolean selected = Objects.equals(btn.entry.id(), activeId);
                btn.zIndex(selected ? 1 : -1);
            }
        }
        if (leftTabController != null) {
            String activeLeftId = leftTabController.activeTabId().get();
            for (TabButton btn : leftTabButtons) {
                boolean selected = Objects.equals(btn.entry.id(), activeLeftId);
                btn.zIndex(selected ? 1 : -1);
            }
        }
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        // Measure main panel loosely so it sizes to its body content
        Constraints loose = Constraints.loose(
                constraints.hasBoundedWidth() ? constraints.maxW() : Constraints.UNBOUNDED,
                constraints.hasBoundedHeight() ? constraints.maxH() : Constraints.UNBOUNDED
        );
        mainPanel.measure(loose);

        if (titleEar != null && titleEar.isVisible()) {
            titleEar.padding(activeTheme().earPadding());
            titleEar.measure(loose);
        }
        if (topAttachment != null && topAttachment.isVisible()) {
            topAttachment.measure(loose);
        }
        if (leftAttachment != null && leftAttachment.isVisible()) {
            leftAttachment.measure(loose);
        }
        for (LeftEarEntry entry : leftEars) {
            if (entry.element().isVisible()) {
                entry.element().measure(loose);
            }
        }
        if (rightAttachment != null && rightAttachment.isVisible()) {
            rightAttachment.measure(loose);
        }
        Constraints tabConstraints = Constraints.tight(tabWidth, tabHeight);
        for (TabButton btn : tabButtons) {
            btn.measure(tabConstraints);
        }
        Constraints leftTabConstraints = Constraints.tight(leftTabWidth, leftTabHeight);
        for (TabButton btn : leftTabButtons) {
            btn.measure(leftTabConstraints);
        }

        // Fill the screen constraints so we can center mainPanel independently of attachments
        int w = constraints.hasBoundedWidth() ? constraints.maxW() : mainPanel.measuredSize().width();
        int h = constraints.hasBoundedHeight() ? constraints.maxH() : mainPanel.measuredSize().height();
        return new Size(w, h);
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        int overlap = panelOverlap();
        Size panelSize = mainPanel.measuredSize();
        // Always center strictly by mainPanel size! Toggling rightAttachment never shifts mainPanel.
        int panelX = (measuredSize.width() - panelSize.width()) / 2;
        int panelY = (measuredSize.height() - panelSize.height()) / 2 + panelOffsetY;
        mainPanel.layout(panelX, panelY, globalX, globalY);

        if (titleEar != null && titleEar.isVisible()) {
            Size s = titleEar.measuredSize();
            titleEar.layout(panelX, panelY - s.height() + overlap, globalX, globalY);
        }

        if (topAttachment != null && topAttachment.isVisible()) {
            Size s = topAttachment.measuredSize();
            topAttachment.layout(
                    panelX + topAttachmentOffsetX,
                    panelY - s.height() + overlap + topAttachmentOffsetY,
                    globalX,
                    globalY
            );
        }

        if (leftAttachment != null && leftAttachment.isVisible()) {
            Size s = leftAttachment.measuredSize();
            leftAttachment.layout(
                    panelX - s.width() - leftAttachmentGap,
                    panelY + leftAttachmentOffsetY,
                    globalX,
                    globalY
            );
        }

        for (LeftEarEntry entry : leftEars) {
            UIElement ear = entry.element();
            if (!ear.isVisible()) continue;
            Size s = ear.measuredSize();
            int earY = entry.fromBottom()
                    ? (panelY + panelSize.height() - s.height() - entry.offset())
                    : (panelY + entry.offset());
            ear.layout(panelX - s.width() + overlap, earY, globalX, globalY);
        }

        if (rightAttachment != null && rightAttachment.isVisible()) {
            rightAttachment.layout(
                    panelX + panelSize.width() - overlap,
                    panelY + rightAttachmentOffsetY,
                    globalX,
                    globalY
            );
        }

        if (!tabButtons.isEmpty()) {
            int totalTabsW = tabButtons.size() * tabWidth + Math.max(0, tabButtons.size() - 1) * tabGap;
            int startX = switch (tabAlign) {
                case START -> panelX + tabOffsetX;
                case CENTER -> panelX + (panelSize.width() - totalTabsW) / 2 + tabOffsetX;
                default -> panelX + panelSize.width() - totalTabsW + tabOffsetX;
            };
            int tabY = panelY - tabHeight + overlap;
            for (int i = 0; i < tabButtons.size(); i++) {
                tabButtons.get(i).layout(startX + i * (tabWidth + tabGap), tabY, globalX, globalY);
            }
        }

        if (!leftTabButtons.isEmpty()) {
            int tabX = panelX - leftTabWidth + overlap;
            int startY = panelY + leftTabOffsetY;
            for (int i = 0; i < leftTabButtons.size(); i++) {
                leftTabButtons.get(i).layout(tabX, startY + i * (leftTabHeight + leftTabGap), globalX, globalY);
            }
        }
    }

    @Override
    protected void renderChildren(IUICanvas canvas) {
        super.renderChildren(canvas);
        renderSeamInnerCorners(canvas);
    }

    private List<Rect> collectActiveFusedSurfaces() {
        List<Rect> surfaces = new ArrayList<>();
        Rect panel = mainPanel.globalRect();
        if (panel.width() > 0 && panel.height() > 0) {
            surfaces.add(panel);
        }
        if (titleEar != null && titleEar.isVisible()) {
            addNonEmpty(surfaces, titleEar.globalRect());
        }
        if (tabController != null) {
            String activeId = tabController.activeTabId().peek();
            for (TabButton btn : tabButtons) {
                if (btn.isVisible() && Objects.equals(btn.entry.id(), activeId)) {
                    addNonEmpty(surfaces, btn.globalRect());
                    break;
                }
            }
        }
        for (LeftEarEntry entry : leftEars) {
            if (entry.element().isVisible()) {
                addNonEmpty(surfaces, entry.element().globalRect());
            }
        }
        if (leftTabController != null) {
            String activeLeftId = leftTabController.activeTabId().peek();
            for (TabButton btn : leftTabButtons) {
                if (btn.isVisible() && Objects.equals(btn.entry.id(), activeLeftId)) {
                    addNonEmpty(surfaces, btn.globalRect());
                    break;
                }
            }
        }
        if (rightAttachment != null && rightAttachment.isVisible()) {
            addNonEmpty(surfaces, rightAttachment.globalRect());
        }
        return surfaces;
    }

    private static void addNonEmpty(List<Rect> out, Rect r) {
        if (r != null && r.width() > 0 && r.height() > 0) {
            out.add(r);
        }
    }

    private static boolean isOccupied(List<Rect> surfaces, int px, int py) {
        for (Rect r : surfaces) {
            if (px >= r.x() && px < r.right() && py >= r.y() && py < r.bottom()) {
                return true;
            }
        }
        return false;
    }

    private int computeMainPanelStraightCornerMask(Rect panel) {
        if (panel.width() <= 0 || panel.height() <= 0) return 0;
        List<Rect> surfaces = collectActiveFusedSurfaces();
        int mask = 0;
        if (isOccupied(surfaces, panel.x() - 1, panel.y())) mask |= IUICanvas.CORNER_TL_TOP;
        if (isOccupied(surfaces, panel.x(), panel.y() - 1)) mask |= IUICanvas.CORNER_TL_LEFT;
        if (isOccupied(surfaces, panel.right(), panel.y())) mask |= IUICanvas.CORNER_TR_TOP;
        if (isOccupied(surfaces, panel.right() - 1, panel.y() - 1)) mask |= IUICanvas.CORNER_TR_RIGHT;
        if (isOccupied(surfaces, panel.x() - 1, panel.bottom() - 1)) mask |= IUICanvas.CORNER_BL_BOTTOM;
        if (isOccupied(surfaces, panel.x(), panel.bottom())) mask |= IUICanvas.CORNER_BL_LEFT;
        if (isOccupied(surfaces, panel.right(), panel.bottom() - 1)) mask |= IUICanvas.CORNER_BR_BOTTOM;
        if (isOccupied(surfaces, panel.right() - 1, panel.bottom())) mask |= IUICanvas.CORNER_BR_RIGHT;
        return mask;
    }

    /**
     * Uses unified active-surface adjacency across all visible fused surfaces (main panel, ears,
     * and active tabs) to place concave inner corner patches at every 90-degree inward junction —
     * including cross-attachment junctions such as a flush left ear meeting a flush top tab.
     */
    private void renderSeamInnerCorners(IUICanvas canvas) {
        int cornerSize = canvas.theme().innerCornerSize();
        if (cornerSize <= 0) return;
        Rect panel = mainPanel.globalRect();
        if (panel.width() <= 0 || panel.height() <= 0) return;

        List<Rect> surfaces = collectActiveFusedSurfaces();
        int tint = effectiveTint();
        List<Long> emitted = new ArrayList<>(8);

        // Top-edge attachments: titleEar and active tab
        if (titleEar != null && titleEar.isVisible()) {
            drawTopEdgeJunctions(canvas, titleEar.globalRect(), panel, surfaces, cornerSize, tint, emitted);
        }
        if (tabController != null) {
            String activeId = tabController.activeTabId().peek();
            for (TabButton btn : tabButtons) {
                if (btn.isVisible() && Objects.equals(btn.entry.id(), activeId)) {
                    drawTopEdgeJunctions(canvas, btn.globalRect(), panel, surfaces, cornerSize, tint, emitted);
                    break;
                }
            }
        }

        // Left-edge seamless ears and active left tab
        for (LeftEarEntry entry : leftEars) {
            if (entry.element().isVisible()) {
                drawLeftEdgeJunctions(canvas, entry.element().globalRect(), panel, surfaces, cornerSize, tint, emitted);
            }
        }
        if (leftTabController != null) {
            String activeLeftId = leftTabController.activeTabId().peek();
            for (TabButton btn : leftTabButtons) {
                if (btn.isVisible() && Objects.equals(btn.entry.id(), activeLeftId)) {
                    drawLeftEdgeJunctions(canvas, btn.globalRect(), panel, surfaces, cornerSize, tint, emitted);
                    break;
                }
            }
        }

        // Right-edge attachment: scroll ear
        if (rightAttachment != null && rightAttachment.isVisible()) {
            drawRightEdgeJunctions(canvas, rightAttachment.globalRect(), panel, surfaces, cornerSize, tint, emitted);
        }
    }

    private static void emitInnerCornerOnce(
            IUICanvas canvas, String slotKey, int x, int y, int tint, List<Long> emitted
    ) {
        long key = (((long) x) << 32) ^ (y & 0xFFFFFFFFL) ^ ((long) slotKey.hashCode() << 16);
        if (!emitted.contains(key)) {
            emitted.add(key);
            canvas.drawInnerCorner(slotKey, x, y, tint);
        }
    }

    private void drawLeftEdgeJunctions(
            IUICanvas canvas, Rect ear, Rect panel, List<Rect> surfaces, int cornerSize, int tint, List<Long> emitted
    ) {
        if (ear.width() <= 0 || ear.height() <= 0) return;
        int seamX = panel.x();
        // Top side has an adjacent active surface above -> ┘ inner corner (missing top-left)
        if (isOccupied(surfaces, seamX, ear.y() - 1)) {
            emitInnerCornerOnce(canvas, ThemeSlot.INNER_CORNER_TL, seamX, ear.y(), tint, emitted);
        }
        // Bottom side has an adjacent active surface below -> ┐ inner corner (missing bottom-left)
        if (isOccupied(surfaces, seamX, ear.bottom())) {
            emitInnerCornerOnce(canvas, ThemeSlot.INNER_CORNER_BL, seamX, ear.bottom() - cornerSize, tint, emitted);
        }
    }

    private void drawTopEdgeJunctions(
            IUICanvas canvas, Rect ear, Rect panel, List<Rect> surfaces, int cornerSize, int tint, List<Long> emitted
    ) {
        if (ear.width() <= 0 || ear.height() <= 0) return;
        // Left side has an adjacent active surface to the left -> ┘ inner corner (missing top-left)
        if (isOccupied(surfaces, ear.x() - 1, panel.y())) {
            emitInnerCornerOnce(canvas, ThemeSlot.INNER_CORNER_TL, ear.x(), panel.y(), tint, emitted);
        }
        // Right side has an adjacent active surface to the right -> └ inner corner (missing top-right)
        if (isOccupied(surfaces, ear.right(), panel.y())) {
            emitInnerCornerOnce(canvas, ThemeSlot.INNER_CORNER_TR, ear.right() - cornerSize, panel.y(), tint, emitted);
        }
    }

    private void drawRightEdgeJunctions(
            IUICanvas canvas, Rect ear, Rect panel, List<Rect> surfaces, int cornerSize, int tint, List<Long> emitted
    ) {
        if (ear.width() <= 0 || ear.height() <= 0) return;
        int seamX = panel.right() - cornerSize;
        // Top side has an adjacent active surface above -> └ inner corner (missing top-right)
        if (isOccupied(surfaces, panel.right() - 1, ear.y() - 1)) {
            emitInnerCornerOnce(canvas, ThemeSlot.INNER_CORNER_TR, seamX, ear.y(), tint, emitted);
        }
        // Bottom side has an adjacent active surface below -> ┌ inner corner (missing bottom-right)
        if (isOccupied(surfaces, panel.right() - 1, ear.bottom())) {
            emitInnerCornerOnce(canvas, ThemeSlot.INNER_CORNER_BR, seamX, ear.bottom() - cornerSize, tint, emitted);
        }
    }

    public Rect mainPanelRect() {
        return mainPanel.globalRect();
    }

    /**
     * Returns the maximum horizontal protrusion of visible left ears beyond the left edge of {@link #mainPanel}.
     */
    public int leftEarsMaxWidth() {
        int max = 0;
        for (LeftEarEntry entry : leftEars) {
            UIElement ear = entry.element();
            if (!ear.isVisible()) continue;
            int w = ear.globalRect().width();
            if (w <= 0) {
                w = ear.measuredSize().width();
            }
            max = Math.max(max, Math.max(0, w - panelOverlap()));
        }
        return max;
    }

    /**
     * Returns the bounding rectangle covering all visible standard left tabs, or {@link Rect#ZERO} if none.
     */
    public Rect leftTabsRect() {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxR = Integer.MIN_VALUE;
        int maxB = Integer.MIN_VALUE;
        for (TabButton btn : leftTabButtons) {
            if (!btn.isVisible()) continue;
            Rect r = btn.globalRect();
            if (r.isEmpty()) continue;
            minX = Math.min(minX, r.x());
            minY = Math.min(minY, r.y());
            maxR = Math.max(maxR, r.right());
            maxB = Math.max(maxB, r.bottom());
        }
        if (minX == Integer.MAX_VALUE) {
            return Rect.ZERO;
        }
        return new Rect(minX, minY, maxR - minX, maxB - minY);
    }

    /**
     * Individual tab button rendered on the top or left edge of WindowFrame.
     */
    private static final class TabButton extends UIElement {
        final TabEntry entry;
        final DynamicTabController controller;
        final boolean leftSide;
        int iconW;
        int iconH;

        TabButton(TabEntry entry, DynamicTabController controller, int width, int height, int iconW, int iconH, boolean leftSide) {
            this.entry = entry;
            this.controller = controller;
            this.iconW = iconW;
            this.iconH = iconH;
            this.leftSide = leftSide;
            size(width, height);
            occupiesScreenSpace(true);
            if (entry.richTooltipLines() != null && !entry.richTooltipLines().isEmpty()) {
                richTooltip(() -> entry.richTooltipLines());
            } else if (entry.richTooltip() != null) {
                richTooltip(() -> List.of(entry.richTooltip()));
            } else if (entry.tooltip() != null && !entry.tooltip().isEmpty()) {
                tooltip(entry.tooltip());
            }
        }

        void iconSize(int w, int h) {
            this.iconW = Math.max(1, w);
            this.iconH = Math.max(1, h);
        }

        @Override
        public xyz.eaker.etuilib.core.UICursor resolvedCursor() {
            if (cursor != null) return cursor;
            boolean selected = Objects.equals(controller.activeTabId().peek(), entry.id());
            return selected ? xyz.eaker.etuilib.core.UICursor.DEFAULT : xyz.eaker.etuilib.core.UICursor.POINTER;
        }

        @Override
        protected void onRender(IUICanvas canvas) {
            var t = canvas.theme();
            boolean selected = Objects.equals(controller.activeTabId().get(), entry.id());
            String slotKey = leftSide
                    ? (selected ? ThemeSlot.LEFT_TAB_ACTIVE : ThemeSlot.LEFT_TAB_INACTIVE)
                    : (selected ? ThemeSlot.TAB_ACTIVE : ThemeSlot.TAB_INACTIVE);
            int inset = selected ? 0 : Math.min(t.inactiveTabInset(), Math.max(0, (leftSide ? globalRect.width() : globalRect.height()) - 4));
            int drawX = leftSide ? globalRect.x() + inset : globalRect.x();
            int drawY = leftSide ? globalRect.y() : globalRect.y() + inset;
            int drawW = leftSide ? Math.max(4, globalRect.width() - inset) : globalRect.width();
            int drawH = leftSide ? globalRect.height() : Math.max(4, globalRect.height() - inset);
            int tint = effectiveTint();
            if (!canvas.drawThemed(slotKey, drawX, drawY, drawW, drawH, tint)) {
                int bg = selected ? t.panelBg() : t.tabInactiveBg();
                canvas.drawBevelPanel(
                        drawX, drawY, drawW, drawH,
                        bg, t.panelLight(), t.panelDark(), t.panelBorder()
                );
                if (selected) {
                    int overlap = t.panelOverlap();
                    if (overlap > 0) {
                        if (leftSide) {
                            canvas.fillRect(
                                    drawX + drawW - overlap,
                                    drawY + 2,
                                    overlap,
                                    drawH - 4,
                                    t.panelBg()
                            );
                        } else {
                            canvas.fillRect(
                                    drawX + 2,
                                    drawY + drawH - overlap,
                                    drawW - 4,
                                    overlap,
                                    t.panelBg()
                            );
                        }
                    }
                }
            }
            if (entry.icon() != null) {
                int ix = drawX + Math.max(0, (drawW - iconW) / 2);
                int iy = drawY + Math.max(0, (drawH - iconH) / 2);
                Rect iconRect = new Rect(ix, iy, iconW, iconH);
                entry.icon().draw(canvas, iconRect);
            }
        }

        @Override
        public void onEvent(IUIEvent event) {
            if (event instanceof IUIEvent.MouseDown down) {
                down.consume();
                return;
            }
            if (event instanceof IUIEvent.MouseClick click) {
                boolean alreadySelected = Objects.equals(controller.activeTabId().peek(), entry.id());
                if (!alreadySelected) {
                    if (root != null) {
                        root.playClickSound();
                    }
                    controller.select(entry.id());
                }
                click.consume();
                return;
            }
            super.onEvent(event);
        }
    }
}
