package xyz.eaker.etlib.ui.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Lazy, memoized derived reactive value that automatically tracks any {@link State},
 * {@link ObservableList}, or upstream {@link Computed} read inside its computation.
 */
public class Computed<T> implements Supplier<T>, Reactive.IDependency, Reactive.IObserver, AutoCloseable {

    private final Supplier<T> computer;
    private final Set<Reactive.IDependency> dependencies = new LinkedHashSet<>();
    private final List<Reactive.IObserver> observers = new CopyOnWriteArrayList<>();
    private final List<Consumer<T>> listeners = new CopyOnWriteArrayList<>();

    private T cachedValue;
    private boolean dirty = true;
    private boolean computing = false;
    private boolean disposed = false;

    public Computed(Supplier<T> computer) {
        this.computer = Objects.requireNonNull(computer, "computer must not be null");
    }

    public static <T> Computed<T> of(Supplier<T> computer) {
        return new Computed<>(computer);
    }

    @Override
    public T get() {
        if (!disposed) {
            Reactive.track(this);
        }
        if (dirty) {
            recompute();
        }
        return cachedValue;
    }

    /**
     * Reads the current computed value without registering this computed as a dependency.
     */
    public T peek() {
        if (dirty) {
            recompute();
        }
        return cachedValue;
    }

    public <R> Computed<R> map(Function<T, R> mapper) {
        Objects.requireNonNull(mapper);
        return new Computed<>(() -> mapper.apply(this.get()));
    }

    public Runnable subscribe(Consumer<T> listener) {
        Objects.requireNonNull(listener);
        listeners.add(listener);
        // Ensure upstream dependencies are attached so changes trigger listener notifications
        if (dirty) {
            recompute();
        }
        return () -> listeners.remove(listener);
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        cleanupDependencies();
        observers.clear();
        listeners.clear();
    }

    @Override
    public void close() {
        dispose();
    }

    @Override
    public void addObserver(Reactive.IObserver observer) {
        if (!disposed && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    @Override
    public void removeObserver(Reactive.IObserver observer) {
        observers.remove(observer);
    }

    @Override
    public void recordDependency(Reactive.IDependency dependency) {
        if (!disposed) {
            dependencies.add(dependency);
        }
    }

    @Override
    public void onDependencyChanged() {
        if (disposed || computing) return;
        if (dirty) return;

        T previous = cachedValue;
        dirty = true;

        // If nobody is directly observing or listening, stay lazy until next get()
        if (observers.isEmpty() && listeners.isEmpty()) {
            return;
        }

        // Recompute eagerly to suppress downstream notifications when the derived value is unchanged
        recompute();
        if (!Objects.equals(previous, cachedValue)) {
            if (!observers.isEmpty()) {
                Reactive.notifyObservers(observers);
            }
            for (Consumer<T> listener : listeners) {
                listener.accept(cachedValue);
            }
        }
    }

    private void recompute() {
        if (computing) {
            throw new IllegalStateException("Circular dependency detected in Computed");
        }
        cleanupDependencies();
        computing = true;
        Reactive.pushObserver(this);
        try {
            cachedValue = computer.get();
            dirty = false;
        } finally {
            Reactive.popObserver();
            computing = false;
        }
    }

    private void cleanupDependencies() {
        if (dependencies.isEmpty()) return;
        for (Reactive.IDependency dep : dependencies) {
            dep.removeObserver(this);
        }
        dependencies.clear();
    }
}
