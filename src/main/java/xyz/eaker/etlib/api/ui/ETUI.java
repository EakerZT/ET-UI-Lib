package xyz.eaker.etlib.api.ui;

import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.layout.AbsoluteLayout;
import xyz.eaker.etlib.ui.layout.Column;
import xyz.eaker.etlib.ui.layout.Grid;
import xyz.eaker.etlib.ui.layout.Row;
import xyz.eaker.etlib.ui.layout.ScrollView;
import xyz.eaker.etlib.ui.layout.Spacer;
import xyz.eaker.etlib.ui.layout.Stack;
import xyz.eaker.etlib.ui.render.IDrawable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import xyz.eaker.etlib.ui.widget.AbstractSlotWidget;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.Checkbox;
import xyz.eaker.etlib.ui.widget.ChoicePopover;
import xyz.eaker.etlib.ui.widget.CollapsiblePanel;
import xyz.eaker.etlib.ui.widget.ColorPicker;
import xyz.eaker.etlib.ui.widget.CustomCanvas;
import xyz.eaker.etlib.ui.widget.Dialog;
import xyz.eaker.etlib.ui.widget.DisplayPanel;
import xyz.eaker.etlib.ui.widget.Dropdown;
import xyz.eaker.etlib.ui.widget.DynamicTabController;
import xyz.eaker.etlib.ui.widget.FluidSlotWidget;
import xyz.eaker.etlib.ui.widget.GhostFluidSlot;
import xyz.eaker.etlib.ui.widget.GhostItemSlot;
import xyz.eaker.etlib.ui.widget.IconButton;
import xyz.eaker.etlib.ui.widget.InlineEditableLabel;
import xyz.eaker.etlib.ui.widget.Label;
import xyz.eaker.etlib.ui.widget.NumberField;
import xyz.eaker.etlib.ui.widget.PagedGrid;
import xyz.eaker.etlib.ui.widget.PlayerInventoryWidget;
import xyz.eaker.etlib.ui.widget.ProgressBar;
import xyz.eaker.etlib.ui.widget.RangeSlider;
import xyz.eaker.etlib.ui.widget.ScrollBar;
import xyz.eaker.etlib.ui.widget.ScrollableSlotGrid;
import xyz.eaker.etlib.ui.widget.Slider;
import xyz.eaker.etlib.ui.widget.SlotWidget;
import xyz.eaker.etlib.ui.widget.SolidProgressBar;
import xyz.eaker.etlib.ui.widget.TabContent;
import xyz.eaker.etlib.ui.widget.TabEntry;
import xyz.eaker.etlib.ui.widget.TextField;
import xyz.eaker.etlib.ui.widget.VirtualScrollList;
import xyz.eaker.etlib.ui.widget.VirtualStorageSlot;
import xyz.eaker.etlib.ui.widget.WindowFrame;

/**
 * Concise declarative Java DSL entry points for EndlessTech ETUI.
 */
public final class ETUI {

    private ETUI() {}

    public static WindowFrame window(Consumer<WindowFrame> config) {
        WindowFrame frame = new WindowFrame();
        config.accept(frame);
        return frame;
    }

    public static Row row(UIElement... children) {
        Row r = new Row();
        r.addChildren(children);
        return r;
    }

    public static Row row(Collection<? extends UIElement> children) {
        Row r = new Row();
        r.addChildren(children);
        return r;
    }

    public static Row row(Consumer<Row> config, UIElement... children) {
        Row r = new Row();
        config.accept(r);
        r.addChildren(children);
        return r;
    }

    public static Row row(Consumer<Row> config, Collection<? extends UIElement> children) {
        Row r = new Row();
        config.accept(r);
        r.addChildren(children);
        return r;
    }

    public static Column column(UIElement... children) {
        Column c = new Column();
        c.addChildren(children);
        return c;
    }

    public static Column column(Collection<? extends UIElement> children) {
        Column c = new Column();
        c.addChildren(children);
        return c;
    }

    public static Column column(Consumer<Column> config, UIElement... children) {
        Column c = new Column();
        config.accept(c);
        c.addChildren(children);
        return c;
    }

    public static Column column(Consumer<Column> config, Collection<? extends UIElement> children) {
        Column c = new Column();
        config.accept(c);
        c.addChildren(children);
        return c;
    }

    public static Grid grid(Consumer<Grid> config, UIElement... children) {
        Grid g = new Grid();
        config.accept(g);
        g.addChildren(children);
        return g;
    }

    public static Grid grid(Consumer<Grid> config, Collection<? extends UIElement> children) {
        Grid g = new Grid();
        config.accept(g);
        g.addChildren(children);
        return g;
    }

    public static Stack stack(UIElement... children) {
        Stack s = new Stack();
        s.addChildren(children);
        return s;
    }

    public static Stack stack(Collection<? extends UIElement> children) {
        Stack s = new Stack();
        s.addChildren(children);
        return s;
    }

    public static Stack stack(Consumer<Stack> config, UIElement... children) {
        Stack s = new Stack();
        config.accept(s);
        s.addChildren(children);
        return s;
    }

    public static Stack stack(Consumer<Stack> config, Collection<? extends UIElement> children) {
        Stack s = new Stack();
        config.accept(s);
        s.addChildren(children);
        return s;
    }

    public static AbsoluteLayout absolute() {
        return new AbsoluteLayout();
    }

    public static AbsoluteLayout absolute(Consumer<AbsoluteLayout> config) {
        AbsoluteLayout layout = new AbsoluteLayout();
        config.accept(layout);
        return layout;
    }

    public static ScrollView scrollView(Consumer<ScrollView> config, UIElement... children) {
        ScrollView sv = new ScrollView();
        config.accept(sv);
        sv.addChildren(children);
        return sv;
    }

    public static ScrollView scrollView(Consumer<ScrollView> config, Collection<? extends UIElement> children) {
        ScrollView sv = new ScrollView();
        config.accept(sv);
        sv.addChildren(children);
        return sv;
    }

    /**
     * Declaratively builds {@code count} sibling elements indexed {@code 0 .. count - 1} for direct
     * passing into {@link #row}, {@link #column}, {@link #grid}, {@link #stack}, or {@link #scrollView}.
     * {@code null} results are skipped.
     */
    public static UIElement[] repeat(int count, IntFunction<? extends UIElement> factory) {
        if (count <= 0 || factory == null) {
            return new UIElement[0];
        }
        List<UIElement> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            UIElement child = factory.apply(i);
            if (child != null) {
                out.add(child);
            }
        }
        return out.toArray(new UIElement[0]);
    }

    /**
     * Declaratively maps each item in {@code items} to a sibling element. {@code null} results are skipped.
     */
    public static <T> UIElement[] forEach(Iterable<T> items, Function<T, ? extends UIElement> factory) {
        if (items == null || factory == null) {
            return new UIElement[0];
        }
        List<UIElement> out = new ArrayList<>();
        for (T item : items) {
            UIElement child = factory.apply(item);
            if (child != null) {
                out.add(child);
            }
        }
        return out.toArray(new UIElement[0]);
    }

    /**
     * Declaratively maps each indexed item in {@code items} to a sibling element. {@code null} results are skipped.
     */
    public static <T> UIElement[] forEach(List<T> items, BiFunction<Integer, T, ? extends UIElement> factory) {
        if (items == null || factory == null) {
            return new UIElement[0];
        }
        List<UIElement> out = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            UIElement child = factory.apply(i, items.get(i));
            if (child != null) {
                out.add(child);
            }
        }
        return out.toArray(new UIElement[0]);
    }

    public static Spacer spacer() {
        return new Spacer();
    }

    public static Spacer spacer(float weight) {
        return new Spacer(weight);
    }

    public static CustomCanvas canvas() {
        return new CustomCanvas();
    }

    public static CustomCanvas canvas(IDrawable painter) {
        return new CustomCanvas(painter);
    }

    public static CustomCanvas canvas(int width, int height, IDrawable painter) {
        CustomCanvas c = new CustomCanvas(painter);
        c.size(width, height);
        return c;
    }

    public static CustomCanvas canvas(CustomCanvas.IRenderer renderer) {
        return new CustomCanvas(renderer);
    }

    public static CustomCanvas canvas(int width, int height, CustomCanvas.IRenderer renderer) {
        CustomCanvas c = new CustomCanvas(renderer);
        c.size(width, height);
        return c;
    }

    public static Label label(String text) {
        return new Label(text);
    }

    public static Label label(Supplier<String> textSupplier) {
        return new Label(textSupplier);
    }

    public static Label richLabel(Object component) {
        return Label.ofRich(component);
    }

    public static Label richLabel(Supplier<?> richTextSupplier) {
        return Label.ofRich(richTextSupplier);
    }

    public static Button button(String text) {
        return new Button(text);
    }

    public static Button richButton(Object component) {
        return Button.ofRich(component);
    }

    public static Button richButton(Supplier<?> richTextSupplier) {
        return Button.ofRich(richTextSupplier);
    }

    public static IconButton iconButton() {
        return new IconButton();
    }

    public static IconButton iconButton(IDrawable icon) {
        return new IconButton(icon);
    }

    public static IconButton iconButton(Supplier<IDrawable> iconSupplier) {
        return new IconButton(iconSupplier);
    }

    public static TextField textField(State<String> state) {
        return new TextField(state);
    }

    public static NumberField intField(xyz.eaker.etlib.ui.sync.SyncValue<Integer> syncValue) {
        return NumberField.ofInt(syncValue);
    }

    public static NumberField intField(java.util.function.IntSupplier getter, java.util.function.IntConsumer committer) {
        return NumberField.ofInt(getter, committer);
    }

    public static NumberField longField(xyz.eaker.etlib.ui.sync.SyncValue<Long> syncValue) {
        return NumberField.ofLong(syncValue);
    }

    public static NumberField longField(java.util.function.LongSupplier getter, java.util.function.LongConsumer committer) {
        return NumberField.ofLong(getter, committer);
    }

    public static ScrollBar scrollBar(State<Float> progress) {
        return new ScrollBar(progress);
    }

    public static ScrollBar scrollBar(ScrollView scrollView) {
        return ScrollBar.boundTo(scrollView);
    }

    public static ScrollBar scrollBar(VirtualScrollList<?> virtualList) {
        return ScrollBar.boundTo(virtualList);
    }

    public static ScrollBar scrollBar(ScrollableSlotGrid slotGrid) {
        return ScrollBar.boundTo(slotGrid);
    }

    public static SolidProgressBar solidProgressBar(State<Float> progress) {
        return new SolidProgressBar(progress);
    }

    public static SolidProgressBar solidProgressBar(Supplier<Float> progressSupplier) {
        return new SolidProgressBar(progressSupplier);
    }

    public static ProgressBar progressBar(State<Float> progress) {
        return new ProgressBar(progress);
    }

    public static ProgressBar progressBar(Supplier<Float> progressSupplier) {
        return new ProgressBar(progressSupplier);
    }

    public static ProgressBar progressBar(
            State<Float> progress,
            xyz.eaker.etlib.ui.render.TextureSpec backgroundTexture,
            xyz.eaker.etlib.ui.render.TextureSpec foregroundTexture
    ) {
        return new ProgressBar(progress).textures(backgroundTexture, foregroundTexture);
    }

    public static ProgressBar progressBar(
            Supplier<Float> progressSupplier,
            xyz.eaker.etlib.ui.render.TextureSpec backgroundTexture,
            xyz.eaker.etlib.ui.render.TextureSpec foregroundTexture
    ) {
        return new ProgressBar(progressSupplier).textures(backgroundTexture, foregroundTexture);
    }

    public static Slider slider(State<Float> state, float min, float max) {
        return Slider.ofFloat(state, min, max);
    }

    public static Slider slider(State<Float> state, float min, float max, float step) {
        return Slider.ofFloat(state, min, max, step);
    }

    public static Slider intSlider(State<Integer> state, int min, int max) {
        return Slider.ofInt(state, min, max);
    }

    public static Slider intSlider(State<Integer> state, int min, int max, int step) {
        return Slider.ofInt(state, min, max, step);
    }

    public static RangeSlider rangeSlider(State<Float> lowState, State<Float> highState, float min, float max, float step) {
        return RangeSlider.ofFloat(lowState, highState, min, max, step);
    }

    public static RangeSlider intRangeSlider(State<Integer> lowState, State<Integer> highState, int min, int max, int step) {
        return RangeSlider.ofInt(lowState, highState, min, max, step);
    }

    public static Checkbox checkbox(State<Boolean> checkedState) {
        return new Checkbox(checkedState);
    }

    public static Checkbox checkbox(State<Boolean> checkedState, String label) {
        return new Checkbox(checkedState, label);
    }

    public static <T> Dropdown<T> dropdown(State<T> selectedState, java.util.List<T> options) {
        return new Dropdown<>(selectedState, options);
    }

    public static <T> Dropdown<T> dropdown(State<T> selectedState, Supplier<java.util.List<T>> optionsSupplier) {
        return new Dropdown<>(selectedState, optionsSupplier);
    }

    public static ColorPicker colorPicker(State<Integer> colorState) {
        return new ColorPicker(colorState);
    }

    public static TabContent tabContent(DynamicTabController controller) {
        return new TabContent(controller);
    }

    public static SlotWidget slot(int index) {
        return new SlotWidget(index);
    }

    public static SlotWidget slot(int index, String group) {
        return new SlotWidget(index, group);
    }

    public static SlotWidget slot(String key) {
        return new SlotWidget(key);
    }

    public static SlotWidget slot(String key, String group) {
        return new SlotWidget(key, group);
    }

    public static DisplayPanel displayPanel() {
        return new DisplayPanel();
    }

    public static DisplayPanel displayPanel(boolean scrollable) {
        return new DisplayPanel(scrollable);
    }

    public static CollapsiblePanel collapsiblePanel(String title, IDrawable icon, UIElement body) {
        return new CollapsiblePanel(title, icon, body);
    }

    public static CollapsiblePanel richCollapsiblePanel(Object richTitle, IDrawable icon, UIElement body) {
        return CollapsiblePanel.ofRich(richTitle, icon, body);
    }

    public static Dialog dialog(String title, UIElement content) {
        return new Dialog(title, content);
    }

    public static Dialog richDialog(Object richTitle, UIElement content) {
        return Dialog.ofRich(richTitle, content);
    }

    public static PlayerInventoryWidget playerInventory() {
        return new PlayerInventoryWidget();
    }

    public static <T> ChoicePopover<T> choicePopover(
            java.util.List<ChoicePopover.Option<T>> options,
            int columns,
            int cellW,
            int cellH,
            Supplier<T> currentValueSupplier,
            Consumer<T> onSelect
    ) {
        return new ChoicePopover<>(options, columns, cellW, cellH, currentValueSupplier, onSelect);
    }

    public static InlineEditableLabel inlineEditableLabel(State<String> textState) {
        return new InlineEditableLabel(textState);
    }

    public static <F> FluidSlotWidget<F> fluidSlot(
            Supplier<F> fluidSupplier,
            java.util.function.LongSupplier amountSupplier,
            java.util.function.LongSupplier capacitySupplier
    ) {
        return new FluidSlotWidget<>(fluidSupplier, amountSupplier, capacitySupplier);
    }

    public static <I> GhostItemSlot<I> ghostItemSlot(Supplier<I> sampleSupplier, Consumer<I> onSetSample) {
        return new GhostItemSlot<>(sampleSupplier, onSetSample);
    }

    public static <F> GhostFluidSlot<F> ghostFluidSlot(Supplier<F> fluidSupplier, Consumer<F> onSetFluid) {
        return new GhostFluidSlot<>(fluidSupplier, onSetFluid);
    }

    public static <K> VirtualStorageSlot<K> virtualStorageSlot(
            Supplier<K> keySupplier,
            java.util.function.LongSupplier countSupplier
    ) {
        return new VirtualStorageSlot<>(keySupplier, countSupplier);
    }

    public static <T> VirtualScrollList<T> virtualScrollList(
            xyz.eaker.etlib.ui.core.ObservableList<T> items,
            java.util.function.BiFunction<Integer, T, UIElement> itemBuilder
    ) {
        return new VirtualScrollList<>(items, itemBuilder);
    }

    public static <T> PagedGrid<T> pagedGrid(
            xyz.eaker.etlib.ui.core.ObservableList<T> items,
            java.util.function.BiFunction<Integer, T, UIElement> itemBuilder
    ) {
        return new PagedGrid<>(items, itemBuilder);
    }

    public static <T> PagedGrid<T> pagedGrid(
            Supplier<java.util.List<T>> dataSupplier,
            java.util.function.BiFunction<Integer, T, UIElement> itemBuilder
    ) {
        return new PagedGrid<>(dataSupplier, itemBuilder);
    }

    public static UIElement scrollBarEar(VirtualScrollList<?> virtualList, int height) {
        return wrapScrollEar(scrollBar(virtualList), height, false);
    }

    public static UIElement scrollBarEar(ScrollableSlotGrid slotGrid, int height) {
        return wrapScrollEar(scrollBar(slotGrid), height, false);
    }

    /**
     * Protruding left scroll-ear panel (open right seam, for {@link WindowFrame#addLeftEar}).
     */
    public static UIElement leftScrollBarEar(State<Float> progress, int height) {
        return wrapScrollEar(scrollBar(progress), height, true);
    }

    public static UIElement leftScrollBarEar(ScrollView scrollView, int height) {
        return wrapScrollEar(scrollBar(scrollView), height, true);
    }

    public static UIElement leftScrollBarEar(VirtualScrollList<?> virtualList, int height) {
        return wrapScrollEar(scrollBar(virtualList), height, true);
    }

    public static UIElement leftScrollBarEar(ScrollableSlotGrid slotGrid, int height) {
        return wrapScrollEar(scrollBar(slotGrid), height, true);
    }

    /**
     * Protruding left ear panel (seamless bevel border on top/left/bottom, open right seam).
     */
    public static UIElement leftEar(UIElement content) {
        UIElement ear = createEarContainer();
        ear.background((canvas, r) -> {
            int tint = ear.effectiveTint();
            if (!canvas.drawThemed(xyz.eaker.etlib.ui.render.ThemeSlot.LEFT_EAR, r.x(), r.y(), r.width(), r.height(), tint)) {
                int overlap = canvas.theme().panelOverlap();
                canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), tint);
                if (overlap > 0) {
                    canvas.fillRect(r.right() - overlap, r.y() + 2, overlap, r.height() - 4, canvas.theme().panelBg());
                }
            }
        });
        if (content != null) {
            ear.addChild(content);
        }
        return ear;
    }

    /**
     * Protruding scroll-ear panel (automatically uses open-right {@code LEFT_EAR} when mounted
     * on the left side of a {@link WindowFrame}, and open-left {@code SCROLL_EAR} on the right).
     */
    public static UIElement scrollBarEar(State<Float> progress, int height) {
        return wrapScrollEar(scrollBar(progress), height, false);
    }

    /**
     * Protruding scroll-ear panel bidirectionally bound to a ScrollView.
     */
    public static UIElement scrollBarEar(ScrollView scrollView, int height) {
        return wrapScrollEar(scrollBar(scrollView), height, false);
    }

    private static UIElement wrapScrollEar(ScrollBar bar, int height, boolean forceLeft) {
        UIElement ear = createEarContainer();
        ear.background((canvas, r) -> {
            int tint = ear.effectiveTint();
            boolean isLeftSide = forceLeft
                    || (ear.parent() instanceof WindowFrame wf && r.x() < wf.mainPanelRect().x());
            String slotKey = isLeftSide
                    ? xyz.eaker.etlib.ui.render.ThemeSlot.LEFT_EAR
                    : xyz.eaker.etlib.ui.render.ThemeSlot.SCROLL_EAR;
            if (!canvas.drawThemed(slotKey, r.x(), r.y(), r.width(), r.height(), tint)) {
                int overlap = canvas.theme().panelOverlap();
                canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), tint);
                if (overlap > 0) {
                    int fillX = isLeftSide ? (r.right() - overlap) : r.x();
                    canvas.fillRect(fillX, r.y() + 2, overlap, r.height() - 4, canvas.theme().panelBg());
                }
            }
        });
        ear.addChild(bar.height(height));
        return ear;
    }

    private static UIElement createEarContainer() {
        return new UIElement() {
            private boolean customPadding = false;

            @Override
            public UIElement padding(xyz.eaker.etlib.ui.core.Insets insets) {
                this.customPadding = true;
                return super.padding(insets);
            }

            @Override
            protected xyz.eaker.etlib.ui.core.Size onMeasure(xyz.eaker.etlib.ui.core.Constraints constraints) {
                if (!customPadding) {
                    int ep = (root != null ? root.theme() : xyz.eaker.etlib.ui.render.UITheme.global()).earPadding();
                    this.padding = xyz.eaker.etlib.ui.core.Insets.all(ep);
                }
                return super.onMeasure(constraints);
            }
        };
    }
}
