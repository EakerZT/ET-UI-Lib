package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IDrawable;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Definition of a single tab identified by a stable string ID (safe under dynamic add/remove).
 */
public final class TabEntry {

    private final String id;
    private final String tooltip;
    private final Object richTooltip;
    private final List<?> richTooltipLines;
    private final IDrawable icon;
    private final Supplier<UIElement> contentFactory;
    private UIElement cachedContent;

    public TabEntry(String id, String tooltip, IDrawable icon, Supplier<UIElement> contentFactory) {
        this(id, tooltip, null, null, icon, contentFactory);
    }

    private TabEntry(
            String id,
            String tooltip,
            Object richTooltip,
            List<?> richTooltipLines,
            IDrawable icon,
            Supplier<UIElement> contentFactory
    ) {
        this.id = Objects.requireNonNull(id, "Tab id must not be null");
        this.tooltip = tooltip;
        this.richTooltip = richTooltip;
        this.richTooltipLines = richTooltipLines;
        this.icon = icon;
        this.contentFactory = Objects.requireNonNull(contentFactory, "Tab contentFactory must not be null");
    }

    /**
     * Creates a tab with a platform rich tooltip object (e.g. MC {@code Component}).
     */
    public static TabEntry ofRich(String id, Object richTooltip, IDrawable icon, Supplier<UIElement> contentFactory) {
        return new TabEntry(id, richTooltip != null ? richTooltip.toString() : null, richTooltip, null, icon, contentFactory);
    }

    /**
     * Creates a tab with multiple platform rich tooltip lines (e.g. {@code List<Component>}).
     */
    public static TabEntry ofRichLines(String id, List<?> richTooltipLines, IDrawable icon, Supplier<UIElement> contentFactory) {
        List<?> copy = richTooltipLines == null ? List.of() : List.copyOf(richTooltipLines);
        String fallback = copy.isEmpty() ? null : String.valueOf(copy.get(0));
        return new TabEntry(id, fallback, null, copy, icon, contentFactory);
    }

    public String id() {
        return id;
    }

    public String tooltip() {
        return tooltip;
    }

    public Object richTooltip() {
        return richTooltip;
    }

    public List<?> richTooltipLines() {
        return richTooltipLines;
    }

    public IDrawable icon() {
        return icon;
    }

    public UIElement content() {
        if (cachedContent == null) {
            cachedContent = contentFactory.get();
        }
        return cachedContent;
    }
}
