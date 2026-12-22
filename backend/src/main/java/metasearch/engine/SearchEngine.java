package metasearch.engine;

import metasearch.model.SearchResult;

import java.io.IOException;
import java.util.List;

public interface SearchEngine {
    String name();

    List<SearchResult> search(String query) throws IOException, InterruptedException;
}
