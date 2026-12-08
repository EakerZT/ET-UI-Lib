package xyz.eaker.etlib.ui.core;

/**
 * UI input events dispatched with target, modifier flags (Shift/Ctrl/Alt), and bubbling support.
 */
public sealed interface IUIEvent permits
        IUIEvent.MouseDown,
        IUIEvent.MouseUp,
        IUIEvent.MouseClick,
        IUIEvent.MouseScroll,
        IUIEvent.MouseDrag,
        IUIEvent.KeyDown,
        IUIEvent.KeyUp,
        IUIEvent.CharTyped,
        IUIEvent.FocusGained,
        IUIEvent.FocusLost {

    enum FocusLostReason {
        /** Focus moved to another widget, cleared via Escape/blank click, or changed programmatically. */
        NORMAL,
        /** Focus cleared because the owning {@link UIRoot} is being disposed (screen closed/switched). */
        DISPOSE
    }

    int MOD_SHIFT = 1;
    int MOD_CONTROL = 2;
    int MOD_ALT = 4;
    int MOD_SUPER = 8;

    final class EventState {
        private boolean consumed = false;

        public boolean isConsumed() {
            return consumed;
        }

        public void consume() {
            this.consumed = true;
        }
    }

    EventState state();

    int modifiers();

    default boolean isShiftDown() {
        return (modifiers() & MOD_SHIFT) != 0;
    }

    default boolean isCtrlDown() {
        return (modifiers() & (MOD_CONTROL | MOD_SUPER)) != 0;
    }

    default boolean isAltDown() {
        return (modifiers() & MOD_ALT) != 0;
    }

    default boolean isConsumed() {
        return state().isConsumed();
    }

    default void consume() {
        state().consume();
    }

    record MouseDown(double mouseX, double mouseY, int button, int modifiers, boolean doubleClick, UIElement target, EventState state) implements IUIEvent {
        public MouseDown(double mouseX, double mouseY, int button, UIElement target) {
            this(mouseX, mouseY, button, 0, false, target, new EventState());
        }

        public MouseDown(double mouseX, double mouseY, int button, int modifiers, UIElement target) {
            this(mouseX, mouseY, button, modifiers, false, target, new EventState());
        }

        public MouseDown(double mouseX, double mouseY, int button, int modifiers, boolean doubleClick, UIElement target) {
            this(mouseX, mouseY, button, modifiers, doubleClick, target, new EventState());
        }
    }

    record MouseUp(double mouseX, double mouseY, int button, int modifiers, UIElement target, EventState state) implements IUIEvent {
        public MouseUp(double mouseX, double mouseY, int button, UIElement target) {
            this(mouseX, mouseY, button, 0, target, new EventState());
        }

        public MouseUp(double mouseX, double mouseY, int button, int modifiers, UIElement target) {
            this(mouseX, mouseY, button, modifiers, target, new EventState());
        }
    }

    record MouseClick(double mouseX, double mouseY, int button, int modifiers, boolean doubleClick, UIElement target, EventState state) implements IUIEvent {
        public MouseClick(double mouseX, double mouseY, int button, UIElement target) {
            this(mouseX, mouseY, button, 0, false, target, new EventState());
        }

        public MouseClick(double mouseX, double mouseY, int button, int modifiers, UIElement target) {
            this(mouseX, mouseY, button, modifiers, false, target, new EventState());
        }

        public MouseClick(double mouseX, double mouseY, int button, int modifiers, boolean doubleClick, UIElement target) {
            this(mouseX, mouseY, button, modifiers, doubleClick, target, new EventState());
        }
    }

    record MouseScroll(double mouseX, double mouseY, double deltaX, double deltaY, int modifiers, UIElement target, EventState state) implements IUIEvent {
        public MouseScroll(double mouseX, double mouseY, double deltaX, double deltaY, UIElement target) {
            this(mouseX, mouseY, deltaX, deltaY, 0, target, new EventState());
        }

        public MouseScroll(double mouseX, double mouseY, double deltaX, double deltaY, int modifiers, UIElement target) {
            this(mouseX, mouseY, deltaX, deltaY, modifiers, target, new EventState());
        }
    }

    record MouseDrag(double mouseX, double mouseY, double dragX, double dragY, int button, int modifiers, UIElement target, EventState state) implements IUIEvent {
        public MouseDrag(double mouseX, double mouseY, double dragX, double dragY, int button, UIElement target) {
            this(mouseX, mouseY, dragX, dragY, button, 0, target, new EventState());
        }

        public MouseDrag(double mouseX, double mouseY, double dragX, double dragY, int button, int modifiers, UIElement target) {
            this(mouseX, mouseY, dragX, dragY, button, modifiers, target, new EventState());
        }
    }

    record KeyDown(int keyCode, int scanCode, int modifiers, UIElement target, EventState state) implements IUIEvent {
        public KeyDown(int keyCode, int scanCode, int modifiers, UIElement target) {
            this(keyCode, scanCode, modifiers, target, new EventState());
        }
    }

    record KeyUp(int keyCode, int scanCode, int modifiers, UIElement target, EventState state) implements IUIEvent {
        public KeyUp(int keyCode, int scanCode, int modifiers, UIElement target) {
            this(keyCode, scanCode, modifiers, target, new EventState());
        }
    }

    record CharTyped(char codePoint, int modifiers, UIElement target, EventState state) implements IUIEvent {
        public CharTyped(char codePoint, int modifiers, UIElement target) {
            this(codePoint, modifiers, target, new EventState());
        }
    }

    record FocusGained(UIElement target, EventState state) implements IUIEvent {
        public FocusGained(UIElement target) {
            this(target, new EventState());
        }

        @Override
        public int modifiers() {
            return 0;
        }
    }

    record FocusLost(FocusLostReason reason, UIElement target, EventState state) implements IUIEvent {
        public FocusLost(FocusLostReason reason, UIElement target) {
            this(reason, target, new EventState());
        }

        @Override
        public int modifiers() {
            return 0;
        }
    }
}
