package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.OverlayEntry;
import xyz.eaker.etuilib.core.PopoverPlacement;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.core.UIRoot;
import xyz.eaker.etuilib.layout.Grid;
import xyz.eaker.etuilib.render.IDrawable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Anchored grid selector popover (e.g. direction picker, voltage tier, color, or 3x8 circuit grid).
 * Selecting a new option submits immediately and closes; clicking the already-selected option
 * closes silently without playing click sound or re-submitting.
 */
public class ChoicePopover<T> extends Grid {

    public record Option<T>(T value, String label, Object richLabel, IDrawable icon, String tooltip, Object richTooltip) {
        public Option(T value, String label, IDrawable icon, String tooltip) {
            this(value, label, null, icon, tooltip, null);
        }

        public static <T> Option<T> ofIcon(T value, IDrawable icon, String tooltip) {
            return new Option<>(value, null, null, icon, tooltip, null);
        }

        public static <T> Option<T> ofRichIcon(T value, IDrawable icon, Object richTooltip) {
            return new Option<>(value, null, null, icon, null, richTooltip);
        }

        public static <T> Option<T> ofText(T value, String label, String tooltip) {
            return new Option<>(value, label, null, null, tooltip, null);
        }

        public static <T> Option<T> ofRichText(T value, Object richLabel, Object richTooltip) {
            return new Option<>(value, null, richLabel, null, null, richTooltip);
        }
    }

    private OverlayEntry activeEntry;

    public ChoicePopover(
            List<Option<T>> options,
            int columns,
            int cellW,
            int cellH,
            Supplier<T> currentValueSupplier,
            Consumer<T> onSelect
    ) {
        columns(Math.max(1, columns));
        cellSize(cellW, cellH);
        gap(2, 2);
        padding(4);
        occupiesScreenSpace(true);
        background((canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), effectiveTint()));

        for (Option<T> opt : options) {
            UIElement btn;
            if (opt.icon() != null) {
                IconButton iconBtn = new IconButton(opt.icon());
                iconBtn.size(cellW, cellH);
                iconBtn.selectedWhen(() -> currentValueSupplier != null && Objects.equals(currentValueSupplier.get(), opt.value()))
                        .playSoundOnClick(false);
                btn = iconBtn;
            } else {
                Button textBtn = new Button();
                textBtn.size(cellW, cellH);
                if (opt.richLabel() != null) {
                    textBtn.richText(opt.richLabel());
                } else if (opt.label() != null && !opt.label().isEmpty()) {
                    textBtn.text(opt.label());
                }
                textBtn.selectedWhen(() -> currentValueSupplier != null && Objects.equals(currentValueSupplier.get(), opt.value()))
                        .playSoundOnClick(false);
                btn = textBtn;
            }
            if (opt.richTooltip() != null) {
                btn.richTooltip(() -> List.of(opt.richTooltip()));
            } else if (opt.tooltip() != null && !opt.tooltip().isEmpty()) {
                btn.tooltip(opt.tooltip());
            }
            btn.onClick(e -> {
                boolean same = currentValueSupplier != null && Objects.equals(currentValueSupplier.get(), opt.value());
                if (!same) {
                    if (root != null) {
                        root.playClickSound();
                    }
                    if (onSelect != null) {
                        onSelect.accept(opt.value());
                    }
                }
                close();
            });
            addChild(btn);
        }
    }

    public OverlayEntry openAnchored(UIRoot root, UIElement anchor, PopoverPlacement placement) {
        return openAnchored(root, anchor, placement, null);
    }

    public OverlayEntry openAnchored(UIRoot root, UIElement anchor, PopoverPlacement placement, Runnable onDismiss) {
        this.activeEntry = root.openPopover(anchor::globalRect, placement, 2, this, () -> {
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
