package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.layout.Row;
import xyz.eaker.etlib.ui.widget.Label;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeclarativeRepeatTest {

    @Test
    void repeatAndForEachBuildSiblingArraysAndSkipNulls() {
        Row row = ETUI.row(r -> r.gap(2),
                ETUI.repeat(4, i -> i == 2 ? null : ETUI.slot("u_" + i)));
        assertEquals(3, row.children().size());

        UIRoot root = new UIRoot(ETUI.column(row));
        root.resize(200, 100);
        root.layoutIfNeeded();
        // 3 slots (18px each) + 2 gaps (2px each) = 58px
        assertEquals(new Rect(0, 0, 58, 18), row.globalRect());

        Row fromList = ETUI.row(ETUI.forEach(List.of("a", "b", "c"), (idx, name) -> ETUI.label(idx + ":" + name)));
        assertEquals(3, fromList.children().size());
        assertEquals("1:b", ((Label) fromList.children().get(1)).currentText());
    }

    @Test
    void addRepeatAndAddEachSupportMixedSiblings() {
        Row mixed = ETUI.row(r -> r.gap(4)
                .addChild(ETUI.label("Upgrades:"))
                .addRepeat(3, i -> ETUI.slot("up_" + i))
                .addEach(List.of("x", "y"), name -> ETUI.label(name))
                .addChild(ETUI.button("OK")));

        assertEquals(7, mixed.children().size());
        assertEquals("Upgrades:", ((Label) mixed.children().get(0)).currentText());
        assertEquals("x", ((Label) mixed.children().get(4)).currentText());
        assertEquals("y", ((Label) mixed.children().get(5)).currentText());
    }

    @Test
    void layoutFactoriesAcceptCollectionsDirectly() {
        List<Label> labels = List.of(ETUI.label("A"), ETUI.label("B"));
        Row r = ETUI.row(cfg -> cfg.gap(3), labels);
        assertEquals(2, r.children().size());
        assertEquals(2, ETUI.column(labels).children().size());
        assertEquals(2, ETUI.stack(labels).children().size());
        assertEquals(2, ETUI.grid(g -> g.columns(2), labels).children().size());
    }
}
