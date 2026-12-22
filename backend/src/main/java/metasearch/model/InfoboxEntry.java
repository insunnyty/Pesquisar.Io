package metasearch.model;

public record InfoboxEntry(String label, String value) {
    public InfoboxEntry {
        if (label == null || label.isBlank() || value == null || value.isBlank()) {
            throw new IllegalArgumentException("Os campos da informação da Wikipédia são obrigatórios.");
        }
    }
}
