package metasearch.core;

import metasearch.model.SearchResponse;
import metasearch.model.SearchResult;

import java.text.Normalizer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class SimpleCache {
    private static final long TTL_NANOS = 10L * 60 * 1_000_000_000;
    private static final int CLEANUP_INTERVAL = 64;
    private final ConcurrentHashMap<String, CacheEntry> entries = new ConcurrentHashMap<>();
    private final AtomicInteger writes = new AtomicInteger();

    public Optional<SearchResponse> get(String query) {
        String key = normalizeQuery(query);
        CacheEntry entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (System.nanoTime() - entry.createdAtNanos() >= TTL_NANOS) {
            entries.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(new SearchResponse(
            query,
            entry.results(),
            entry.instantAnswer()
        ));
    }

    public void put(String query, SearchResponse response) {
        String key = normalizeQuery(query);
        entries.put(key, new CacheEntry(
            response.results(),
            response.instantAnswer(),
            System.nanoTime()
        ));
        if (writes.incrementAndGet() % CLEANUP_INTERVAL == 0) {
            removeExpiredEntries();
        }
    }

    private void removeExpiredEntries() {
        long now = System.nanoTime();
        for (Map.Entry<String, CacheEntry> entry : entries.entrySet()) {
            if (now - entry.getValue().createdAtNanos() >= TTL_NANOS) {
                entries.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    private static String normalizeQuery(String query) {
        // Keep only the normalized key and result data; the original query is not retained in the entry.
        String normalized = Normalizer.normalize(query, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .toLowerCase(java.util.Locale.ROOT)
            .strip()
            .replaceAll("\\s+", " ");
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("A consulta do cache não pode ser vazia.");
        }
        return normalized;
    }

    private record CacheEntry(
        List<SearchResult> results,
        SearchResult instantAnswer,
        long createdAtNanos
    ) {
    }
}
