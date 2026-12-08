package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;

/**
 * Displays the active tab's content subtree managed by a DynamicTabController.
 * Switching or removing tabs updates children in-place without recreating the screen,
 * and automatically disposes reactive subscriptions on unmount.
 */
public class TabContent extends UIElement {

    private final DynamicTabController controller;

    public TabContent(DynamicTabController controller) {
        this.controller = controller;
        syncActiveChild();
        bindEffect(this::syncActiveChild);
    }

    private void syncActiveChild() {
        // Read reactive active tab (tracks both activeTabId and tabs list)
        UIElement nextChild = controller.activeTab().map(TabEntry::content).orElse(null);
        if (children.size() == 1 && children.get(0) == nextChild) {
            return;
        }
        clearChildren();
        if (nextChild != null) {
            addChild(nextChild);
        }
        markLayoutDirty();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        if (children.isEmpty()) {
            return new Size(padding.horizontal(), padding.vertical());
        }
        Size s = children.get(0).measure(constraints.deflate(padding));
        return new Size(s.width() + padding.horizontal(), s.height() + padding.vertical());
    }
}
