package xyz.eaker.etlib.api.search;

import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.search.ETDefaultSearchProvider;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Central registry for pluggable {@link IETSearchProvider} implementations.
 *
 * <p>By default, {@link #DEFAULT_PROVIDER_ID} ({@code etlib:default}) is always available at
 * priority {@link #DEFAULT_PRIORITY}. Third-party mods (such as {@code et-pinyin}) register their
 * own provider with a higher priority (e.g. {@code 100}) to become active automatically.</p>
 *
 * <p>When a provider changes its runtime configuration (e.g. keyboard layout or fuzzy matching),
 * it should call {@link #notifyChanged()} so downstream caches can invalidate themselves.</p>
 */
public final class ETSearchRegistry {

    public static final Identifier DEFAULT_PROVIDER_ID = Identifier.fromNamespaceAndPath("etlib", "default");
    public static final int DEFAULT_PRIORITY = 0;

    private record Entry(Identifier id, int priority, long order, IETSearchProvider provider) {}

    private static final Object LOCK = new Object();
    private static final Map<Identifier, Entry> PROVIDERS = new LinkedHashMap<>();
    private static final CopyOnWriteArrayList<Runnable> CHANGE_LISTENERS = new CopyOnWriteArrayList<>();

    private static long registrationCounter = 0L;
    private static @Nullable Identifier preferredProviderId = null;

    private static volatile Identifier activeProviderId = DEFAULT_PROVIDER_ID;
    private static volatile IETSearchProvider activeProvider = ETDefaultSearchProvider.INSTANCE;

    static {
        PROVIDERS.put(DEFAULT_PROVIDER_ID, new Entry(
                DEFAULT_PROVIDER_ID, DEFAULT_PRIORITY, registrationCounter++, ETDefaultSearchProvider.INSTANCE));
    }

    private ETSearchRegistry() {}

    /**
     * Registers or replaces a search provider.
     *
     * <p>Higher {@code priority} values take precedence. If two providers share the same priority,
     * the one registered later wins.</p>
     *
     * @param id       unique provider identifier (e.g. {@code et_pinyin:pinyin})
     * @param priority selection priority; default provider uses {@code 0}
     * @param provider the provider implementation
     */
    public static void register(Identifier id, int priority, IETSearchProvider provider) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(provider, "provider");
        synchronized (LOCK) {
            PROVIDERS.put(id, new Entry(id, priority, registrationCounter++, provider));
            recomputeActiveLocked();
        }
        notifyChanged();
    }

    /**
     * Unregisters a previously registered provider.
     * The built-in {@link #DEFAULT_PROVIDER_ID} cannot be removed.
     *
     * @return {@code true} if a provider was removed
     */
    public static boolean unregister(Identifier id) {
        Objects.requireNonNull(id, "id");
        if (DEFAULT_PROVIDER_ID.equals(id)) {
            return false;
        }
        boolean removed;
        synchronized (LOCK) {
            removed = PROVIDERS.remove(id) != null;
            if (removed) {
                recomputeActiveLocked();
            }
        }
        if (removed) {
            notifyChanged();
        }
        return removed;
    }

    /**
     * Explicitly selects a preferred provider by ID, overriding priority ordering while that
     * provider is registered. Pass {@code null} to return to automatic priority selection.
     */
    public static void setPreferredProvider(@Nullable Identifier id) {
        synchronized (LOCK) {
            preferredProviderId = id;
            recomputeActiveLocked();
        }
        notifyChanged();
    }

    public static @Nullable Identifier getPreferredProvider() {
        synchronized (LOCK) {
            return preferredProviderId;
        }
    }

    /**
     * Returns the identifier of the currently active provider.
     */
    public static Identifier getActiveProviderId() {
        return activeProviderId;
    }

    /**
     * Returns the currently active {@link IETSearchProvider}. Never null.
     */
    public static IETSearchProvider getActiveProvider() {
        return activeProvider;
    }

    /**
     * Returns an unmodifiable snapshot of all registered providers keyed by ID.
     */
    public static Map<Identifier, IETSearchProvider> getRegisteredProviders() {
        synchronized (LOCK) {
            Map<Identifier, IETSearchProvider> snapshot = new LinkedHashMap<>(PROVIDERS.size());
            for (Entry entry : PROVIDERS.values()) {
                snapshot.put(entry.id(), entry.provider());
            }
            return Collections.unmodifiableMap(snapshot);
        }
    }

    /**
     * Registers a listener invoked whenever the active provider changes or a provider calls
     * {@link #notifyChanged()}.
     *
     * @return a {@link Runnable} handle that removes the listener when invoked
     */
    public static Runnable addChangeListener(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        CHANGE_LISTENERS.add(listener);
        return () -> CHANGE_LISTENERS.remove(listener);
    }

    public static void removeChangeListener(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        CHANGE_LISTENERS.remove(listener);
    }

    /**
     * Notifies all registered listeners that search behavior or configuration has changed and
     * downstream search caches should be invalidated.
     */
    public static void notifyChanged() {
        for (Runnable listener : CHANGE_LISTENERS) {
            listener.run();
        }
    }

    private static void recomputeActiveLocked() {
        if (preferredProviderId != null) {
            Entry preferred = PROVIDERS.get(preferredProviderId);
            if (preferred != null) {
                activeProviderId = preferred.id();
                activeProvider = preferred.provider();
                return;
            }
        }
        Entry best = PROVIDERS.values().stream()
                .max(Comparator.comparingInt(Entry::priority).thenComparingLong(Entry::order))
                .orElseThrow();
        activeProviderId = best.id();
        activeProvider = best.provider();
    }
}
