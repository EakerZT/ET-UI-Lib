package xyz.eaker.etlib.mixin;

import net.minecraft.client.searchtree.SearchTree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.eaker.etlib.api.search.ETSearch;
import xyz.eaker.etlib.api.search.IETSearchStorage;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Routes vanilla {@link SearchTree#plainText} (Creative Inventory search, Recipe Book search, etc.)
 * through {@link ETSearch} so registered search providers automatically power vanilla search trees.
 */
@Mixin(SearchTree.class)
public interface SearchTreeMixin {

    @Inject(method = "plainText", at = @At("HEAD"), cancellable = true)
    private static <T> void etlib$plainText(
            List<T> elements,
            Function<T, Stream<String>> idGetter,
            CallbackInfoReturnable<SearchTree<T>> cir
    ) {
        if (elements.isEmpty()) {
            return;
        }
        IETSearchStorageBuilder<T> builder = ETSearch.createStorageBuilder("vanilla:search_tree");
        for (T element : elements) {
            idGetter.apply(element).forEach(key -> {
                if (key != null && !key.isEmpty()) {
                    builder.put(key.toLowerCase(Locale.ROOT), element);
                }
            });
        }
        IETSearchStorage<T> storage = builder.build();
        cir.setReturnValue(query -> {
            if (query == null || query.isEmpty()) {
                Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
                List<T> all = new ArrayList<>();
                storage.getAllElements(batch -> {
                    for (T item : batch) {
                        if (seen.add(item)) {
                            all.add(item);
                        }
                    }
                });
                return all;
            }
            String normalized = query.toLowerCase(Locale.ROOT);
            Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            List<T> results = new ArrayList<>();
            storage.getSearchResults(normalized, batch -> {
                for (T item : batch) {
                    if (seen.add(item)) {
                        results.add(item);
                    }
                }
            });
            return results;
        });
    }
}
