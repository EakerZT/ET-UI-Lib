package xyz.eaker.etlib.search;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.api.search.ETSearch;
import xyz.eaker.etlib.api.search.ETSearchRegistry;
import xyz.eaker.etlib.api.search.IETSearchProvider;
import xyz.eaker.etlib.api.search.IETSearchStorage;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilder;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilderFactory;
import xyz.eaker.etlib.api.search.IETSearchStorageFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ETSearchTest {

    private static final Identifier TEST_PROVIDER_A = Identifier.fromNamespaceAndPath("test", "provider_a");
    private static final Identifier TEST_PROVIDER_B = Identifier.fromNamespaceAndPath("test", "provider_b");

    @AfterEach
    void tearDown() {
        ETSearchRegistry.setPreferredProvider(null);
        ETSearchRegistry.unregister(TEST_PROVIDER_A);
        ETSearchRegistry.unregister(TEST_PROVIDER_B);
    }

    @Test
    void defaultBakedSubstringStorageMatchesShortLongAndRuntimeEntries() {
        IETSearchStorageBuilder<String> builder = ETSearch.createStorageBuilder("unprefixed");
        String diamondSword = "diamond_sword";
        String ironPickaxe = "iron_pickaxe";
        String redstoneDust = "红石粉";
        builder.put("diamond sword", diamondSword);
        builder.put("blue sword", diamondSword); // duplicate value identity under another key
        builder.put("iron pickaxe", ironPickaxe);
        builder.put("红石粉", redstoneDust);

        IETSearchStorage<String> storage = builder.build();

        // 1-, 2-, 3-, and >3-character queries
        assertEquals(Set.of(diamondSword, ironPickaxe), collect(storage, "o"));
        assertEquals(Set.of(diamondSword), collect(storage, "sw"));
        assertEquals(Set.of(diamondSword), collect(storage, "swo"));
        assertEquals(Set.of(diamondSword), collect(storage, "diamond"));
        assertEquals(Set.of(ironPickaxe), collect(storage, "pickaxe"));
        assertEquals(Set.of(redstoneDust), collect(storage, "红石"));
        assertTrue(collect(storage, "").isEmpty());
        assertTrue(collect(storage, "netherite").isEmpty());

        // Deduplicated when same value matches multiple keys
        List<String> rawSwordResults = new ArrayList<>();
        storage.getSearchResults("sword", rawSwordResults::addAll);
        assertEquals(1, rawSwordResults.size());
        assertEquals(diamondSword, rawSwordResults.getFirst());

        // Runtime addition after build()
        String emerald = "emerald";
        storage.put("shiny emerald", emerald);
        assertEquals(Set.of(emerald), collect(storage, "emera"));
        assertEquals(Set.of(diamondSword, ironPickaxe, redstoneDust, emerald), collectAll(storage));
        assertTrue(storage.statistics().contains("unprefixed"));
        assertTrue(storage.statistics().contains("runtimeEntries=1"));
    }

    @Test
    void registryPriorityPreferenceAndChangeListenersWork() {
        assertEquals(ETSearchRegistry.DEFAULT_PROVIDER_ID, ETSearchRegistry.getActiveProviderId());
        assertFalse(ETSearchRegistry.unregister(ETSearchRegistry.DEFAULT_PROVIDER_ID));

        AtomicInteger changes = new AtomicInteger();
        Runnable unsubscribe = ETSearchRegistry.addChangeListener(changes::incrementAndGet);

        IETSearchProvider providerA = new StubProvider("A");
        IETSearchProvider providerB = new StubProvider("B");

        ETSearchRegistry.register(TEST_PROVIDER_A, 100, providerA);
        assertEquals(TEST_PROVIDER_A, ETSearchRegistry.getActiveProviderId());
        assertTrue(ETSearch.contains("anything", "A"));
        assertFalse(ETSearch.contains("anything", "B"));
        assertEquals(1, changes.get());

        // Higher priority overrides
        ETSearchRegistry.register(TEST_PROVIDER_B, 200, providerB);
        assertEquals(TEST_PROVIDER_B, ETSearchRegistry.getActiveProviderId());
        assertTrue(ETSearch.contains("anything", "B"));
        assertEquals(2, changes.get());

        // Explicit preferred provider overrides priority
        ETSearchRegistry.setPreferredProvider(TEST_PROVIDER_A);
        assertEquals(TEST_PROVIDER_A, ETSearchRegistry.getActiveProviderId());
        assertTrue(ETSearch.contains("anything", "A"));
        assertEquals(3, changes.get());

        // Manual config change notification
        ETSearchRegistry.notifyChanged();
        assertEquals(4, changes.get());

        // Clearing preference returns to highest priority (B)
        ETSearchRegistry.setPreferredProvider(null);
        assertEquals(TEST_PROVIDER_B, ETSearchRegistry.getActiveProviderId());

        // Unsubscribe stops notifications
        unsubscribe.run();
        ETSearchRegistry.unregister(TEST_PROVIDER_B);
        assertEquals(TEST_PROVIDER_A, ETSearchRegistry.getActiveProviderId());
        assertEquals(5, changes.get());
    }

    @Test
    void storageFactoryAdapterAndDelegatingFactoryForwardLogicalId() {
        AtomicReference<String> capturedId = new AtomicReference<>();
        IETSearchStorageFactory liveFactory = new IETSearchStorageFactory() {
            @Override
            public <T> IETSearchStorage<T> createSearchStorage() {
                return createSearchStorage("anonymous");
            }

            @Override
            public <T> IETSearchStorage<T> createSearchStorage(String id) {
                capturedId.set(id);
                return new IETSearchStorage<>() {
                    private final List<T> values = new ArrayList<>();

                    @Override
                    public void getSearchResults(String token, Consumer<Collection<T>> resultsConsumer) {
                        resultsConsumer.accept(values);
                    }

                    @Override
                    public void getAllElements(Consumer<Collection<T>> resultsConsumer) {
                        resultsConsumer.accept(values);
                    }

                    @Override
                    public void put(String key, T value) {
                        values.add(value);
                    }
                };
            }
        };

        IETSearchProvider customProvider = new IETSearchProvider() {
            @Override
            public boolean contains(String target, String query) {
                return true;
            }

            @Override
            public IETSearchStorageBuilderFactory storageBuilderFactory() {
                return liveFactory.asBuilderFactory();
            }
        };

        IETSearchStorageBuilderFactory delegating = ETSearch.storageBuilderFactory();
        ETSearchRegistry.register(TEST_PROVIDER_A, 50, customProvider);

        IETSearchStorageBuilder<String> builder = delegating.create("tooltips");
        builder.put("k", "v");
        IETSearchStorage<String> storage = builder.build();

        assertEquals("tooltips", capturedId.get());
        assertNotNull(storage);
        assertEquals(Set.of("v"), collect(storage, "anything"));
    }

    private static <T> Set<T> collect(IETSearchStorage<T> storage, String token) {
        Set<T> out = Collections.newSetFromMap(new IdentityHashMap<>());
        storage.getSearchResults(token, out::addAll);
        return out;
    }

    private static <T> Set<T> collectAll(IETSearchStorage<T> storage) {
        Set<T> out = Collections.newSetFromMap(new IdentityHashMap<>());
        storage.getAllElements(out::addAll);
        return out;
    }

    private record StubProvider(String magicToken) implements IETSearchProvider {
        @Override
        public boolean contains(String target, String query) {
            return magicToken.equals(query);
        }

        @Override
        public IETSearchStorageBuilderFactory storageBuilderFactory() {
            return ETDefaultSearchProvider.INSTANCE.storageBuilderFactory();
        }
    }
}
