package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.OverlayEntry;
import xyz.eaker.etlib.ui.core.OverlayLayer;
import xyz.eaker.etlib.ui.core.PopoverPlacement;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.layout.Column;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.ISyncTransport;
import xyz.eaker.etlib.ui.sync.SyncAction;
import xyz.eaker.etlib.ui.sync.SyncManager;
import xyz.eaker.etlib.ui.sync.SyncedRowWindow;
import xyz.eaker.etlib.ui.sync.SyncedTabScope;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.DynamicTabController;
import xyz.eaker.etlib.ui.widget.ScrollBar;
import xyz.eaker.etlib.ui.widget.ScrollableSlotGrid;
import xyz.eaker.etlib.ui.widget.TabEntry;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabScopeAndScrollGridTest {

    private static SyncManager[] linkedPair() {
        SyncManager[] pair = new SyncManager[2];
        pair[0] = new SyncManager(false, new ISyncTransport() {
            @Override public void sendToClient(String key, byte[] payload) { pair[1].receiveFromServer(key, payload); }
            @Override public void sendToServer(String key, byte[] payload) {}
        });
        pair[1] = new SyncManager(true, new ISyncTransport() {
            @Override public void sendToClient(String key, byte[] payload) {}
            @Override public void sendToServer(String key, byte[] payload) { pair[0].receiveFromClient(key, payload); }
        });
        return pair;
    }

    @Test
    void syncedTabScopeGuardsServerActionsAndBindsController() {
        SyncManager[] pair = linkedPair();
        SyncManager server = pair[0];
        SyncManager client = pair[1];

        SyncedTabScope serverTabs = new SyncedTabScope(server, "active_tab", "main",
                id -> id.equals("main") || id.equals("cover"));
        SyncedTabScope clientTabs = new SyncedTabScope(client, "active_tab", "main");

        List<String> executed = new ArrayList<>();
        serverTabs.tabAction("main", "ping", () -> executed.add("main"));
        serverTabs.tabAction("cover", "set_val", ISyncCodec.INT, v -> executed.add("cover:" + v));

        SyncAction<Void> clientMainPing = clientTabs.tabAction("main", "ping", () -> {});
        SyncAction<Integer> clientCoverSet = clientTabs.tabAction("cover", "set_val", ISyncCodec.INT, v -> {});

        server.broadcastChanges();

        // Active tab is "main": main action runs, cover action is rejected on server
        clientMainPing.invoke();
        clientCoverSet.invoke(42);
        assertEquals(List.of("main"), executed);

        // Bind client controller and switch to "cover"
        DynamicTabController controller = new DynamicTabController(
                new TabEntry("main", "Main", null, () -> ETUI.label("Main")),
                new TabEntry("cover", "Cover", null, () -> ETUI.label("Cover"))
        );
        Runnable unbind = clientTabs.bindController(controller);
        controller.select("cover");
        server.broadcastChanges();

        assertEquals("cover", serverTabs.activeTabId());
        assertEquals("cover", clientTabs.activeTabId());

        // Now cover action runs and main action is rejected
        clientMainPing.invoke();
        clientCoverSet.invoke(99);
        assertEquals(List.of("main", "cover:99"), executed);

        // Disallowed tab ID is ignored by server predicate
        clientTabs.select("hacked");
        server.broadcastChanges();
        assertEquals("cover", serverTabs.activeTabId());

        unbind.run();
    }

    @Test
    void scrollableSlotGridSynchronizesRowsWheelAndScrollBar() {
        SyncManager[] pair = linkedPair();
        SyncManager server = pair[0];
        SyncManager client = pair[1];

        // 27 slots in 9x3, only 2 rows visible -> maxTopRow = 1
        SyncedRowWindow serverWin = new SyncedRowWindow(server, "grid_row", 27, 9, 2);
        SyncedRowWindow clientWin = new SyncedRowWindow(client, "grid_row", 27, 9, 2);
        server.broadcastChanges();

        assertTrue(serverWin.canScroll());
        assertEquals(1, serverWin.maxTopRow());
        assertTrue(serverWin.isItemVisible(0));
        assertTrue(serverWin.isItemVisible(17));
        assertFalse(serverWin.isItemVisible(18));

        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 27; i++) {
            keys.add("slot_" + i);
        }
        ScrollableSlotGrid grid = ScrollableSlotGrid.ofKeys(clientWin, keys, "storage");
        ScrollBar bar = ETUI.scrollBar(grid);
        bar.height(36);

        UIRoot root = new UIRoot(ETUI.row(grid, bar));
        root.resize(240, 100);
        root.layoutIfNeeded();

        assertEquals(new Rect(0, 0, 162, 36), grid.globalRect());
        assertTrue(grid.children().get(0).isVisible());
        assertFalse(grid.children().get(18).isVisible());

        // Mouse wheel down on grid -> syncs topRow=1 to server and updates visible rows
        root.onMouseScroll(20, 10, 0, -1);
        server.broadcastChanges();
        root.layoutIfNeeded();

        assertEquals(1, serverWin.topRow());
        assertEquals(1, clientWin.topRow());
        assertFalse(serverWin.isItemVisible(0));
        assertTrue(serverWin.isItemVisible(9));
        assertTrue(serverWin.isItemVisible(26));
        assertFalse(grid.children().get(0).isVisible());
        assertTrue(grid.children().get(9).isVisible());
        assertTrue(grid.children().get(26).isVisible());
        assertEquals(new Rect(0, 0, 18, 18), grid.children().get(9).globalRect());
        assertEquals(new Rect(0, 18, 18, 18), grid.children().get(18).globalRect());
    }

    @Test
    void anchoredPopoverAutomaticallyDismissesWhenAnchorUnmountsOnTabSwitch() {
        DynamicTabController tabs = new DynamicTabController(
                new TabEntry("a", "A", null, () -> ETUI.button("Open").id("anchor_btn")),
                new TabEntry("b", "B", null, () -> ETUI.label("Tab B"))
        );
        Column rootContent = ETUI.column(ETUI.tabContent(tabs));
        UIRoot root = new UIRoot(rootContent);
        root.resize(200, 120);
        root.layoutIfNeeded();

        Button anchor = (Button) rootContent.findById("anchor_btn");
        AtomicBoolean dismissed = new AtomicBoolean(false);
        OverlayEntry entry = root.openPopover(anchor, PopoverPlacement.BOTTOM, 2, ETUI.label("Popup"), () -> dismissed.set(true));
        root.layoutIfNeeded();

        assertTrue(root.overlays().entries(OverlayLayer.POPOVER).contains(entry));
        assertFalse(dismissed.get());

        // Switching tab unmounts anchor -> next layout automatically prunes the popover
        tabs.select("b");
        root.layoutIfNeeded();

        assertTrue(dismissed.get());
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));

        // Also test hiding an anchor via visible(false)
        AtomicInteger hiddenDismissed = new AtomicInteger(0);
        Button stayAnchor = ETUI.button("Stay");
        UIRoot root2 = new UIRoot(ETUI.column(stayAnchor));
        root2.resize(200, 120);
        root2.layoutIfNeeded();
        root2.openPopover(stayAnchor, PopoverPlacement.BOTTOM, 2, ETUI.label("P2"), hiddenDismissed::incrementAndGet);
        root2.layoutIfNeeded();
        stayAnchor.visible(false);
        root2.layoutIfNeeded();
        assertEquals(1, hiddenDismissed.get());
        assertFalse(root2.overlays().hasOverlays(OverlayLayer.POPOVER));
    }
}
