package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.TextField;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class TextFieldFocusAndBlurTest {

    private static final int KEY_ESCAPE = 256;
    private static final int KEY_ENTER = 257;

    @Test
    void normalBlurSubmitsOnlyWhenChangedAndValid() {
        State<String> state = State.of("10");
        List<String> submitted = new ArrayList<>();
        List<String> blurred = new ArrayList<>();

        TextField field = ETUI.textField(state)
                .validator(s -> !s.isEmpty() && s.matches("\\d+"))
                .onSubmit(submitted::add)
                .onBlur(blurred::add)
                .submitOnBlur(true);
        Button other = ETUI.button("Other");

        UIRoot root = new UIRoot(ETUI.row(field, other));
        root.resize(200, 40);
        root.layoutIfNeeded();

        // Focus then blur without editing -> onBlur fires, no submit
        root.setFocused(field);
        root.setFocused(other);
        assertEquals(List.of("10"), blurred);
        assertEquals(List.of(), submitted);

        // Focus, edit to valid new value, blur -> submits once
        root.setFocused(field);
        state.set("42");
        root.setFocused(null);
        assertEquals(List.of("10", "42"), blurred);
        assertEquals(List.of("42"), submitted);

        // Focus, edit to invalid value (bypassing input filter via state), blur -> onBlur fires, no submit
        root.setFocused(field);
        state.set("abc");
        root.setFocused(other);
        assertEquals(List.of("10", "42", "abc"), blurred);
        assertEquals(List.of("42"), submitted);
    }

    @Test
    void enterSubmitPreventsDuplicateBlurSubmitForSameText() {
        State<String> state = State.of("init");
        List<String> submitted = new ArrayList<>();
        List<String> blurred = new ArrayList<>();

        TextField field = ETUI.textField(state)
                .onSubmit(submitted::add)
                .onBlur(blurred::add)
                .submitOnBlur(true);

        UIRoot root = new UIRoot(ETUI.column(field));
        root.resize(120, 40);
        root.layoutIfNeeded();

        root.setFocused(field);
        state.set("edited");
        root.onKeyDown(KEY_ENTER, 0, 0);
        assertEquals(List.of("edited"), submitted);

        // Blurring afterward fires onBlur but does NOT submit the same text again
        root.setFocused(null);
        assertEquals(List.of("edited"), blurred);
        assertEquals(List.of("edited"), submitted);

        // Re-focusing and editing again submits on next normal blur
        root.setFocused(field);
        state.set("edited2");
        root.setFocused(null);
        assertEquals(List.of("edited", "edited2"), submitted);
    }

    @Test
    void escapeTriggersCancelThenBlurButSkipsAutoSubmit() {
        State<String> state = State.of("old");
        List<String> events = new ArrayList<>();

        TextField field = ETUI.textField(state)
                .onCancel(() -> events.add("cancel"))
                .onBlur(t -> events.add("blur:" + t))
                .onSubmit(t -> events.add("submit:" + t))
                .submitOnBlur(true);

        UIRoot root = new UIRoot(ETUI.column(field));
        root.resize(120, 40);
        root.layoutIfNeeded();

        root.setFocused(field);
        state.set("draft");
        root.onKeyDown(KEY_ESCAPE, 0, 0);

        assertNull(root.focusedElement());
        assertEquals(List.of("cancel", "blur:draft"), events);
    }

    @Test
    void disposeFiresFocusLostWithDisposeReasonAndSkipsAutoSubmit() {
        State<String> state = State.of("old");
        List<String> submitted = new ArrayList<>();
        List<String> blurred = new ArrayList<>();
        List<IUIEvent.FocusLostReason> reasons = new ArrayList<>();

        TextField field = new TextField(state) {
            @Override
            public void onEvent(IUIEvent event) {
                if (event instanceof IUIEvent.FocusLost lost) {
                    reasons.add(lost.reason());
                }
                super.onEvent(event);
            }
        };
        field.onSubmit(submitted::add).onBlur(blurred::add).submitOnBlur(true);

        UIRoot root = new UIRoot(ETUI.column(field));
        root.resize(120, 40);
        root.layoutIfNeeded();

        root.setFocused(field);
        state.set("unsaved");
        field.selectAll();
        root.dispose();

        assertNull(root.focusedElement());
        assertFalse(field.hasSelection());
        assertEquals(List.of(IUIEvent.FocusLostReason.DISPOSE), reasons);
        assertEquals(List.of("unsaved"), blurred);
        assertEquals(List.of(), submitted);
    }
}
