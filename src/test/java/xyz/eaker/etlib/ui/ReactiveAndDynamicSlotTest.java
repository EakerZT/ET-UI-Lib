package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.Computed;
import xyz.eaker.etlib.ui.core.Reactive;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.widget.DynamicTabController;
import xyz.eaker.etlib.ui.widget.Label;
import xyz.eaker.etlib.ui.widget.SlotWidget;
import xyz.eaker.etlib.ui.widget.TabEntry;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ReactiveAndDynamicSlotTest {

    @Test
    void effectTracksConditionalBranchesAndDropsStaleDependencies() {
        State<Boolean> useA = State.of(true);
        State<Integer> a = State.of(1);
        State<Integer> b = State.of(100);

        AtomicInteger runs = new AtomicInteger();
        AtomicInteger observed = new AtomicInteger();

        try (Reactive.Effect effect = Reactive.effect(() -> {
            runs.incrementAndGet();
            observed.set(useA.get() ? a.get() : b.get());
        })) {
            assertEquals(1, runs.get());
            assertEquals(1, observed.get());

            // b is NOT read while useA == true -> mutating b must not trigger effect
            b.set(200);
            assertEquals(1, runs.get());

            // a IS read -> mutating a triggers effect
            a.set(2);
            assertEquals(2, runs.get());
            assertEquals(2, observed.get());

            // Switch branch to b -> stale dependency on a must be dropped
            useA.set(false);
            assertEquals(3, runs.get());
            assertEquals(200, observed.get());

            a.set(999);
            assertEquals(3, runs.get(), "Stale dependency 'a' must no longer trigger effect");

            b.set(300);
            assertEquals(4, runs.get());
            assertEquals(300, observed.get());
        }

        // Disposed effect stops reacting
        b.set(400);
        assertEquals(4, runs.get());
    }

    @Test
    void computedMemoizesDeduplicatesAndWorksWithBatchAndUntracked() {
        State<Integer> volts = State.of(32);
        State<Integer> amps = State.of(4);
        AtomicInteger computeCount = new AtomicInteger();
        AtomicInteger effectCount = new AtomicInteger();

        Computed<Integer> watts = Computed.of(() -> {
            computeCount.incrementAndGet();
            return volts.get() * amps.get();
        });
        Computed<Boolean> isHighPower = watts.map(w -> w >= 512);

        try (Reactive.Effect eff = Reactive.effect(() -> {
            effectCount.incrementAndGet();
            isHighPower.get();
        })) {
            assertEquals(1, computeCount.get());
            assertEquals(1, effectCount.get());
            assertFalse(isHighPower.get());

            // Batch mutating both volts and amps -> effect runs only once
            Reactive.batch(() -> {
                volts.set(128);
                amps.set(4); // 512 W -> flips isHighPower to true
            });
            assertTrue(isHighPower.get());
            assertEquals(2, effectCount.get());

            // Changing watts from 512 to 1024 keeps isHighPower == true -> downstream effect suppressed
            amps.set(8);
            assertEquals(1024, watts.get());
            assertEquals(2, effectCount.get(), "Unchanged derived boolean must not re-run downstream effect");

            // untracked read does not subscribe
            State<Integer> ignored = State.of(10);
            AtomicInteger untrackedRuns = new AtomicInteger();
            try (Reactive.Effect uEff = Reactive.effect(() -> {
                untrackedRuns.incrementAndGet();
                Reactive.untracked(ignored::get);
            })) {
                ignored.set(20);
                assertEquals(1, untrackedRuns.get());
            }
        }
    }

    @Test
    void dynamicLabelAndMountedLifecycleAutoLayoutAndAutoDispose() {
        State<String> title = State.of("Hi");
        AtomicInteger effectRuns = new AtomicInteger();

        Label label = ETUI.label(title);
        label.bindEffect(() -> {
            title.get();
            effectRuns.incrementAndGet();
        });

        DynamicTabController tabs = new DynamicTabController(
                new TabEntry("tab1", "Tab 1", IDrawable.solid(0xFF00FF00), () -> label),
                new TabEntry("tab2", "Tab 2", IDrawable.solid(0xFF0000FF), () -> ETUI.label("Other"))
        );

        UIRoot root = new UIRoot(ETUI.column(ETUI.tabContent(tabs)));
        root.resize(300, 200);
        root.layoutIfNeeded();

        int initialWidth = label.measuredSize().width();
        assertEquals(1, effectRuns.get());

        // Mutating State automatically invalidates layout and resizes Label without manual markLayoutDirty()
        title.set("Much Longer Reactive Label");
        root.layoutIfNeeded();
        assertTrue(label.measuredSize().width() > initialWidth, "Label width must expand reactively");
        assertEquals(2, effectRuns.get());

        // Switching away unmounts label -> its bound Effect is automatically disposed
        tabs.select("tab2");
        root.layoutIfNeeded();
        title.set("Changed While Unmounted");
        assertEquals(2, effectRuns.get(), "Unmounted element effect must not run");

        // Switching back re-mounts label and restarts its Effect
        tabs.select("tab1");
        root.layoutIfNeeded();
        assertEquals(3, effectRuns.get());

        // Disposing root cleans up everything
        root.dispose();
        title.set("After Dispose");
        assertEquals(3, effectRuns.get());
    }

    @Test
    void scrollViewClipsSlotWidgetVisibilityAndNotifiesAfterLayout() {
        SlotWidget topSlot = ETUI.slot("slot_0", "machine_input");
        SlotWidget bottomSlot = ETUI.slot("slot_5", "machine_input");

        int[] lastSyncedTopPos = new int[]{-1, -1};
        topSlot.onPositionSync((x, y) -> {
            lastSyncedTopPos[0] = x;
            lastSyncedTopPos[1] = y;
        });

        var content = ETUI.column();
        content.addChild(topSlot);
        for (int i = 1; i <= 4; i++) {
            content.addChild(ETUI.slot("slot_" + i, "machine_input"));
        }
        content.addChild(bottomSlot); // 6 * 18 = 108px tall

        var scrollView = ETUI.scrollView(sv -> sv.size(36, 36), content); // viewport = 36px (2 slots visible)
        UIRoot root = new UIRoot(ETUI.column(scrollView));

        AtomicInteger afterLayoutCalls = new AtomicInteger();
        root.setOnAfterLayout(afterLayoutCalls::incrementAndGet);

        root.resize(200, 200);
        root.layoutIfNeeded();

        assertEquals(1, afterLayoutCalls.get());
        assertEquals("slot_0", topSlot.slotKey());
        assertEquals(-1, topSlot.slotIndex());
        assertEquals(1, lastSyncedTopPos[0]);
        assertEquals(1, lastSyncedTopPos[1]);
        assertTrue(topSlot.isWithinClipBounds());
        assertFalse(bottomSlot.isWithinClipBounds(), "Slot scrolled below viewport must report outside clip bounds");

        // Scroll to bottom -> topSlot goes out of clip bounds, bottomSlot enters clip bounds
        scrollView.setScrollProgress(1.0f);
        root.layoutIfNeeded();
        assertEquals(2, afterLayoutCalls.get());
        assertFalse(topSlot.isWithinClipBounds());
        assertTrue(bottomSlot.isWithinClipBounds());
        assertTrue(lastSyncedTopPos[1] < 0, "Scrolled-up slot callback receives shifted Y coordinate");
    }
}
