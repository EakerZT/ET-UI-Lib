package xyz.eaker.etlib.ui.core;

import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.UITheme;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Top-level UI controller binding the base tree, OverlayStack, focus state,
 * theme, text metrics, layout scheduling, rendering, and bubbling event dispatch.
 */
public class UIRoot {

    private final UIElement baseContent;
    private final OverlayStack overlays;

    private int screenWidth;
    private int screenHeight;
    private boolean layoutDirty = true;

    private UIElement focusedElement;
    private UIElement hoveredElement;
    private UIElement pressedElement;
    private boolean pressedDoubleClick;
    private double lastMouseX;
    private double lastMouseY;
    private long tickCount = 0L;

    private UITheme themeOverride;
    private ToIntFunction<String> textWidthMeasurer = text -> text == null ? 0 : text.length() * 6;
    private ToIntFunction<Object> richTextWidthMeasurer;
    private java.util.function.BiFunction<Object, Integer, List<?>> richTextSplitter;
    private int fontHeight = 9;
    private Runnable onAfterLayout;
    private Runnable clickSoundPlayer;
    private Supplier<String> clipboardGetter = () -> "";
    private java.util.function.Consumer<String> clipboardSetter = s -> {};
    private final java.util.List<java.util.function.Predicate<IUIEvent.KeyDown>> globalKeyListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.List<java.util.function.Predicate<IUIEvent.KeyUp>> globalKeyUpListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private record PendingDrag(double originX, double originY, double threshold, Supplier<DragSession> factory) {}

    private DragSession activeDrag;
    private PendingDrag pendingDrag;
    private Supplier<List<IGhostDropTarget>> externalDropTargetsSupplier;

    public UIRoot(UIElement baseContent) {
        this.baseContent = baseContent;
        this.overlays = new OverlayStack(this);
        this.baseContent.attachRoot(this);
    }

    public void setOnAfterLayout(Runnable onAfterLayout) {
        this.onAfterLayout = onAfterLayout;
    }

    public void setClickSoundPlayer(Runnable clickSoundPlayer) {
        this.clickSoundPlayer = clickSoundPlayer;
    }

    public void setClipboard(Supplier<String> getter, java.util.function.Consumer<String> setter) {
        this.clipboardGetter = getter != null ? getter : () -> "";
        this.clipboardSetter = setter != null ? setter : s -> {};
    }

    public String getClipboardText() {
        String s = clipboardGetter.get();
        return s != null ? s : "";
    }

    public void setClipboardText(String text) {
        clipboardSetter.accept(text != null ? text : "");
    }

    /**
     * Registers a focus-independent global key listener (e.g. JIV R/U/A/Ctrl+F/Backspace hotkeys).
     * Invoked when the focused element (if any) did not consume the key event.
     */
    public Runnable addGlobalKeyListener(java.util.function.Predicate<IUIEvent.KeyDown> listener) {
        globalKeyListeners.add(Objects.requireNonNull(listener));
        return () -> globalKeyListeners.remove(listener);
    }

    public Runnable addGlobalKeyUpListener(java.util.function.Predicate<IUIEvent.KeyUp> listener) {
        globalKeyUpListeners.add(Objects.requireNonNull(listener));
        return () -> globalKeyUpListeners.remove(listener);
    }

    /**
     * Optional supplier for cross-root {@link IGhostDropTarget}s (used by {@code ETClientOverlayManager}
     * so dragging from JIV can drop onto host container ghost slots).
     */
    public void setExternalDropTargetsSupplier(Supplier<List<IGhostDropTarget>> supplier) {
        this.externalDropTargetsSupplier = supplier;
    }

    public void startDrag(DragSession session) {
        if (this.activeDrag != null && this.activeDrag.onCancel() != null) {
            this.activeDrag.onCancel().run();
        }
        this.activeDrag = Objects.requireNonNull(session);
    }

    public void startDrag(Object payload, xyz.eaker.etlib.ui.render.IDrawable preview) {
        startDrag(DragSession.of(payload, preview));
    }

    /**
     * Defers starting a {@link DragSession} until the mouse moves at least 4px from {@code (originX, originY)},
     * allowing normal {@link IUIEvent.MouseClick} to fire if released below threshold (e.g. JIV recipe lookup vs ghost drag).
     */
    public void startPendingDrag(double originX, double originY, Supplier<DragSession> sessionFactory) {
        startPendingDrag(originX, originY, 4.0, sessionFactory);
    }

    public void startPendingDrag(double originX, double originY, double thresholdPixels, Supplier<DragSession> sessionFactory) {
        this.pendingDrag = new PendingDrag(originX, originY, Math.max(0.0, thresholdPixels), Objects.requireNonNull(sessionFactory));
    }

    public DragSession activeDrag() {
        return activeDrag;
    }

    public void cancelDrag() {
        this.pendingDrag = null;
        if (activeDrag != null) {
            DragSession prev = activeDrag;
            activeDrag = null;
            if (prev.onCancel() != null) {
                prev.onCancel().run();
            }
        }
    }

    public void playClickSound() {
        if (clickSoundPlayer != null) {
            clickSoundPlayer.run();
        }
    }

    /**
     * Returns all currently visible screen rectangles occupied by panels, ears, tabs,
     * collapsible drawers, and overlays. Used by overlays such as JIV to inspect active UI bounds.
     */
    public List<Rect> occupiedRects() {
        layoutIfNeeded();
        List<Rect> rects = new java.util.ArrayList<>();
        baseContent.collectOccupiedRects(rects);
        for (OverlayEntry entry : overlays.entries(OverlayLayer.SIDE_OVERLAY)) {
            if (entry.content().isVisible()) {
                int before = rects.size();
                entry.content().collectOccupiedRects(rects);
                if (rects.size() == before) {
                    Rect r = entry.content().globalRect();
                    if (r.width() > 0 && r.height() > 0) {
                        rects.add(r);
                    }
                }
            }
        }
        for (OverlayEntry entry : overlays.entries(OverlayLayer.POPOVER)) {
            Rect r = entry.content().globalRect();
            if (entry.content().isVisible() && r.width() > 0 && r.height() > 0) {
                rects.add(r);
            }
        }
        return rects;
    }

    /**
     * Collects all currently visible, in-clip {@link IGhostDropTarget} widgets on screen
     * (e.g. for JIV ingredient drag-and-drop).
     */
    public List<IGhostDropTarget> ghostDropTargets() {
        layoutIfNeeded();
        List<IGhostDropTarget> targets = new java.util.ArrayList<>();
        collectGhostDropTargets(baseContent, targets);
        for (OverlayEntry entry : overlays.entries(OverlayLayer.POPOVER)) {
            collectGhostDropTargets(entry.content(), targets);
        }
        return targets;
    }

    private void collectGhostDropTargets(UIElement node, List<IGhostDropTarget> out) {
        if (node == null || !node.isVisible()) return;
        if (node instanceof IGhostDropTarget target && node.isWithinClipBounds()) {
            out.add(target);
        }
        for (UIElement child : node.children()) {
            collectGhostDropTargets(child, out);
        }
    }

    /**
     * Queries the resource displayed by the currently hovered widget (or its nearest
     * {@link IResourceHoverable} ancestor), for recipe viewers such as JIV on R/U keybinds.
     */
    public Object hoveredResource() {
        UIElement cur = hoveredElement;
        while (cur != null) {
            if (cur instanceof IResourceHoverable hoverable) {
                Object res = hoverable.hoveredResource();
                if (res != null) return res;
            }
            cur = cur.parent();
        }
        return null;
    }

    /**
     * Unmounts the entire UI tree and all active overlays, releasing all lifecycle-scoped
     * reactive effects and subscriptions.
     */
    public void dispose() {
        setFocused(null, IUIEvent.FocusLostReason.DISPOSE);
        cancelDrag();
        globalKeyListeners.clear();
        globalKeyUpListeners.clear();
        for (OverlayLayer layer : OverlayLayer.values()) {
            overlays.clear(layer);
        }
        baseContent.attachRoot(null);
        hoveredElement = null;
        pressedElement = null;
    }

    public UIElement baseContent() {
        return baseContent;
    }

    public OverlayStack overlays() {
        return overlays;
    }

    /**
     * Returns this root's theme override if set, otherwise falls back to {@link UITheme#global()}.
     */
    public UITheme theme() {
        return themeOverride != null ? themeOverride : UITheme.global();
    }

    public void setTheme(UITheme themeOverride) {
        if (this.themeOverride != themeOverride) {
            this.themeOverride = themeOverride;
            markLayoutDirty();
        }
    }

    public int screenWidth() {
        return screenWidth;
    }

    public int screenHeight() {
        return screenHeight;
    }

    /**
     * Wires platform font metrics (e.g. MC Font::width and Font.lineHeight) so widgets
     * measure variable-width and CJK text accurately during measure().
     */
    public void setTextMeasurer(ToIntFunction<String> widthMeasurer, int fontHeight) {
        this.textWidthMeasurer = Objects.requireNonNull(widthMeasurer);
        this.fontHeight = Math.max(1, fontHeight);
        markLayoutDirty();
    }

    /**
     * Wires platform rich text metrics and line wrapping (e.g. MC {@code Font} for {@code Component}
     * and {@code FormattedCharSequence}).
     */
    public void setRichTextSupport(
            ToIntFunction<Object> richWidthMeasurer,
            java.util.function.BiFunction<Object, Integer, List<?>> richSplitter
    ) {
        this.richTextWidthMeasurer = richWidthMeasurer;
        this.richTextSplitter = richSplitter;
        markLayoutDirty();
    }

    public int measureTextWidth(String text) {
        if (text == null || text.isEmpty()) return 0;
        return textWidthMeasurer.applyAsInt(text);
    }

    public int measureRichTextWidth(Object text) {
        if (text == null) return 0;
        if (richTextWidthMeasurer != null) {
            return richTextWidthMeasurer.applyAsInt(text);
        }
        return measureTextWidth(text.toString());
    }

    public List<?> splitRichText(Object text, int maxWidth) {
        if (text == null) return List.of();
        if (richTextSplitter != null) {
            return richTextSplitter.apply(text, maxWidth);
        }
        String str = text.toString();
        if (str.isEmpty() || maxWidth <= 0) return List.of(str);
        List<String> lines = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            if (ch == '\n') {
                lines.add(cur.toString());
                cur.setLength(0);
                continue;
            }
            if (!cur.isEmpty() && measureTextWidth(cur.toString() + ch) > maxWidth) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            cur.append(ch);
        }
        if (!cur.isEmpty() || lines.isEmpty()) {
            lines.add(cur.toString());
        }
        return lines;
    }

    public int fontHeight() {
        return fontHeight;
    }

    public void resize(int screenWidth, int screenHeight) {
        if (this.screenWidth != screenWidth || this.screenHeight != screenHeight) {
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.layoutDirty = true;
        }
    }

    public void markLayoutDirty() {
        this.layoutDirty = true;
    }

    public void layoutIfNeeded() {
        if (!layoutDirty) return;
        layoutDirty = false;
        Constraints screen = Constraints.tight(screenWidth, screenHeight);
        baseContent.measure(screen);
        baseContent.layout(0, 0, 0, 0);
        overlays.layoutAll(screenWidth, screenHeight);
        if (onAfterLayout != null) {
            onAfterLayout.run();
        }
    }

    /**
     * Renders only the base UI tree (suitable for AbstractContainerScreen background pass
     * before vanilla container slots are drawn).
     */
    public void renderBase(IUICanvas canvas) {
        layoutIfNeeded();
        baseContent.render(canvas);
    }

    /**
     * Renders all overlay layers (SIDE_OVERLAY -> POPOVER -> TOOLTIP) plus automatic hover tooltips
     * (suitable for AbstractContainerScreen foreground pass above vanilla container slots).
     */
    public void renderOverlays(IUICanvas canvas) {
        layoutIfNeeded();
        overlays.renderAll(canvas, screenWidth, screenHeight);
        renderActiveDrag(canvas);
        if (activeDrag == null) {
            renderHoveredTooltip(canvas);
        }
        canvas.requestCursor(activeCursor());
    }

    private void renderActiveDrag(IUICanvas canvas) {
        if (activeDrag == null) return;
        for (IGhostDropTarget target : allDropTargets()) {
            if (target.canAcceptDrop(activeDrag.payload())) {
                Rect r = target.dropBounds();
                canvas.fillRect(r.x(), r.y(), r.width(), r.height(), activeDrag.targetHighlightColor());
                canvas.drawBorder(r.x(), r.y(), r.width(), r.height(), 0xFF39C5BB);
            }
        }
        if (activeDrag.preview() != null) {
            int pw = activeDrag.previewWidth();
            int ph = activeDrag.previewHeight();
            int px = (int) Math.round(lastMouseX) - pw / 2;
            int py = (int) Math.round(lastMouseY) - ph / 2;
            activeDrag.preview().draw(canvas, new Rect(px, py, pw, ph));
        }
    }

    private List<IGhostDropTarget> allDropTargets() {
        List<IGhostDropTarget> all = new java.util.ArrayList<>(ghostDropTargets());
        if (externalDropTargetsSupplier != null) {
            List<IGhostDropTarget> ext = externalDropTargetsSupplier.get();
            if (ext != null) {
                all.addAll(ext);
            }
        }
        return all;
    }

    /**
     * Convenience full-pass render (base + overlays + tooltips).
     */
    public void render(IUICanvas canvas) {
        renderBase(canvas);
        renderOverlays(canvas);
    }

    // --- Popover / Overlay convenience helpers ---

    public OverlayEntry openPopover(UIElement anchor, PopoverPlacement placement, UIElement content) {
        return openPopover(anchor, placement, 2, content, true, null);
    }

    public OverlayEntry openPopover(
            UIElement anchor,
            PopoverPlacement placement,
            int offset,
            UIElement content,
            Runnable onDismiss
    ) {
        return openPopover(anchor, placement, offset, content, true, onDismiss);
    }

    public OverlayEntry openPopover(
            UIElement anchor,
            PopoverPlacement placement,
            int offset,
            UIElement content,
            boolean dimBackground,
            Runnable onDismiss
    ) {
        return overlays.push(new OverlayEntry(
                OverlayLayer.POPOVER,
                content,
                anchor,
                anchor != null ? anchor::globalRect : null,
                placement,
                offset,
                true,
                false,
                dimBackground,
                onDismiss
        ));
    }

    public OverlayEntry openPopover(
            Supplier<Rect> anchorSupplier,
            PopoverPlacement placement,
            int offset,
            UIElement content,
            Runnable onDismiss
    ) {
        return openPopover(anchorSupplier, placement, offset, content, true, onDismiss);
    }

    public OverlayEntry openPopover(
            Supplier<Rect> anchorSupplier,
            PopoverPlacement placement,
            int offset,
            UIElement content,
            boolean dimBackground,
            Runnable onDismiss
    ) {
        return overlays.push(new OverlayEntry(
                OverlayLayer.POPOVER,
                content,
                anchorSupplier,
                placement,
                offset,
                true,
                false,
                dimBackground,
                onDismiss
        ));
    }

    public OverlayEntry openModal(UIElement content, Runnable onDismiss) {
        UIElement prevFocus = this.focusedElement;
        Runnable wrappedDismiss = () -> {
            if (prevFocus != null && prevFocus.root() == this && prevFocus.isVisible()) {
                setFocused(prevFocus);
            }
            if (onDismiss != null) {
                onDismiss.run();
            }
        };
        return overlays.push(new OverlayEntry(
                OverlayLayer.POPOVER,
                content,
                null,
                PopoverPlacement.BOTTOM,
                0,
                false,
                true,
                true,
                wrappedDismiss
        ));
    }

    /**
     * Opens a non-modal interactive pinned tooltip overlay anchored near {@code anchor}
     * (e.g. JEI/JIV Shift-pinned multi-ingredient tooltip). Suppresses underlying hover tooltips
     * while open, while still allowing secondary hover tooltips for elements inside {@code content}.
     */
    public OverlayEntry openPinnedTooltip(
            UIElement anchor,
            PopoverPlacement placement,
            UIElement content,
            Runnable onDismiss
    ) {
        return openPinnedTooltip(anchor::globalRect, placement, 4, content, onDismiss);
    }

    public OverlayEntry openPinnedTooltip(
            Supplier<Rect> anchorSupplier,
            PopoverPlacement placement,
            int offset,
            UIElement content,
            Runnable onDismiss
    ) {
        return overlays.push(new OverlayEntry(
                OverlayLayer.TOOLTIP,
                content,
                anchorSupplier,
                placement,
                offset,
                true,
                false,
                false,
                onDismiss
        ));
    }

    public boolean hasPinnedTooltip() {
        return overlays.hasOverlays(OverlayLayer.TOOLTIP);
    }

    public void closePinnedTooltips() {
        overlays.clear(OverlayLayer.TOOLTIP);
    }

    public void closeTopPopover() {
        List<OverlayEntry> popovers = overlays.entries(OverlayLayer.POPOVER);
        if (!popovers.isEmpty()) {
            overlays.remove(popovers.get(popovers.size() - 1));
        }
    }

    public void closePopovers() {
        overlays.clear(OverlayLayer.POPOVER);
    }

    public boolean hasOverlayAt(double mx, double my) {
        layoutIfNeeded();
        return overlays.hitTest(mx, my) != null;
    }

    // --- Hit Testing & Event Dispatch ---

    public UIElement hitTest(double mx, double my) {
        layoutIfNeeded();
        OverlayStack.HitResult overlayHit = overlays.hitTest(mx, my);
        if (overlayHit != null) {
            return overlayHit.blockedByModal() ? null : overlayHit.element();
        }
        return baseContent.hitTest(mx, my);
    }

    public void onMouseMove(double mx, double my) {
        this.lastMouseX = mx;
        this.lastMouseY = my;
        hoveredElement = hitTest(mx, my);
    }

    public long tickCount() {
        return tickCount;
    }

    /**
     * Advances animations, Tag ingredient cycling, and search debounce timers once per client tick (20Hz).
     */
    public void tick() {
        tickCount++;
        baseContent.tick();
        for (OverlayLayer layer : OverlayLayer.values()) {
            for (OverlayEntry entry : overlays.entries(layer)) {
                entry.content().tick();
            }
        }
    }

    public boolean onMouseDown(double mx, double my, int button) {
        return onMouseDown(mx, my, button, 0, false);
    }

    public boolean onMouseDown(double mx, double my, int button, int modifiers) {
        return onMouseDown(mx, my, button, modifiers, false);
    }

    public boolean onMouseDown(double mx, double my, int button, int modifiers, boolean doubleClick) {
        layoutIfNeeded();
        this.lastMouseX = mx;
        this.lastMouseY = my;
        // Clicking outside dismissible popovers closes them and consumes the click
        if (overlays.dismissOutsideClick(mx, my)) {
            pressedElement = null;
            pressedDoubleClick = false;
            setFocused(null);
            return true;
        }

        UIElement target = hitTest(mx, my);
        pressedElement = target;
        pressedDoubleClick = doubleClick;

        if (target != null && target.isFocusable()) {
            setFocused(target);
        } else {
            setFocused(null);
        }

        if (target == null) {
            return false;
        }
        IUIEvent.MouseDown event = new IUIEvent.MouseDown(mx, my, button, modifiers, doubleClick, target);
        dispatchBubble(target, event);
        return event.isConsumed();
    }

    public boolean onMouseDrag(double mx, double my, double dragX, double dragY, int button) {
        return onMouseDrag(mx, my, dragX, dragY, button, 0);
    }

    public boolean onMouseDrag(double mx, double my, double dragX, double dragY, int button, int modifiers) {
        this.lastMouseX = mx;
        this.lastMouseY = my;
        if (activeDrag != null) {
            return true;
        }
        if (pendingDrag != null) {
            if (Math.hypot(mx - pendingDrag.originX(), my - pendingDrag.originY()) >= pendingDrag.threshold()) {
                PendingDrag pd = pendingDrag;
                pendingDrag = null;
                DragSession session = pd.factory().get();
                if (session != null) {
                    startDrag(session);
                    pressedElement = null;
                    return true;
                }
            }
        }
        UIElement target = pressedElement != null ? pressedElement : hitTest(mx, my);
        if (target == null) return false;
        IUIEvent.MouseDrag event = new IUIEvent.MouseDrag(mx, my, dragX, dragY, button, modifiers, target);
        dispatchBubble(target, event);
        return event.isConsumed();
    }

    public boolean onMouseUp(double mx, double my, int button) {
        return onMouseUp(mx, my, button, 0);
    }

    public boolean onMouseUp(double mx, double my, int button, int modifiers) {
        this.lastMouseX = mx;
        this.lastMouseY = my;
        this.pendingDrag = null;
        if (activeDrag != null) {
            DragSession drag = activeDrag;
            activeDrag = null;
            pressedElement = null;
            boolean accepted = false;
            for (IGhostDropTarget target : allDropTargets()) {
                if (target.dropBounds().contains(mx, my) && target.canAcceptDrop(drag.payload())) {
                    if (target.acceptDrop(drag.payload())) {
                        accepted = true;
                        break;
                    }
                }
            }
            if (accepted) {
                if (drag.onComplete() != null) drag.onComplete().run();
            } else {
                if (drag.onCancel() != null) drag.onCancel().run();
            }
            return true;
        }

        UIElement target = hitTest(mx, my);
        UIElement prevPressed = pressedElement;
        boolean wasDoubleClick = pressedDoubleClick;
        pressedElement = null;
        pressedDoubleClick = false;

        boolean consumed = false;
        if (target != null) {
            IUIEvent.MouseUp upEvent = new IUIEvent.MouseUp(mx, my, button, modifiers, target);
            dispatchBubble(target, upEvent);
            consumed = upEvent.isConsumed();

            if (prevPressed == target) {
                IUIEvent.MouseClick clickEvent = new IUIEvent.MouseClick(mx, my, button, modifiers, wasDoubleClick, target);
                dispatchBubble(target, clickEvent);
                consumed = consumed || clickEvent.isConsumed();
            }
        }
        return consumed;
    }

    public boolean onMouseScroll(double mx, double my, double deltaX, double deltaY) {
        return onMouseScroll(mx, my, deltaX, deltaY, 0);
    }

    public boolean onMouseScroll(double mx, double my, double deltaX, double deltaY, int modifiers) {
        UIElement target = hitTest(mx, my);
        if (target == null) return false;
        IUIEvent.MouseScroll event = new IUIEvent.MouseScroll(mx, my, deltaX, deltaY, modifiers, target);
        dispatchBubble(target, event);
        return event.isConsumed();
    }

    public boolean onKeyDown(int keyCode, int scanCode, int modifiers) {
        // ESC cancels active drag first, then pinned tooltips, then top-most popover/dialog (LIFO)
        if (keyCode == 256) {
            if (activeDrag != null) {
                cancelDrag();
                return true;
            }
            if (overlays.hasOverlays(OverlayLayer.TOOLTIP)) {
                closePinnedTooltips();
                return true;
            }
            if (overlays.hasOverlays(OverlayLayer.POPOVER)) {
                closeTopPopover();
                return true;
            }
        }
        if (focusedElement != null) {
            IUIEvent.KeyDown event = new IUIEvent.KeyDown(keyCode, scanCode, modifiers, focusedElement);
            dispatchBubble(focusedElement, event);
            if (event.isConsumed()) {
                return true;
            }
        }
        // Focus-independent global key listeners (e.g. JIV R/U/A/Ctrl+F/Backspace)
        if (!globalKeyListeners.isEmpty()) {
            IUIEvent.KeyDown globalEvent = new IUIEvent.KeyDown(keyCode, scanCode, modifiers, focusedElement);
            for (var listener : globalKeyListeners) {
                if (listener.test(globalEvent) || globalEvent.isConsumed()) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean onKeyUp(int keyCode, int scanCode, int modifiers) {
        if (focusedElement != null) {
            IUIEvent.KeyUp event = new IUIEvent.KeyUp(keyCode, scanCode, modifiers, focusedElement);
            dispatchBubble(focusedElement, event);
            if (event.isConsumed()) {
                return true;
            }
        }
        if (!globalKeyUpListeners.isEmpty()) {
            IUIEvent.KeyUp globalEvent = new IUIEvent.KeyUp(keyCode, scanCode, modifiers, focusedElement);
            for (var listener : globalKeyUpListeners) {
                if (listener.test(globalEvent) || globalEvent.isConsumed()) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean onCharTyped(char codePoint, int modifiers) {
        if (focusedElement == null) return false;
        IUIEvent.CharTyped event = new IUIEvent.CharTyped(codePoint, modifiers, focusedElement);
        dispatchBubble(focusedElement, event);
        return event.isConsumed();
    }

    public void setFocused(UIElement element) {
        setFocused(element, IUIEvent.FocusLostReason.NORMAL);
    }

    private void setFocused(UIElement element, IUIEvent.FocusLostReason lostReason) {
        UIElement prev = this.focusedElement;
        if (prev == element) {
            return;
        }
        this.focusedElement = element;
        if (prev != null) {
            prev.onEvent(new IUIEvent.FocusLost(lostReason, prev));
        }
        if (element != null && this.focusedElement == element) {
            element.onEvent(new IUIEvent.FocusGained(element));
        }
    }

    public UIElement focusedElement() {
        return focusedElement;
    }

    public UIElement hoveredElement() {
        return hoveredElement;
    }

    public UIElement pressedElement() {
        return pressedElement;
    }

    public double lastMouseX() {
        return lastMouseX;
    }

    public double lastMouseY() {
        return lastMouseY;
    }

    /**
     * Resolves the active mouse cursor shape from the currently dragged or hovered element.
     */
    public UICursor activeCursor() {
        UIElement start = pressedElement != null ? pressedElement : hoveredElement;
        UIElement cur = start;
        while (cur != null) {
            UICursor c = cur.resolvedCursor();
            if (c != null) {
                return c;
            }
            cur = cur.parent();
        }
        return UICursor.DEFAULT;
    }

    public List<String> activeHoverTooltip() {
        UIElement current = hoveredElement;
        while (current != null) {
            List<String> lines = current.currentTooltip();
            if (!lines.isEmpty()) {
                return lines;
            }
            current = current.parent();
        }
        return List.of();
    }

    private void renderHoveredTooltip(IUICanvas canvas) {
        // When a pinned interactive tooltip is open, suppress underlying hover tooltips
        // and only render secondary tooltips for elements inside the pinned tooltip itself.
        if (overlays.hasOverlays(OverlayLayer.TOOLTIP) && !isInsideOverlayLayer(hoveredElement, OverlayLayer.TOOLTIP)) {
            return;
        }
        int mx = (int) Math.round(lastMouseX);
        int my = (int) Math.round(lastMouseY);

        // 1. Prefer native rich tooltip (e.g. MC Component list / TooltipComponent / ItemStack)
        UIElement cur = hoveredElement;
        while (cur != null) {
            List<?> rich = cur.currentRichTooltip();
            Object itemCtx = cur.currentTooltipItemContext();
            if (!rich.isEmpty() || itemCtx != null) {
                if (canvas.drawNativeTooltip(rich, cur.currentTooltipImage(), itemCtx, mx, my)) {
                    return;
                }
                break;
            }
            cur = cur.parent();
        }

        // 2. Plain string tooltip (try native renderer first, fallback to built-in box)
        List<String> lines = activeHoverTooltip();
        if (lines.isEmpty()) return;
        if (canvas.drawNativeTooltip(lines, null, null, mx, my)) {
            return;
        }

        int padX = 4;
        int padY = 4;
        int lineGap = 2;
        int lineH = canvas.fontHeight();
        int maxTextW = 0;
        for (String line : lines) {
            maxTextW = Math.max(maxTextW, canvas.measureTextWidth(line));
        }
        int boxW = maxTextW + padX * 2;
        int boxH = lines.size() * lineH + Math.max(0, lines.size() - 1) * lineGap + padY * 2;

        int tx = (int) Math.round(lastMouseX) + 12;
        int ty = (int) Math.round(lastMouseY) - 12;
        if (tx + boxW + 2 > screenWidth) {
            tx = Math.max(2, (int) Math.round(lastMouseX) - 12 - boxW);
        }
        ty = Math.max(2, Math.min(ty, Math.max(2, screenHeight - boxH - 2)));

        UITheme t = canvas.theme();
        if (!canvas.drawThemed(xyz.eaker.etlib.ui.render.ThemeSlot.TOOLTIP, tx, ty, boxW, boxH)) {
            canvas.fillRect(tx, ty, boxW, boxH, t.tooltipBg());
            canvas.drawBorder(tx + 1, ty + 1, Math.max(0, boxW - 2), Math.max(0, boxH - 2), t.tooltipBorder());
        }

        int y = ty + padY;
        for (int i = 0; i < lines.size(); i++) {
            canvas.drawText(lines.get(i), tx + padX, y, i == 0 ? t.tooltipText() : t.tooltipSubText(), true);
            y += lineH + lineGap;
        }
    }

    private boolean isInsideOverlayLayer(UIElement element, OverlayLayer layer) {
        if (element == null) return false;
        for (OverlayEntry entry : overlays.entries(layer)) {
            UIElement rootContent = entry.content();
            UIElement cur = element;
            while (cur != null) {
                if (cur == rootContent) {
                    return true;
                }
                cur = cur.parent();
            }
        }
        return false;
    }

    private void dispatchBubble(UIElement target, IUIEvent event) {
        UIElement current = target;
        while (current != null && !event.isConsumed()) {
            current.onEvent(event);
            current = current.parent();
        }
    }
}
