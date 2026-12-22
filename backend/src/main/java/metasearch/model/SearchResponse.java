package metasearch.model;

import java.util.List;

public record SearchResponse(
    String query,
    List<SearchResult> results,
    SearchResult instantAnswer
) {
    public SearchResponse {
        if (query == null || results == null) {
            throw new IllegalArgumentException("Consulta e resultados são obrigatórios.");
        }
        results = List.copyOf(results);
    }
}
