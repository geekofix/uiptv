package com.uiptv.service;

import com.uiptv.db.CategoryDb;
import com.uiptv.db.ChannelDb;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Finds the account ids whose cached content (category titles, live channel names)
 * contains a search term. Results are cached in memory because the underlying
 * channel query scans the channel table once per term.
 */
public final class ContentSearchService {
    private static final int MAX_CACHE_ENTRIES = 64;
    private static final Map<String, Set<String>> CACHE = new ConcurrentHashMap<>();

    private ContentSearchService() {
    }

    public static Set<String> findAccountIdsWithCategory(String term) {
        String normalized = normalize(term);
        if (normalized.isEmpty()) {
            return Set.of();
        }
        return cached("category\u0000" + normalized, () ->
                CategoryDb.get().findAccountIdsWithCategoryTitle(normalized));
    }

    public static Set<String> findAccountIdsWithChannel(String term) {
        String normalized = normalize(term);
        if (normalized.isEmpty()) {
            return Set.of();
        }
        return cached("channel\u0000" + normalized, () ->
                ChannelDb.get().findAccountIdsWithChannelName(normalized));
    }

    private static Set<String> cached(String key, java.util.function.Supplier<Set<String>> query) {
        if (CACHE.size() >= MAX_CACHE_ENTRIES) {
            CACHE.clear();
        }
        return CACHE.computeIfAbsent(key, _ -> Set.copyOf(query.get()));
    }

    private static String normalize(String term) {
        return term == null ? "" : term.trim().toLowerCase();
    }
}
