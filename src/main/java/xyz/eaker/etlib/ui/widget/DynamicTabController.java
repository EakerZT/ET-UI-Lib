package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.ObservableList;
import xyz.eaker.etlib.ui.core.State;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages a dynamic list of tabs and the currently selected tab ID.
 * Safely handles runtime add/remove without index corruption, automatically falling
 * back to an adjacent tab if the currently active tab is removed.
 */
public class DynamicTabController {

    private final ObservableList<TabEntry> tabs = new ObservableList<>();
    private final State<String> activeTabId = State.of(null);

    public DynamicTabController(TabEntry... initialTabs) {
        for (TabEntry tab : initialTabs) {
            addTab(tab);
        }
    }

    public ObservableList<TabEntry> tabs() {
        return tabs;
    }

    public State<String> activeTabId() {
        return activeTabId;
    }

    public Optional<TabEntry> activeTab() {
        String id = activeTabId.get();
        if (id == null) return Optional.empty();
        for (TabEntry entry : tabs.view()) {
            if (entry.id().equals(id)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    public void select(String tabId) {
        for (TabEntry entry : tabs.view()) {
            if (entry.id().equals(tabId)) {
                activeTabId.set(tabId);
                return;
            }
        }
    }

    public void addTab(TabEntry entry) {
        Objects.requireNonNull(entry);
        // Prevent duplicate IDs
        removeTab(entry.id());
        tabs.add(entry);
        if (activeTabId.get() == null) {
            activeTabId.set(entry.id());
        }
    }

    public boolean removeTab(String tabId) {
        List<TabEntry> current = tabs.view();
        int removeIndex = -1;
        for (int i = 0; i < current.size(); i++) {
            if (current.get(i).id().equals(tabId)) {
                removeIndex = i;
                break;
            }
        }
        if (removeIndex < 0) return false;

        boolean wasActive = Objects.equals(activeTabId.get(), tabId);
        tabs.removeIf(t -> t.id().equals(tabId));

        if (wasActive) {
            if (tabs.isEmpty()) {
                activeTabId.set(null);
            } else {
                int fallbackIdx = Math.min(removeIndex, tabs.size() - 1);
                activeTabId.set(tabs.get(fallbackIdx).id());
            }
        }
        return true;
    }

    public void setTabs(List<TabEntry> newTabs) {
        String prevActive = activeTabId.get();
        tabs.setAll(newTabs);
        boolean stillExists = prevActive != null && newTabs.stream().anyMatch(t -> t.id().equals(prevActive));
        if (!stillExists) {
            activeTabId.set(newTabs.isEmpty() ? null : newTabs.get(0).id());
        }
    }

    /**
     * Replaces visible tabs and sets the active ID explicitly, allowing {@code activeId}
     * to be absent from the currently displayed slice (e.g. paginated tab strips).
     */
    public void setTabsWithActive(List<TabEntry> newTabs, String activeId) {
        tabs.setAll(newTabs);
        activeTabId.set(activeId);
    }
}
