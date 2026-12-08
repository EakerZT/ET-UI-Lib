package xyz.eaker.etlib.ui.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Lightweight fine-grained reactive dependency tracking runtime (Signal / Computed / Effect).
 *
 * <p>Reading any {@link State}, {@link ObservableList}, or {@link Computed} inside an active
 * {@link Effect} or {@link Computed} automatically registers a subscription. When any tracked
 * dependency changes, only affected effects/computeds re-run and dynamically re-collect their
 * dependencies (conditional branches automatically drop stale subscriptions).
 */
public final class Reactive {

    private Reactive() {}

    /**
     * Internal contract for reactive sources ({@link State}, {@link ObservableList}, {@link Computed}).
     */
    public interface IDependency {
        void addObserver(IObserver observer);
        void removeObserver(IObserver observer);
    }

    /**
     * Internal contract for reactive subscribers ({@link Effect}, {@link Computed}).
     */
    public interface IObserver {
        void onDependencyChanged();
        void recordDependency(IDependency dependency);
    }

    /**
     * Sentinel observer pushed by {@link #untracked(Supplier)} to suspend dependency collection.
     */
    private static final IObserver UNTRACKED_SENTINEL = new IObserver() {
        @Override
        public void onDependencyChanged() {}

        @Override
        public void recordDependency(IDependency dependency) {}
    };

    private static final ThreadLocal<Deque<IObserver>> TRACKING_STACK = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Integer> BATCH_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Set<IObserver>> PENDING_OBSERVERS = ThreadLocal.withInitial(LinkedHashSet::new);

    /**
     * Called by reactive sources inside their getter methods.
     */
    public static void track(IDependency dependency) {
        Deque<IObserver> stack = TRACKING_STACK.get();
        if (stack.isEmpty()) return;
        IObserver current = stack.peek();
        if (current == null || current == UNTRACKED_SENTINEL) return;
        dependency.addObserver(current);
        current.recordDependency(dependency);
    }

    /**
     * Notifies a snapshot of observers, deferring and deduplicating execution if inside {@link #batch(Runnable)}.
     */
    public static void notifyObservers(Iterable<IObserver> observers) {
        if (BATCH_DEPTH.get() > 0) {
            Set<IObserver> pending = PENDING_OBSERVERS.get();
            for (IObserver obs : observers) {
                pending.add(obs);
            }
            return;
        }
        List<IObserver> snapshot = new ArrayList<>();
        for (IObserver obs : observers) {
            snapshot.add(obs);
        }
        for (IObserver obs : snapshot) {
            obs.onDependencyChanged();
        }
    }

    /**
     * Runs {@code action} while deferring all reactive effect notifications until the outermost
     * batch completes, deduplicating observers that depend on multiple mutated states.
     */
    public static void batch(Runnable action) {
        int depth = BATCH_DEPTH.get();
        BATCH_DEPTH.set(depth + 1);
        try {
            action.run();
        } finally {
            int nextDepth = depth;
            BATCH_DEPTH.set(nextDepth);
            if (nextDepth == 0) {
                flushPending();
            }
        }
    }

    private static void flushPending() {
        Set<IObserver> pending = PENDING_OBSERVERS.get();
        int guard = 0;
        while (!pending.isEmpty()) {
            if (++guard > 100) {
                pending.clear();
                throw new IllegalStateException("Detected infinite reactive update cycle inside batch()");
            }
            List<IObserver> wave = new ArrayList<>(pending);
            pending.clear();
            for (IObserver obs : wave) {
                obs.onDependencyChanged();
            }
        }
    }

    /**
     * Executes {@code supplier} without tracking any reactive reads into the enclosing observer.
     */
    public static <T> T untracked(Supplier<T> supplier) {
        Deque<IObserver> stack = TRACKING_STACK.get();
        stack.push(UNTRACKED_SENTINEL);
        try {
            return supplier.get();
        } finally {
            stack.pop();
        }
    }

    /**
     * Executes {@code runnable} without tracking any reactive reads into the enclosing observer.
     */
    public static void untracked(Runnable runnable) {
        Deque<IObserver> stack = TRACKING_STACK.get();
        stack.push(UNTRACKED_SENTINEL);
        try {
            runnable.run();
        } finally {
            stack.pop();
        }
    }

    /**
     * Creates and immediately executes a reactive {@link Effect} that automatically tracks
     * every {@link State}, {@link ObservableList}, and {@link Computed} read during execution.
     */
    public static Effect effect(Runnable body) {
        return new Effect(body);
    }

    /**
     * Creates a lazy, cached {@link Computed} value derived from reactive dependencies.
     */
    public static <T> Computed<T> computed(Supplier<T> computer) {
        return new Computed<>(computer);
    }

    static void pushObserver(IObserver observer) {
        TRACKING_STACK.get().push(observer);
    }

    static void popObserver() {
        TRACKING_STACK.get().pop();
    }

    /**
     * Managed reactive side-effect handle. Call {@link #dispose()} (or {@link #run()} as a
     * disposable Runnable) to unsubscribe from all tracked dependencies.
     */
    public static final class Effect implements IObserver, AutoCloseable {

        private final Runnable body;
        private final Set<IDependency> dependencies = new LinkedHashSet<>();
        private boolean disposed = false;
        private boolean running = false;

        Effect(Runnable body) {
            this.body = Objects.requireNonNull(body, "effect body must not be null");
            execute();
        }

        public boolean isDisposed() {
            return disposed;
        }

        public void dispose() {
            if (disposed) return;
            disposed = true;
            cleanupDependencies();
        }

        @Override
        public void close() {
            dispose();
        }

        @Override
        public void onDependencyChanged() {
            if (!disposed && !running) {
                execute();
            }
        }

        @Override
        public void recordDependency(IDependency dependency) {
            if (!disposed) {
                dependencies.add(dependency);
            }
        }

        private void execute() {
            if (disposed || running) return;
            cleanupDependencies();
            running = true;
            pushObserver(this);
            try {
                body.run();
            } finally {
                popObserver();
                running = false;
            }
        }

        private void cleanupDependencies() {
            if (dependencies.isEmpty()) return;
            for (IDependency dep : dependencies) {
                dep.removeObserver(this);
            }
            dependencies.clear();
        }
    }
}
