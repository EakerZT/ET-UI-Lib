package xyz.eaker.etlib.ui.core;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Lightweight reactive state holder that supports both explicit {@link #subscribe(Consumer)}
 * listeners and automatic fine-grained dependency collection via {@link Reactive}.
 */
public class State<T> implements Supplier<T>, Reactive.IDependency {

    private T value;
    private final List<Consumer<T>> listeners = new CopyOnWriteArrayList<>();
    private final List<Reactive.IObserver> observers = new CopyOnWriteArrayList<>();

    public State(T initialValue) {
        this.value = initialValue;
    }

    public static <T> State<T> of(T initialValue) {
        return new State<>(initialValue);
    }

    @Override
    public T get() {
        Reactive.track(this);
        return value;
    }

    /**
     * Reads the current value without registering a dependency in the active {@link Reactive} scope.
     */
    public T peek() {
        return value;
    }

    public void set(T newValue) {
        if (Objects.equals(this.value, newValue)) {
            return;
        }
        this.value = newValue;
        if (!observers.isEmpty()) {
            Reactive.notifyObservers(observers);
        }
        for (Consumer<T> listener : listeners) {
            listener.accept(newValue);
        }
    }

    public void update(UnaryOperator<T> updater) {
        set(updater.apply(this.value));
    }

    public <R> Computed<R> map(Function<T, R> mapper) {
        Objects.requireNonNull(mapper);
        return Computed.of(() -> mapper.apply(this.get()));
    }

    public Runnable subscribe(Consumer<T> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    @Override
    public void addObserver(Reactive.IObserver observer) {
        if (!observers.contains(observer)) {
            observers.add(observer);
        }
    }

    @Override
    public void removeObserver(Reactive.IObserver observer) {
        observers.remove(observer);
    }
}
