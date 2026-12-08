package xyz.eaker.etlib.ui.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Reactive list backing dynamic tabs, lists, and toolbars.
 * Reading via {@link #view()}, {@link #size()}, {@link #isEmpty()}, or {@link #get(int)}
 * automatically participates in {@link Reactive} dependency collection.
 */
public class ObservableList<T> implements Reactive.IDependency {

    private final List<T> items = new ArrayList<>();
    private final List<Consumer<List<T>>> listeners = new CopyOnWriteArrayList<>();
    private final List<Reactive.IObserver> observers = new CopyOnWriteArrayList<>();

    public ObservableList() {}

    public ObservableList(List<T> initial) {
        this.items.addAll(initial);
    }

    public static <T> ObservableList<T> of(List<T> initial) {
        return new ObservableList<>(initial);
    }

    public List<T> view() {
        Reactive.track(this);
        return Collections.unmodifiableList(items);
    }

    public int size() {
        Reactive.track(this);
        return items.size();
    }

    public boolean isEmpty() {
        Reactive.track(this);
        return items.isEmpty();
    }

    public T get(int index) {
        Reactive.track(this);
        return items.get(index);
    }

    public void add(T item) {
        items.add(item);
        notifyListeners();
    }

    public void add(int index, T item) {
        items.add(index, item);
        notifyListeners();
    }

    public boolean remove(T item) {
        boolean removed = items.remove(item);
        if (removed) notifyListeners();
        return removed;
    }

    public boolean removeIf(Predicate<T> predicate) {
        boolean removed = items.removeIf(predicate);
        if (removed) notifyListeners();
        return removed;
    }

    public void setAll(List<T> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyListeners();
    }

    public Runnable subscribe(Consumer<List<T>> listener) {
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

    private void notifyListeners() {
        if (!observers.isEmpty()) {
            Reactive.notifyObservers(observers);
        }
        List<T> snapshot = Collections.unmodifiableList(items);
        for (Consumer<List<T>> listener : listeners) {
            listener.accept(snapshot);
        }
    }
}
