package xyz.eaker.etlib.ui.core;

import xyz.eaker.etlib.ui.render.IDrawable;

import java.util.Objects;

/**
 * Active drag-and-drop session (e.g. dragging an ingredient from JIV to a {@link IGhostDropTarget}).
 * While active, {@link UIRoot} highlights all accepting drop targets, renders the preview icon
 * at the cursor, and completes or cancels the drop on mouse release / ESC.
 */
public record DragSession(
        Object payload,
        IDrawable preview,
        int previewWidth,
        int previewHeight,
        int targetHighlightColor,
        Runnable onComplete,
        Runnable onCancel
) {

    public static final int DEFAULT_TARGET_HIGHLIGHT = 0x5539C5BB;

    public DragSession {
        Objects.requireNonNull(payload, "drag payload must not be null");
    }

    public static DragSession of(Object payload, IDrawable preview) {
        return new DragSession(payload, preview, 16, 16, DEFAULT_TARGET_HIGHLIGHT, null, null);
    }
}
