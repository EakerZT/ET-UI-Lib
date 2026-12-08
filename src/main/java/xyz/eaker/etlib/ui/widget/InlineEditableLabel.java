package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.layout.Row;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Displays a text label by default (hovering hints "点击修改"); clicking switches inline to
 * an editable {@link TextField} with confirm (✓) and cancel (×) buttons.
 * Pressing Enter or clicking confirm commits the new value and returns to label view;
 * pressing ESC or clicking cancel restores the original text.
 */
public class InlineEditableLabel extends Row {

    private final State<String> committedText;
    private final State<String> draftText;
    private final State<Boolean> editing = State.of(false);
    private final Label displayLabel;
    private final TextField inputField;
    private final Button confirmButton;
    private final Button cancelButton;
    private Consumer<String> onCommit;

    public InlineEditableLabel(State<String> textState) {
        this.committedText = textState;
        this.draftText = State.of(textState.peek() != null ? textState.peek() : "");
        alignCross(Align.CENTER);
        gap(2);

        this.displayLabel = new Label(() -> {
            String t = committedText.get();
            return (t == null || t.isEmpty()) ? "<未命名>" : t;
        });
        this.displayLabel.hitTestable(true)
                .cursor(xyz.eaker.etlib.ui.core.UICursor.POINTER)
                .tooltip("点击修改")
                .visibleWhen(() -> !Boolean.TRUE.equals(editing.get()))
                .onClick(e -> {
                    if (isEffectivelyEnabled()) {
                        beginEdit();
                        e.consume();
                    }
                });

        this.inputField = new TextField(draftText)
                .onSubmit(val -> commitEdit())
                .onCancel(this::cancelEdit);
        this.inputField.width(80)
                .visibleWhen(editing::get);

        this.confirmButton = new Button("✓");
        this.confirmButton.size(16, 16)
                .tooltip("确认")
                .visibleWhen(editing::get)
                .onClick(e -> commitEdit());

        this.cancelButton = new Button("×");
        this.cancelButton.size(16, 16)
                .tooltip("取消")
                .visibleWhen(editing::get)
                .onClick(e -> cancelEdit());

        addChildren(displayLabel, inputField, confirmButton, cancelButton);
    }

    public InlineEditableLabel inputWidth(int width) {
        this.inputField.width(width);
        return this;
    }

    public InlineEditableLabel maxLength(int maxLength) {
        this.inputField.maxLength(maxLength);
        return this;
    }

    public InlineEditableLabel validator(Predicate<String> validator) {
        this.inputField.validator(validator);
        return this;
    }

    public InlineEditableLabel onCommit(Consumer<String> onCommit) {
        this.onCommit = onCommit;
        return this;
    }

    public boolean isEditing() {
        return Boolean.TRUE.equals(editing.get());
    }

    public void beginEdit() {
        String current = committedText.peek();
        draftText.set(current != null ? current : "");
        editing.set(true);
        if (root != null) {
            root.setFocused(inputField);
        }
    }

    public void commitEdit() {
        if (!isEditing()) return;
        String next = draftText.peek() != null ? draftText.peek() : "";
        editing.set(false);
        committedText.set(next);
        if (root != null && root.focusedElement() == inputField) {
            root.setFocused(null);
        }
        if (onCommit != null) {
            onCommit.accept(next);
        }
    }

    public void cancelEdit() {
        if (!isEditing()) return;
        editing.set(false);
        draftText.set(committedText.peek() != null ? committedText.peek() : "");
        if (root != null && root.focusedElement() == inputField) {
            root.setFocused(null);
        }
    }

    public Label displayLabel() { return displayLabel; }
    public TextField inputField() { return inputField; }
    public Button confirmButton() { return confirmButton; }
    public Button cancelButton() { return cancelButton; }

    @Override
    public void onEvent(IUIEvent event) {
        super.onEvent(event);
    }
}
