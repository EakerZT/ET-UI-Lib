package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.OverlayEntry;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.layout.Column;
import xyz.eaker.etlib.ui.layout.Row;
import xyz.eaker.etlib.ui.layout.Spacer;

/**
 * Fixed modal sub-window (Dialog) with a title header, close button, and body content.
 * Opening via {@link #openIn(UIRoot)} pushes onto {@link UIRoot}'s modal overlay stack,
 * respects ESC dismissal (after any nested popovers), and restores previous focus on close.
 */
public class Dialog extends Column {

    private final Button closeButton;
    private OverlayEntry activeEntry;

    public Dialog(String title, UIElement content) {
        this(new Label(title != null ? title : ""), content);
    }

    public static Dialog ofRich(Object richTitle, UIElement content) {
        return new Dialog(Label.ofRich(richTitle != null ? richTitle : ""), content);
    }

    private Dialog(Label titleLabel, UIElement content) {
        padding(6);
        gap(6);
        occupiesScreenSpace(true);
        background((canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), effectiveTint()));

        this.closeButton = new Button("×");
        this.closeButton.size(16, 16)
                .tooltip("关闭")
                .onClick(e -> close());

        Row header = new Row().alignCross(Align.CENTER).gap(8);
        header.addChildren(titleLabel, new Spacer(1f), closeButton);

        addChild(header);
        if (content != null) {
            addChild(content);
        }
    }

    public Button closeButton() {
        return closeButton;
    }

    public OverlayEntry openIn(UIRoot root) {
        return openIn(root, null);
    }

    public OverlayEntry openIn(UIRoot root, Runnable onDismiss) {
        if (activeEntry != null && root != null) {
            root.overlays().remove(activeEntry);
        }
        this.activeEntry = root.openModal(this, () -> {
            this.activeEntry = null;
            if (onDismiss != null) {
                onDismiss.run();
            }
        });
        return this.activeEntry;
    }

    public void close() {
        if (activeEntry != null && root != null) {
            root.overlays().remove(activeEntry);
        }
    }
}
