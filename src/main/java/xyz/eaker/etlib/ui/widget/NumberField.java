package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.sync.SyncValue;

import java.util.Objects;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * {@link TextField} specialized for {@code int}/{@code long} numeric values (optionally bound
 * directly to a {@link SyncValue}).
 *
 * <p>Preserves user draft text while focused so periodic server syncs do not overwrite in-progress
 * edits, validates/clamps to {@code [min, max]} on Enter or normal blur, restores the authoritative
 * value on Escape or invalid input, and supports Up/Down/wheel stepping.
 */
public class NumberField extends TextField {

    private static final int KEY_DOWN = 264;
    private static final int KEY_UP = 265;

    private final LongSupplier valueGetter;
    private final LongConsumer valueCommitter;
    private long minValue;
    private long maxValue;
    private long step = 1L;
    private boolean wheelStep = true;
    private int invalidBorderColor = 0xFFFF5555;

    public NumberField(LongSupplier valueGetter, LongConsumer valueCommitter, long minValue, long maxValue) {
        super(State.of(Long.toString(Objects.requireNonNull(valueGetter, "valueGetter").getAsLong())));
        this.valueGetter = valueGetter;
        this.valueCommitter = Objects.requireNonNull(valueCommitter, "valueCommitter");
        this.minValue = Math.min(minValue, maxValue);
        this.maxValue = Math.max(minValue, maxValue);

        clearOnRightClick(false);
        maxLength(24);
        validator(this::isEditableDraft);
        borderColor(() -> isCurrentDraftValidValue() ? null : invalidBorderColor);
        submitOnBlur(true);
        onSubmit(this::commitDraft);
        onBlur(text -> {
            if (!isParsedInRange(text)) {
                syncFromSource();
            }
        });
        onCancel(this::syncFromSource);
    }

    public static NumberField ofInt(SyncValue<Integer> syncValue) {
        Objects.requireNonNull(syncValue, "syncValue");
        NumberField field = new NumberField(
                () -> {
                    Integer v = syncValue.get();
                    return v != null ? v.longValue() : 0L;
                },
                v -> syncValue.requestChange((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v))),
                Integer.MIN_VALUE,
                Integer.MAX_VALUE
        );
        field.bindSyncState(syncValue.state());
        return field;
    }

    public static NumberField ofInt(IntSupplier getter, IntConsumer committer) {
        Objects.requireNonNull(getter, "getter");
        Objects.requireNonNull(committer, "committer");
        return new NumberField(
                getter::getAsInt,
                v -> committer.accept((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v))),
                Integer.MIN_VALUE,
                Integer.MAX_VALUE
        );
    }

    public static NumberField ofLong(SyncValue<Long> syncValue) {
        Objects.requireNonNull(syncValue, "syncValue");
        NumberField field = new NumberField(
                () -> {
                    Long v = syncValue.get();
                    return v != null ? v : 0L;
                },
                syncValue::requestChange,
                Long.MIN_VALUE,
                Long.MAX_VALUE
        );
        field.bindSyncState(syncValue.state());
        return field;
    }

    public static NumberField ofLong(LongSupplier getter, LongConsumer committer) {
        return new NumberField(getter, committer, Long.MIN_VALUE, Long.MAX_VALUE);
    }

    public NumberField range(long min, long max) {
        this.minValue = Math.min(min, max);
        this.maxValue = Math.max(min, max);
        return this;
    }

    public NumberField step(long step) {
        this.step = Math.max(1L, step);
        return this;
    }

    public NumberField wheelStep(boolean enabled) {
        this.wheelStep = enabled;
        return this;
    }

    public NumberField invalidBorderColor(int argb) {
        this.invalidBorderColor = argb;
        return this;
    }

    public long minValue() {
        return minValue;
    }

    public long maxValue() {
        return maxValue;
    }

    public long step() {
        return step;
    }

    /**
     * Pulls the latest external value into the text buffer (skipped while focused unless called explicitly).
     */
    public void syncFromSource() {
        textState().set(Long.toString(clamp(valueGetter.getAsLong())));
    }

    private void bindSyncState(State<?> sourceState) {
        bindLifecycle(() -> sourceState.subscribe(ignored -> {
            if (!isFocused()) {
                syncFromSource();
            }
        }));
    }

    private boolean isFocused() {
        return root != null && root.focusedElement() == this;
    }

    private boolean isEditableDraft(String s) {
        if (s == null || s.isEmpty()) {
            return true;
        }
        if (minValue < 0) {
            return s.matches("-?\\d*");
        }
        return s.matches("\\d*");
    }

    private boolean isParsedInRange(String s) {
        Long parsed = tryParse(s);
        return parsed != null && parsed >= minValue && parsed <= maxValue;
    }

    private boolean isCurrentDraftValidValue() {
        return isParsedInRange(textState().peek());
    }

    private static Long tryParse(String s) {
        if (s == null || s.isEmpty() || "-".equals(s)) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private long clamp(long value) {
        return Math.max(minValue, Math.min(maxValue, value));
    }

    private void commitDraft(String raw) {
        Long parsed = tryParse(raw);
        if (parsed == null) {
            syncFromSource();
            return;
        }
        long clamped = clamp(parsed);
        textState().set(Long.toString(clamped));
        valueCommitter.accept(clamped);
    }

    private void adjustByStep(int direction, boolean shiftDown) {
        long delta = step * (shiftDown ? 10L : 1L) * direction;
        Long current = tryParse(textState().peek());
        long base = current != null ? current : valueGetter.getAsLong();
        long next;
        try {
            next = clamp(Math.addExact(base, delta));
        } catch (ArithmeticException overflow) {
            next = delta > 0 ? maxValue : minValue;
        }
        textState().set(Long.toString(next));
        valueCommitter.accept(next);
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (isEffectivelyEnabled()) {
            if (event instanceof IUIEvent.KeyDown key && (key.keyCode() == KEY_UP || key.keyCode() == KEY_DOWN)) {
                adjustByStep(key.keyCode() == KEY_UP ? 1 : -1, key.isShiftDown());
                key.consume();
                return;
            }
            if (event instanceof IUIEvent.MouseScroll scroll && wheelStep) {
                int dir = scroll.deltaY() > 0 ? 1 : (scroll.deltaY() < 0 ? -1 : 0);
                if (dir != 0) {
                    adjustByStep(dir, scroll.isShiftDown());
                    scroll.consume();
                    return;
                }
            }
        }
        super.onEvent(event);
    }
}
