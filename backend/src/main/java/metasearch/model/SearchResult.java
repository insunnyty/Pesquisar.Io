package metasearch.model;

import java.util.List;

public record SearchResult(
    String title,
    String url,
    String snippet,
    String source,
    int rank,
    double score,
    List<InfoboxEntry> infobox
) {
    public SearchResult(
        String title,
        String url,
        String snippet,
        String source,
        int rank,
        double score
    ) {
        this(title, url, snippet, source, rank, score, List.of());
    }

    public SearchResult {
        if (title == null || url == null || snippet == null || source == null || infobox == null) {
            throw new IllegalArgumentException("Os campos textuais do resultado são obrigatórios.");
        }
        if (rank < 1 || !Double.isFinite(score) || score < 0) {
            throw new IllegalArgumentException("Rank ou pontuação inválidos.");
        }
        infobox = List.copyOf(infobox);
    }

    public SearchResult withRankAndScore(int newRank, double newScore) {
        return new SearchResult(title, url, snippet, source, newRank, newScore, infobox);
    }
}
