package xyz.eaker.etuilib.neoforge;

import xyz.eaker.etuilib.core.UIRoot;

/**
 * Implemented by Minecraft {@code Screen}s that host an ET-UILib {@link UIRoot}
 * (including {@link ETContainerScreen}, {@link ETScreen}, and custom hybrid screens).
 *
 * <p>Allows global overlays such as JIV to uniformly query occupied exclusion areas,
 * hovered resources, and ghost drop targets without per-mod integration handlers.
 */
public interface IETUIScreen {

    /**
     * Returns this screen's active {@link UIRoot}, or {@code null} if not initialized yet.
     */
    UIRoot uiRoot();
}
