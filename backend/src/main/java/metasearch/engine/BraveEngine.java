package metasearch.engine;

import metasearch.model.SearchResult;
import metasearch.util.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class BraveEngine implements SearchEngine {
    private static final String ENDPOINT = "https://api.search.brave.com/res/v1/web/search";
    private static final System.Logger LOGGER = System.getLogger(BraveEngine.class.getName());
    private final HttpClient httpClient;
    private final String apiKey;

    public BraveEngine(String apiKey) {
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
        this.apiKey = apiKey == null || apiKey.isBlank() ? null : apiKey.strip();
        if (this.apiKey == null) {
            LOGGER.log(System.Logger.Level.WARNING, "BRAVE_API_KEY ausente; Brave Search está desativado.");
        }
    }

    @Override
    public String name() {
        return "Brave";
    }

    @Override
    public List<SearchResult> search(String query) throws IOException, InterruptedException {
        if (apiKey == null) {
            throw new IOException("BRAVE_API_KEY não está configurada.");
        }

        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        URI uri = URI.create(ENDPOINT + "?q=" + encodedQuery + "&count=10");
        HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(10))
            .header("Accept", "application/json")
            .header("X-Subscription-Token", apiKey)
            .GET()
            .build();
        HttpResponse<String> response = httpClient.send(
            request,
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        if (response.statusCode() != 200) {
            throw new IOException("Brave retornou HTTP " + response.statusCode() + ".");
        }

        Map<String, Object> root = requireObject(JsonParser.parse(response.body()), "resposta Brave");
        Map<String, Object> web = requireObject(root.get("web"), "web");
        List<Object> items = requireArray(web.get("results"), "web.results");
        List<SearchResult> results = new ArrayList<>();
        for (Object item : items) {
            Map<String, Object> result = requireObject(item, "resultado Brave");
            String title = optionalString(result.get("title"));
            String url = optionalString(result.get("url"));
            String description = optionalString(result.get("description"));
            if (title == null || url == null || description == null) {
                continue;
            }
            results.add(new SearchResult(title, url, description, "brave", results.size() + 1, 0));
        }
        return List.copyOf(results);
    }

    private static Map<String, Object> requireObject(Object value, String field) throws IOException {
        if (!(value instanceof Map<?, ?> rawMap)) {
            throw new IOException("JSON inesperado: " + field + " deveria ser um objeto.");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> object = (Map<String, Object>) rawMap;
        return object;
    }

    private static List<Object> requireArray(Object value, String field) throws IOException {
        if (!(value instanceof List<?> rawList)) {
            throw new IOException("JSON inesperado: " + field + " deveria ser uma lista.");
        }
        @SuppressWarnings("unchecked")
        List<Object> array = (List<Object>) rawList;
        return array;
    }

    private static String optionalString(Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }
}
