package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.layout.Column;
import xyz.eaker.etlib.ui.layout.Row;
import xyz.eaker.etlib.ui.render.IDrawable;

/**
 * Collapsible side/settings drawer panel (e.g. machine I/O or redstone settings).
 * Clicking the header toggle expands or collapses the body while keeping the rest of the
 * main UI interactive. Automatically reports its current visible bounds as occupied screen space.
 */
public class CollapsiblePanel extends Column {

    private final State<Boolean> expanded;
    private final UIElement toggleButton;
    private final UIElement bodyContainer;

    public CollapsiblePanel(String title, IDrawable icon, UIElement body) {
        this(title, icon, body, State.of(false));
    }

    public CollapsiblePanel(String title, IDrawable icon, UIElement body, State<Boolean> expandedState) {
        this(title, null, icon, body, expandedState);
    }

    public static CollapsiblePanel ofRich(Object richTitle, IDrawable icon, UIElement body) {
        return new CollapsiblePanel(null, richTitle, icon, body, State.of(false));
    }

    public static CollapsiblePanel ofRich(Object richTitle, IDrawable icon, UIElement body, State<Boolean> expandedState) {
        return new CollapsiblePanel(null, richTitle, icon, body, expandedState);
    }

    private CollapsiblePanel(String title, Object richTitle, IDrawable icon, UIElement body, State<Boolean> expandedState) {
        this.expanded = expandedState != null ? expandedState : State.of(false);
        padding(4);
        gap(4);
        occupiesScreenSpace(true);
        background((canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), effectiveTint()));

        if (icon != null) {
            IconButton iconBtn = new IconButton(icon);
            iconBtn.size(18, 18);
            iconBtn.selectedWhen(this.expanded::get);
            this.toggleButton = iconBtn;
        } else {
            Button textBtn = new Button();
            if (richTitle != null) {
                textBtn.richText(richTitle);
            } else {
                textBtn.text(() -> (expanded.get() ? "▼ " : "▶ ") + (title != null ? title : ""));
            }
            textBtn.selectedWhen(this.expanded::get);
            this.toggleButton = textBtn;
        }
        if (richTitle != null) {
            this.toggleButton.richTooltip(() -> java.util.List.of(richTitle));
        } else if (title != null && !title.isEmpty()) {
            this.toggleButton.tooltip(title);
        }
        this.toggleButton.onClick(e -> toggle());

        Row header = new Row().alignCross(Align.CENTER).gap(4);
        header.addChild(toggleButton);
        if (icon != null && richTitle != null) {
            Label titleLabel = Label.ofRich(richTitle);
            titleLabel.visibleWhen(this.expanded::get);
            header.addChild(titleLabel);
        } else if (icon != null && title != null && !title.isEmpty()) {
            Label titleLabel = new Label(title);
            titleLabel.visibleWhen(this.expanded::get);
            header.addChild(titleLabel);
        }

        this.bodyContainer = new Column();
        if (body != null) {
            this.bodyContainer.addChild(body);
        }
        this.bodyContainer.visibleWhen(this.expanded::get);

        addChildren(header, bodyContainer);
    }

    public State<Boolean> expandedState() {
        return expanded;
    }

    public boolean isExpanded() {
        return Boolean.TRUE.equals(expanded.get());
    }

    public void setExpanded(boolean value) {
        expanded.set(value);
    }

    public void toggle() {
        expanded.update(v -> !Boolean.TRUE.equals(v));
    }

    public UIElement toggleButton() {
        return toggleButton;
    }
}
