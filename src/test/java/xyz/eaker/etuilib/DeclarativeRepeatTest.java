package xyz.eaker.etuilib;

import org.junit.jupiter.api.Test;
import xyz.eaker.etuilib.core.Rect;
import xyz.eaker.etuilib.core.UIRoot;
import xyz.eaker.etuilib.layout.Row;
import xyz.eaker.etuilib.widget.Label;
import xyz.eaker.etuilib.widget.UI;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeclarativeRepeatTest {

    @Test
    void repeatAndForEachBuildSiblingArraysAndSkipNulls() {
        Row row = UI.row(r -> r.gap(2),
                UI.repeat(4, i -> i == 2 ? null : UI.slot("u_" + i)));
        assertEquals(3, row.children().size());

        UIRoot root = new UIRoot(UI.column(row));
        root.resize(200, 100);
        root.layoutIfNeeded();
        // 3 slots (18px each) + 2 gaps (2px each) = 58px
        assertEquals(new Rect(0, 0, 58, 18), row.globalRect());

        Row fromList = UI.row(UI.forEach(List.of("a", "b", "c"), (idx, name) -> UI.label(idx + ":" + name)));
        assertEquals(3, fromList.children().size());
        assertEquals("1:b", ((Label) fromList.children().get(1)).currentText());
    }

    @Test
    void addRepeatAndAddEachSupportMixedSiblings() {
        Row mixed = UI.row(r -> r.gap(4)
                .addChild(UI.label("Upgrades:"))
                .addRepeat(3, i -> UI.slot("up_" + i))
                .addEach(List.of("x", "y"), name -> UI.label(name))
                .addChild(UI.button("OK")));

        assertEquals(7, mixed.children().size());
        assertEquals("Upgrades:", ((Label) mixed.children().get(0)).currentText());
        assertEquals("x", ((Label) mixed.children().get(4)).currentText());
        assertEquals("y", ((Label) mixed.children().get(5)).currentText());
    }

    @Test
    void layoutFactoriesAcceptCollectionsDirectly() {
        List<Label> labels = List.of(UI.label("A"), UI.label("B"));
        Row r = UI.row(cfg -> cfg.gap(3), labels);
        assertEquals(2, r.children().size());
        assertEquals(2, UI.column(labels).children().size());
        assertEquals(2, UI.stack(labels).children().size());
        assertEquals(2, UI.grid(g -> g.columns(2), labels).children().size());
    }
}
