package xyz.eaker.etlib.ui.core;

import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Base retained UI tree node supporting single-pass measure/layout, reverse hitTest,
 * conditional visibility, and fluent configuration.
 */
public class UIElement {

    protected UIElement parent;
    protected UIRoot root;
    protected final List<UIElement> children = new ArrayList<>();

    // Layout properties
    protected Integer fixedWidth;
    protected Integer fixedHeight;
    protected int minWidth = 0;
    protected int minHeight = 0;
    protected int maxWidth = Constraints.UNBOUNDED;
    protected int maxHeight = Constraints.UNBOUNDED;
    protected Insets padding = Insets.ZERO;
    protected Insets margin = Insets.ZERO;
    protected float flexWeight = 0f;
    protected Align alignSelf = null;
    protected int zIndex = 0;

    // Visibility, enabled, clipping, and hit-testing
    protected boolean visible = true;
    protected BooleanSupplier visibleCondition;
    private Reactive.Effect visibleEffect;
    private Boolean lastTrackedVisible;
    protected boolean enabled = true;
    protected BooleanSupplier enabledCondition;
    protected boolean clipsChildren = false;
    protected boolean hitTestable = true;
    protected boolean focusable = false;
    protected boolean occupiesScreenSpace = false;

    // Reactive lifecycle management (auto-disposed on unmount)
    private final List<Runnable> mountDisposables = new ArrayList<>();
    private final List<Supplier<Runnable>> mountBindings = new ArrayList<>();

    // Computed geometry
    protected Size measuredSize = Size.ZERO;
    protected Rect localRect = Rect.ZERO;
    protected Rect globalRect = Rect.ZERO;

    // Rendering & event callbacks
    protected IDrawable background;
    protected int tintColor = 0xFFFFFFFF;
    protected UICursor cursor;
    protected String id;
    protected Supplier<List<String>> tooltipSupplier;
    protected Supplier<List<?>> richTooltipSupplier;
    protected Supplier<Object> tooltipImageSupplier;
    protected Supplier<Object> tooltipItemContextSupplier;
    protected Consumer<IUIEvent.MouseClick> onClick;
    protected Consumer<IUIEvent.MouseDrag> onDrag;
    protected Consumer<IUIEvent.MouseScroll> onScroll;
    protected Consumer<IUIEvent.KeyDown> onKeyDown;
    protected Consumer<IUIEvent.KeyUp> onKeyUp;
    protected Consumer<IUIEvent.CharTyped> onCharTyped;
    protected Runnable onTickCallback;

    // --- Fluent configuration ---

    public UIElement id(String id) {
        this.id = id;
        return this;
    }

    public String id() {
        return id;
    }

    public UIElement width(int w) {
        this.fixedWidth = w;
        markLayoutDirty();
        return this;
    }

    public UIElement height(int h) {
        this.fixedHeight = h;
        markLayoutDirty();
        return this;
    }

    public UIElement size(int w, int h) {
        this.fixedWidth = w;
        this.fixedHeight = h;
        markLayoutDirty();
        return this;
    }

    public UIElement minSize(int w, int h) {
        this.minWidth = w;
        this.minHeight = h;
        markLayoutDirty();
        return this;
    }

    public UIElement padding(int all) {
        this.padding = Insets.all(all);
        markLayoutDirty();
        return this;
    }

    public UIElement padding(Insets insets) {
        this.padding = insets;
        markLayoutDirty();
        return this;
    }

    public UIElement margin(int all) {
        this.margin = Insets.all(all);
        markLayoutDirty();
        return this;
    }

    public UIElement margin(Insets insets) {
        this.margin = insets;
        markLayoutDirty();
        return this;
    }

    public UIElement marginTop(int top) {
        this.margin = new Insets(margin.left(), top, margin.right(), margin.bottom());
        markLayoutDirty();
        return this;
    }

    public UIElement marginLeft(int left) {
        this.margin = new Insets(left, margin.top(), margin.right(), margin.bottom());
        markLayoutDirty();
        return this;
    }

    public UIElement weight(float weight) {
        this.flexWeight = Math.max(0f, weight);
        markLayoutDirty();
        return this;
    }

    public UIElement alignSelf(Align align) {
        this.alignSelf = align;
        markLayoutDirty();
        return this;
    }

    public UIElement zIndex(int zIndex) {
        this.zIndex = zIndex;
        return this;
    }

    public UIElement visible(boolean visible) {
        if (this.visible != visible) {
            this.visible = visible;
            markLayoutDirty();
        }
        return this;
    }

    public UIElement visibleWhen(BooleanSupplier condition) {
        this.visibleCondition = condition;
        this.lastTrackedVisible = null;
        if (visibleEffect != null) {
            visibleEffect.dispose();
            visibleEffect = null;
        }
        if (root != null && condition != null) {
            attachVisibleEffect();
        }
        markLayoutDirty();
        return this;
    }

    private void attachVisibleEffect() {
        if (visibleEffect != null) {
            visibleEffect.dispose();
            visibleEffect = null;
        }
        BooleanSupplier cond = this.visibleCondition;
        if (cond == null) return;
        this.visibleEffect = Reactive.effect(() -> {
            boolean now = cond.getAsBoolean();
            if (lastTrackedVisible != null && lastTrackedVisible != now) {
                markLayoutDirty();
            }
            lastTrackedVisible = now;
        });
    }

    public UIElement clipChildren(boolean clip) {
        this.clipsChildren = clip;
        return this;
    }

    public UIElement hitTestable(boolean hitTestable) {
        this.hitTestable = hitTestable;
        return this;
    }

    public UIElement focusable(boolean focusable) {
        this.focusable = focusable;
        return this;
    }

    public UIElement enabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public UIElement enabledWhen(BooleanSupplier condition) {
        this.enabledCondition = condition;
        return this;
    }

    public boolean isEnabled() {
        if (!enabled) return false;
        return enabledCondition == null || enabledCondition.getAsBoolean();
    }

    /**
     * Returns true if this element and all its ancestors are enabled.
     */
    public boolean isEffectivelyEnabled() {
        UIElement cur = this;
        while (cur != null) {
            if (!cur.isEnabled()) return false;
            cur = cur.parent;
        }
        return true;
    }

    public UIElement occupiesScreenSpace(boolean occupies) {
        this.occupiesScreenSpace = occupies;
        return this;
    }

    public boolean occupiesScreenSpace() {
        return occupiesScreenSpace;
    }

    /**
     * Collects visible occupied screen rectangles from this subtree (for recipe viewers like JIV).
     */
    public void collectOccupiedRects(List<Rect> out) {
        if (!isVisible()) return;
        if (occupiesScreenSpace && globalRect.width() > 0 && globalRect.height() > 0) {
            out.add(globalRect);
        }
        for (UIElement child : children) {
            child.collectOccupiedRects(out);
        }
    }

    public UIElement background(IDrawable background) {
        this.background = background;
        return this;
    }

    /**
     * Sets a local multiplicative ARGB tint for this element and its descendants (0xFFFFFFFF = neutral).
     */
    public UIElement tint(int argb) {
        this.tintColor = argb;
        return this;
    }

    public UIElement cursor(UICursor cursor) {
        this.cursor = cursor;
        return this;
    }

    /**
     * Returns the cursor shape requested by this element, or {@code null} to inherit from parent.
     * Subclasses may override this for state-aware cursors (e.g. IBEAM / POINTER / NOT_ALLOWED).
     */
    public UICursor resolvedCursor() {
        return cursor;
    }

    public int tint() {
        return tintColor;
    }

    /**
     * Computes the combined multiplicative ARGB tint inherited from this element and its ancestors.
     */
    public int effectiveTint() {
        int acc = this.tintColor;
        UIElement cur = this.parent;
        while (cur != null) {
            if (cur.tintColor != 0xFFFFFFFF) {
                acc = xyz.eaker.etlib.ui.render.TextureSpec.multiplyArgb(acc, cur.tintColor);
            }
            cur = cur.parent;
        }
        return acc;
    }

    public UIElement tooltip(String line) {
        this.tooltipSupplier = (line == null || line.isEmpty()) ? null : () -> List.of(line);
        return this;
    }

    public UIElement tooltip(String... lines) {
        if (lines == null || lines.length == 0) {
            this.tooltipSupplier = null;
        } else {
            List<String> copy = List.of(lines);
            this.tooltipSupplier = () -> copy;
        }
        return this;
    }

    public UIElement tooltip(Supplier<List<String>> tooltipSupplier) {
        this.tooltipSupplier = tooltipSupplier;
        return this;
    }

    public List<String> currentTooltip() {
        if (tooltipSupplier == null) return List.of();
        List<String> lines = tooltipSupplier.get();
        return lines != null ? lines : List.of();
    }

    /**
     * Sets a rich tooltip supplier (e.g. MC {@code List<Component>}) rendered via native platform tooltips.
     */
    public UIElement richTooltip(Supplier<List<?>> supplier) {
        this.richTooltipSupplier = supplier;
        return this;
    }

    public UIElement tooltipImage(Supplier<Object> imageSupplier) {
        this.tooltipImageSupplier = imageSupplier;
        return this;
    }

    public UIElement tooltipItemContext(Supplier<Object> itemSupplier) {
        this.tooltipItemContextSupplier = itemSupplier;
        return this;
    }

    public List<?> currentRichTooltip() {
        if (richTooltipSupplier == null) return List.of();
        List<?> lines = richTooltipSupplier.get();
        return lines != null ? lines : List.of();
    }

    public Object currentTooltipImage() {
        return tooltipImageSupplier != null ? tooltipImageSupplier.get() : null;
    }

    public Object currentTooltipItemContext() {
        return tooltipItemContextSupplier != null ? tooltipItemContextSupplier.get() : null;
    }

    public UIElement onClick(Consumer<IUIEvent.MouseClick> handler) {
        this.onClick = handler;
        return this;
    }

    public UIElement onDrag(Consumer<IUIEvent.MouseDrag> handler) {
        this.onDrag = handler;
        return this;
    }

    public UIElement onScroll(Consumer<IUIEvent.MouseScroll> handler) {
        this.onScroll = handler;
        return this;
    }

    public UIElement onKeyDown(Consumer<IUIEvent.KeyDown> handler) {
        this.onKeyDown = handler;
        return this;
    }

    public UIElement onKeyUp(Consumer<IUIEvent.KeyUp> handler) {
        this.onKeyUp = handler;
        return this;
    }

    public UIElement onCharTyped(Consumer<IUIEvent.CharTyped> handler) {
        this.onCharTyped = handler;
        return this;
    }

    public UIElement findById(String targetId) {
        if (targetId == null) return null;
        if (targetId.equals(this.id)) return this;
        for (UIElement child : children) {
            UIElement found = child.findById(targetId);
            if (found != null) return found;
        }
        return null;
    }

    // --- Tree management ---

    public UIElement addChild(UIElement child) {
        if (child == null) return this;
        if (child.parent != null) {
            child.parent.removeChild(child);
        }
        child.parent = this;
        child.attachRoot(this.root);
        this.children.add(child);
        markLayoutDirty();
        return this;
    }

    public UIElement addChildren(UIElement... elements) {
        if (elements == null) return this;
        for (UIElement e : elements) {
            if (e != null) addChild(e);
        }
        return this;
    }

    public UIElement addChildren(java.util.Collection<? extends UIElement> elements) {
        if (elements == null) return this;
        for (UIElement e : elements) {
            if (e != null) addChild(e);
        }
        return this;
    }

    /**
     * Declaratively appends {@code count} generated child elements indexed {@code 0 .. count - 1}.
     * {@code null} results from {@code factory} are skipped.
     */
    public UIElement addRepeat(int count, java.util.function.IntFunction<? extends UIElement> factory) {
        if (count <= 0 || factory == null) return this;
        for (int i = 0; i < count; i++) {
            UIElement child = factory.apply(i);
            if (child != null) addChild(child);
        }
        return this;
    }

    /**
     * Declaratively appends one generated child per item in {@code items}.
     * {@code null} results from {@code factory} are skipped.
     */
    public <T> UIElement addEach(Iterable<T> items, java.util.function.Function<T, ? extends UIElement> factory) {
        if (items == null || factory == null) return this;
        for (T item : items) {
            UIElement child = factory.apply(item);
            if (child != null) addChild(child);
        }
        return this;
    }

    /**
     * Declaratively appends one generated child per indexed item in {@code items}.
     * {@code null} results from {@code factory} are skipped.
     */
    public <T> UIElement addEach(java.util.List<T> items, java.util.function.BiFunction<Integer, T, ? extends UIElement> factory) {
        if (items == null || factory == null) return this;
        for (int i = 0; i < items.size(); i++) {
            UIElement child = factory.apply(i, items.get(i));
            if (child != null) addChild(child);
        }
        return this;
    }

    public boolean removeChild(UIElement child) {
        boolean removed = this.children.remove(child);
        if (removed) {
            child.parent = null;
            child.attachRoot(null);
            markLayoutDirty();
        }
        return removed;
    }

    public void clearChildren() {
        for (UIElement c : children) {
            c.parent = null;
            c.attachRoot(null);
        }
        children.clear();
        markLayoutDirty();
    }

    void attachRoot(UIRoot newRoot) {
        if (this.root == newRoot) {
            return;
        }
        if (this.root != null) {
            disposeMountBindings();
            onUnmount();
        }
        this.root = newRoot;
        // Propagate to a snapshot so onMount()/onUnmount() mutations cannot cause CME
        for (UIElement c : new ArrayList<>(children)) {
            c.attachRoot(newRoot);
        }
        if (newRoot != null) {
            activateMountBindings();
            onMount();
        }
    }

    /**
     * Registers a reactive {@link Reactive.Effect} scoped to this element's mounted lifetime.
     * Automatically starts when mounted to a {@link UIRoot} and disposes when unmounted.
     */
    public UIElement bindEffect(Runnable effectBody) {
        return bindLifecycle(() -> {
            Reactive.Effect effect = Reactive.effect(effectBody);
            return effect::dispose;
        });
    }

    /**
     * Registers a lifecycle-scoped resource factory (e.g. {@code () -> state.subscribe(...)})
     * whose returned cleanup handle is automatically invoked when this element unmounts.
     */
    public UIElement bindLifecycle(Supplier<Runnable> bindingFactory) {
        this.mountBindings.add(bindingFactory);
        if (this.root != null) {
            Runnable handle = bindingFactory.get();
            if (handle != null) {
                this.mountDisposables.add(handle);
            }
        }
        return this;
    }

    /**
     * Registers a one-shot cleanup handle to be run when this element next unmounts.
     */
    protected void autoDispose(Runnable handle) {
        if (handle != null) {
            this.mountDisposables.add(handle);
        }
    }

    protected void onMount() {}

    protected void onUnmount() {}

    private void activateMountBindings() {
        if (visibleCondition != null) {
            attachVisibleEffect();
        }
        for (Supplier<Runnable> factory : mountBindings) {
            Runnable handle = factory.get();
            if (handle != null) {
                mountDisposables.add(handle);
            }
        }
    }

    private void disposeMountBindings() {
        if (visibleEffect != null) {
            visibleEffect.dispose();
            visibleEffect = null;
        }
        lastTrackedVisible = null;
        if (!mountDisposables.isEmpty()) {
            List<Runnable> copy = new ArrayList<>(mountDisposables);
            mountDisposables.clear();
            for (Runnable r : copy) {
                r.run();
            }
        }
    }

    /**
     * Returns true if this element and all its ancestors are visible and attached to a root.
     */
    public boolean isEffectivelyVisible() {
        UIElement cur = this;
        while (cur != null) {
            if (!cur.isVisible()) return false;
            cur = cur.parent;
        }
        return root != null;
    }

    /**
     * Returns true if this element's global bounds intersect all clipping ancestor viewports
     * (e.g. ScrollView). Useful for suppressing vanilla container slots scrolled out of view.
     */
    public boolean isWithinClipBounds() {
        if (!isEffectivelyVisible() || globalRect.width() <= 0 || globalRect.height() <= 0) {
            return false;
        }
        int x1 = globalRect.x();
        int y1 = globalRect.y();
        int x2 = globalRect.right();
        int y2 = globalRect.bottom();
        UIElement cur = this.parent;
        while (cur != null) {
            if (cur.clipsChildren) {
                Rect clip = cur.globalRect;
                x1 = Math.max(x1, clip.x());
                y1 = Math.max(y1, clip.y());
                x2 = Math.min(x2, clip.right());
                y2 = Math.min(y2, clip.bottom());
                if (x2 <= x1 || y2 <= y1) {
                    return false;
                }
            }
            cur = cur.parent;
        }
        return true;
    }

    public UIElement parent() {
        return parent;
    }

    public UIRoot root() {
        return root;
    }

    public List<UIElement> children() {
        return Collections.unmodifiableList(children);
    }

    public boolean isVisible() {
        if (!visible) return false;
        return visibleCondition == null || visibleCondition.getAsBoolean();
    }

    public boolean clipsChildren() {
        return clipsChildren;
    }

    public boolean isHitTestable() {
        return hitTestable;
    }

    public boolean isFocusable() {
        return focusable;
    }

    public float flexWeight() {
        return flexWeight;
    }

    public Align alignSelf() {
        return alignSelf;
    }

    public Insets margin() {
        return margin;
    }

    public Insets padding() {
        return padding;
    }

    public int zIndex() {
        return zIndex;
    }

    public Size measuredSize() {
        return measuredSize;
    }

    public Rect globalRect() {
        return globalRect;
    }

    public void markLayoutDirty() {
        if (root != null) {
            root.markLayoutDirty();
        }
    }

    // --- Single-pass Measure & Layout ---

    public final Size measure(Constraints parentConstraints) {
        if (!isVisible()) {
            measuredSize = Size.ZERO;
            return measuredSize;
        }
        int minW = Math.max(parentConstraints.minW(), this.minWidth);
        int maxW = Math.min(parentConstraints.maxW(), this.maxWidth);
        int minH = Math.max(parentConstraints.minH(), this.minHeight);
        int maxH = Math.min(parentConstraints.maxH(), this.maxHeight);

        if (fixedWidth != null) {
            int clamped = parentConstraints.clampWidth(fixedWidth);
            minW = clamped;
            maxW = clamped;
        }
        if (fixedHeight != null) {
            int clamped = parentConstraints.clampHeight(fixedHeight);
            minH = clamped;
            maxH = clamped;
        }

        Constraints effective = new Constraints(minW, maxW, minH, maxH);
        Size result = onMeasure(effective);
        measuredSize = effective.clamp(result.width(), result.height());
        return measuredSize;
    }

    protected Size onMeasure(Constraints constraints) {
        int contentW = 0;
        int contentH = 0;
        Constraints inner = constraints.deflate(padding);
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            Size s = child.measure(inner);
            contentW = Math.max(contentW, s.width() + child.margin.horizontal());
            contentH = Math.max(contentH, s.height() + child.margin.vertical());
        }
        return new Size(contentW + padding.horizontal(), contentH + padding.vertical());
    }

    public final void layout(int relX, int relY, int parentGlobalX, int parentGlobalY) {
        if (!isVisible()) {
            localRect = Rect.ZERO;
            globalRect = Rect.ZERO;
            return;
        }
        localRect = new Rect(relX, relY, measuredSize.width(), measuredSize.height());
        globalRect = new Rect(parentGlobalX + relX, parentGlobalY + relY, measuredSize.width(), measuredSize.height());
        onLayout(globalRect.x(), globalRect.y());
    }

    protected void onLayout(int globalX, int globalY) {
        for (UIElement child : children) {
            if (!child.isVisible()) continue;
            child.layout(
                    padding.left() + child.margin.left(),
                    padding.top() + child.margin.top(),
                    globalX,
                    globalY
            );
        }
    }

    // --- Rendering ---

    public void render(IUICanvas canvas) {
        if (!isVisible()) return;
        if (background != null) {
            background.draw(canvas, globalRect);
        }
        onRender(canvas);

        if (clipsChildren) {
            canvas.pushScissor(globalRect);
        }
        renderChildren(canvas);
        if (clipsChildren) {
            canvas.popScissor();
        }
    }

    protected void onRender(IUICanvas canvas) {}

    protected void renderChildren(IUICanvas canvas) {
        for (UIElement child : getChildrenInPaintOrder()) {
            child.render(canvas);
        }
    }

    protected List<UIElement> getChildrenInPaintOrder() {
        if (children.size() <= 1) return children;
        boolean hasNonZeroZ = false;
        for (UIElement c : children) {
            if (c.zIndex != 0) {
                hasNonZeroZ = true;
                break;
            }
        }
        if (!hasNonZeroZ) return children;
        List<UIElement> sorted = new ArrayList<>(children);
        sorted.sort(Comparator.comparingInt(UIElement::zIndex));
        return sorted;
    }

    // --- Reverse Hit Testing ---

    public UIElement hitTest(double mx, double my) {
        if (!isVisible()) return null;

        boolean inside = globalRect.contains(mx, my);
        // Only prune subtree when clipping is enabled (overflow: hidden).
        // Non-clipping containers allow protruding children (scroll ears, tabs) to receive hits!
        if (clipsChildren && !inside) {
            return null;
        }

        List<UIElement> paintOrder = getChildrenInPaintOrder();
        for (int i = paintOrder.size() - 1; i >= 0; i--) {
            UIElement hit = paintOrder.get(i).hitTest(mx, my);
            if (hit != null) {
                return hit;
            }
        }

        if (inside && hitTestable) {
            return this;
        }
        return null;
    }

    // --- Tick Lifecycle ---

    public UIElement onTick(Runnable callback) {
        this.onTickCallback = callback;
        return this;
    }

    /**
     * Advances animations / timers on this visible subtree once per client tick (20Hz).
     */
    public final void tick() {
        if (!isVisible()) return;
        onTick();
        if (onTickCallback != null) {
            onTickCallback.run();
        }
        if (!children.isEmpty()) {
            List<UIElement> snapshot = new ArrayList<>(children);
            for (UIElement child : snapshot) {
                child.tick();
            }
        }
    }

    /**
     * Subclass hook invoked once per client tick while this element is visible.
     */
    protected void onTick() {}

    // --- Event Handling ---

    public void onEvent(IUIEvent event) {
        switch (event) {
            case IUIEvent.MouseClick click -> {
                if (onClick != null) {
                    onClick.accept(click);
                }
            }
            case IUIEvent.MouseDrag drag -> {
                if (onDrag != null) {
                    onDrag.accept(drag);
                }
            }
            case IUIEvent.MouseScroll scroll -> {
                if (onScroll != null) {
                    onScroll.accept(scroll);
                }
            }
            case IUIEvent.KeyDown key -> {
                if (onKeyDown != null) {
                    onKeyDown.accept(key);
                }
            }
            case IUIEvent.KeyUp keyUp -> {
                if (onKeyUp != null) {
                    onKeyUp.accept(keyUp);
                }
            }
            case IUIEvent.CharTyped ch -> {
                if (onCharTyped != null) {
                    onCharTyped.accept(ch);
                }
            }
            default -> {}
        }
    }
}
