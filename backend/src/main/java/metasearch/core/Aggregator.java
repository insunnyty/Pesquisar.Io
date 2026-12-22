package metasearch.core;

import metasearch.engine.SearchEngine;
import metasearch.model.SearchResponse;
import metasearch.model.SearchResult;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class Aggregator implements AutoCloseable {
    private static final double RRF_K = 60.0;
    private static final long ENGINE_TIMEOUT_SECONDS = 15;
    private static final System.Logger LOGGER = System.getLogger(Aggregator.class.getName());
    private final List<SearchEngine> engines;
    private final SimpleCache cache;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public Aggregator(List<SearchEngine> engines, SimpleCache cache) {
        if (engines == null || engines.isEmpty() || cache == null) {
            throw new IllegalArgumentException("Engines e cache são obrigatórios.");
        }
        this.engines = List.copyOf(engines);
        this.cache = cache;
    }

    public SearchResponse search(String query) throws IOException {
        String trimmedQuery = query == null ? "" : query.strip();
        if (trimmedQuery.isEmpty()) {
            throw new IllegalArgumentException("Digite algo para pesquisar.");
        }

        Optional<SearchResponse> cached = cache.get(trimmedQuery);
        if (cached.isPresent()) {
            SearchResponse response = cached.get();
            return new SearchResponse(trimmedQuery, response.results(), response.instantAnswer());
        }

        List<CompletableFuture<EngineBatch>> futures = engines.stream()
            .map(engine -> searchWithTimeout(engine, trimmedQuery))
            .toList();
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();

        List<EngineBatch> batches = futures.stream().map(CompletableFuture::join).toList();
        boolean atLeastOneEngineSucceeded = batches.stream().anyMatch(EngineBatch::successful);
        if (!atLeastOneEngineSucceeded) {
            throw new IOException("Todos os provedores de busca estão indisponíveis.");
        }

        SearchResponse response = fuseResults(trimmedQuery, batches);
        cache.put(trimmedQuery, response);
        return response;
    }

    private CompletableFuture<EngineBatch> searchWithTimeout(SearchEngine engine, String query) {
        // Isolate each provider so one timeout only degrades that provider's contribution.
        return CompletableFuture.supplyAsync(() -> {
            try {
                List<SearchResult> results = engine.search(query);
                if (results == null) {
                    throw new IllegalStateException("Engine retornou uma lista nula.");
                }
                return new EngineBatch(List.copyOf(results), true);
            } catch (IOException | InterruptedException error) {
                if (error instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new CompletionException(error);
            }
        }, executor)
            .orTimeout(ENGINE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .handle((batch, error) -> {
                if (error == null) {
                    return batch;
                }
                LOGGER.log(
                    System.Logger.Level.WARNING,
                    engine.name() + " indisponível ou excedeu o tempo limite."
                );
                return new EngineBatch(List.of(), false);
            });
    }

    private static SearchResponse fuseResults(String query, List<EngineBatch> batches) {
        Map<String, RankedResult> fusedByUrl = new LinkedHashMap<>();
        SearchResult firstWikipediaResult = null;

        // RRF gives each provider's position comparable weight without relying on vendor scores.
        for (EngineBatch batch : batches) {
            for (int index = 0; index < batch.results().size(); index++) {
                SearchResult result = batch.results().get(index);
                String normalizedUrl = normalizeUrl(result.url());
                if (normalizedUrl == null) {
                    continue;
                }

                int rank = result.rank() > 0 ? result.rank() : index + 1;
                double rrfScore = 1.0 / (RRF_K + rank);
                RankedResult existing = fusedByUrl.get(normalizedUrl);
                if (existing == null) {
                    fusedByUrl.put(normalizedUrl, new RankedResult(result, rrfScore));
                } else {
                    existing.addScore(rrfScore);
                }

                if (result.source().equals("wikipedia")
                    && (firstWikipediaResult == null || result.rank() < firstWikipediaResult.rank())) {
                    firstWikipediaResult = result;
                }
            }
        }

        List<RankedResult> rankedResults = new ArrayList<>(fusedByUrl.values());
        rankedResults.sort(
            Comparator.comparingDouble(RankedResult::score).reversed()
                .thenComparing(result -> result.result().title(), String.CASE_INSENSITIVE_ORDER)
        );

        List<SearchResult> webResults = new ArrayList<>();
        SearchResult instantAnswer = null;
        int webRank = 1;
        for (RankedResult ranked : rankedResults) {
            SearchResult result = ranked.result();
            SearchResult withScore = result.withRankAndScore(webRank, ranked.score());
            if (result.source().equals("wikipedia")) {
                if (firstWikipediaResult != null
                    && normalizeUrl(result.url()).equals(normalizeUrl(firstWikipediaResult.url()))) {
                    instantAnswer = result.withRankAndScore(1, ranked.score());
                }
            } else {
                webResults.add(withScore);
                webRank++;
            }
        }

        if (firstWikipediaResult != null && instantAnswer == null) {
            String normalizedUrl = normalizeUrl(firstWikipediaResult.url());
            RankedResult ranked = normalizedUrl == null ? null : fusedByUrl.get(normalizedUrl);
            instantAnswer = firstWikipediaResult.withRankAndScore(
                1,
                ranked == null ? 1.0 / (RRF_K + firstWikipediaResult.rank()) : ranked.score()
            );
        }
        return new SearchResponse(query, webResults, instantAnswer);
    }

    private static String normalizeUrl(String value) {
        try {
            URI uri = new URI(value).normalize();
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || uri.getRawUserInfo() != null
                || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                return null;
            }

            scheme = scheme.toLowerCase(java.util.Locale.ROOT);
            host = host.toLowerCase(java.util.Locale.ROOT);
            if (host.startsWith("www.")) {
                host = host.substring(4);
            }
            int port = uri.getPort();
            if ((scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443)) {
                port = -1;
            }

            String path = uri.getRawPath();
            if (path == null || path.isEmpty()) {
                path = "/";
            }
            while (path.length() > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }

            // Fragments do not identify separate search results.
            return scheme + "://" + host + (port < 0 ? "" : ":" + port)
                + path + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        } catch (URISyntaxException error) {
            return null;
        }
    }

    @Override
    public void close() {
        executor.close();
    }

    private record EngineBatch(List<SearchResult> results, boolean successful) {
    }

    private static final class RankedResult {
        private final SearchResult result;
        private double score;

        private RankedResult(SearchResult result, double score) {
            this.result = result;
            this.score = score;
        }

        private SearchResult result() {
            return result;
        }

        private double score() {
            return score;
        }

        private void addScore(double additionalScore) {
            score += additionalScore;
        }
    }
}
