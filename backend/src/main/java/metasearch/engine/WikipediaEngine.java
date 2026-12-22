package metasearch.engine;

import metasearch.model.InfoboxEntry;
import metasearch.model.SearchResult;
import metasearch.util.JsonParser;

import java.io.IOException;
import java.io.StringReader;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;

public final class WikipediaEngine implements SearchEngine {
    private static final String ENDPOINT = "https://pt.wikipedia.org/w/api.php";
    private static final Duration ARTICLE_TIMEOUT = Duration.ofSeconds(4);
    private static final int MAX_EXTRACT_LENGTH = 900;
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern HTML_ENTITY = Pattern.compile("&(#(?:x[0-9a-fA-F]+|[0-9]+)|amp|quot|apos|#39|lt|gt);");
    private static final Pattern HTML_STYLE_BLOCK = Pattern.compile("<style\\b[^>]*>.*?</style\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HTML_SCRIPT_BLOCK = Pattern.compile("<script\\b[^>]*>.*?</script\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final System.Logger LOGGER = System.getLogger(WikipediaEngine.class.getName());
    private final HttpClient httpClient;

    public WikipediaEngine() {
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    }

    @Override
    public String name() {
        return "Wikipedia";
    }

    @Override
    public List<SearchResult> search(String query) throws IOException, InterruptedException {
        String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
        URI uri = URI.create(
            ENDPOINT
                + "?action=query&list=search&srsearch=" + encodedQuery
                + "&format=json&utf8=1&srlimit=5"
        );
        HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(10))
            .header("Accept", "application/json")
            .header("User-Agent", "MetaBuscadorMVP/1.0")
            .GET()
            .build();
        HttpResponse<String> response = httpClient.send(
            request,
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        if (response.statusCode() != 200) {
            throw new IOException("Wikipedia retornou HTTP " + response.statusCode() + ".");
        }

        Map<String, Object> root = requireObject(JsonParser.parse(response.body()), "resposta Wikipedia");
        Map<String, Object> queryObject = requireObject(root.get("query"), "query");
        List<Object> items = requireArray(queryObject.get("search"), "query.search");
        List<SearchResult> results = new ArrayList<>();
        for (Object item : items) {
            Map<String, Object> result = requireObject(item, "resultado Wikipedia");
            String title = optionalString(result.get("title"));
            String rawSnippet = optionalString(result.get("snippet"));
            if (title == null || rawSnippet == null) {
                continue;
            }

            String url = URI.create("https://pt.wikipedia.org/wiki/")
                .resolve(encodeWikiTitle(title))
                .toASCIIString();
            String snippet = cleanSnippet(rawSnippet);
            List<InfoboxEntry> infobox = List.of();
            if (results.isEmpty()) {
                try {
                    ArticleDetails details = fetchArticleDetails(title);
                    if (details.snippet() != null) {
                        snippet = details.snippet();
                    }
                    infobox = details.infobox();
                } catch (IOException error) {
                    LOGGER.log(
                        System.Logger.Level.WARNING,
                        "Não foi possível carregar os detalhes do artigo da Wikipédia; usando o trecho da busca."
                    );
                }
            }
            results.add(new SearchResult(
                title,
                url,
                snippet,
                "wikipedia",
                results.size() + 1,
                0,
                infobox
            ));
        }
        return List.copyOf(results);
    }

    private ArticleDetails fetchArticleDetails(String title) throws IOException, InterruptedException {
        URI uri = URI.create(
            ENDPOINT
                + "?action=parse&prop=text&disableeditsection=1&disablelimitreport=1"
                + "&page=" + URLEncoder.encode(title, StandardCharsets.UTF_8)
                + "&format=json"
        );
        HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(ARTICLE_TIMEOUT)
            .header("Accept", "application/json")
            .header("User-Agent", "MetaBuscadorMVP/1.0")
            .GET()
            .build();
        HttpResponse<String> response = httpClient.send(
            request,
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        if (response.statusCode() != 200) {
            throw new IOException("Wikipedia retornou HTTP " + response.statusCode() + " ao carregar o artigo.");
        }

        Map<String, Object> root = requireObject(JsonParser.parse(response.body()), "resposta do artigo Wikipedia");
        Map<String, Object> parsedArticle = requireObject(root.get("parse"), "parse");
        Map<String, Object> parsedText = requireObject(parsedArticle.get("text"), "parse.text");
        String html = optionalString(parsedText.get("*"));
        if (html == null) {
            return new ArticleDetails(null, List.of());
        }

        String htmlWithoutAssets = HTML_SCRIPT_BLOCK.matcher(HTML_STYLE_BLOCK.matcher(html).replaceAll(" "))
            .replaceAll(" ");
        WikipediaHtmlParser parser = new WikipediaHtmlParser();
        new ParserDelegator().parse(new StringReader(htmlWithoutAssets), parser, true);
        return new ArticleDetails(parser.snippet(), parser.infobox());
    }

    private static String encodeWikiTitle(String title) {
        return URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8)
            .replace("+", "%20");
    }

    private static String cleanSnippet(String snippet) {
        String withoutTags = HTML_TAG.matcher(snippet).replaceAll("");
        Matcher matcher = HTML_ENTITY.matcher(withoutTags);
        StringBuilder decoded = new StringBuilder();
        int previousEnd = 0;
        while (matcher.find()) {
            decoded.append(withoutTags, previousEnd, matcher.start());
            decoded.append(decodeEntity(matcher.group(1)));
            previousEnd = matcher.end();
        }
        decoded.append(withoutTags.substring(previousEnd));
        return decoded.toString().replaceAll("\\s+", " ").strip();
    }

    private static String decodeEntity(String entity) {
        return switch (entity) {
            case "amp" -> "&";
            case "quot" -> "\"";
            case "apos", "#39" -> "'";
            case "lt" -> "<";
            case "gt" -> ">";
            default -> decodeNumericEntity(entity);
        };
    }

    private static String decodeNumericEntity(String entity) {
        try {
            int codePoint;
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                codePoint = Integer.parseInt(entity.substring(2), 16);
            } else {
                codePoint = Integer.parseInt(entity.substring(1));
            }
            return Character.isValidCodePoint(codePoint)
                ? new String(Character.toChars(codePoint))
                : "";
        } catch (NumberFormatException error) {
            return "";
        }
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

    private record ArticleDetails(String snippet, List<InfoboxEntry> infobox) {
    }

    private static final class WikipediaHtmlParser extends HTMLEditorKit.ParserCallback {
        private final StringBuilder excerpt = new StringBuilder();
        private final List<InfoboxEntry> infobox = new ArrayList<>();
        private StringBuilder activeCell;
        private String rowLabel;
        private String rowValue;
        private StringBuilder leadParagraph;
        private int tableDepth;
        private boolean inInfobox;
        private boolean collectingLeadParagraph;
        private boolean headingFound;

        private String snippet() {
            return excerpt.toString();
        }

        private List<InfoboxEntry> infobox() {
            return List.copyOf(infobox);
        }

        @Override
        public void handleStartTag(HTML.Tag tag, MutableAttributeSet attributes, int position) {
            if (tag == HTML.Tag.TABLE) {
                if (!inInfobox) {
                    Object classValue = attributes.getAttribute(HTML.Attribute.CLASS);
                    if (classValue != null && classValue.toString().matches("(?s).*\\binfobox\\b.*")) {
                        inInfobox = true;
                        tableDepth = 1;
                    }
                } else {
                    tableDepth++;
                }
                return;
            }

            if (inInfobox) {
                if (tableDepth != 1) {
                    return;
                }
                if (tag == HTML.Tag.TR) {
                    rowLabel = null;
                    rowValue = null;
                } else if (tag == HTML.Tag.TH || tag == HTML.Tag.TD) {
                    activeCell = new StringBuilder();
                }
                return;
            }

            if (tag == HTML.Tag.H2) {
                headingFound = true;
            } else if (tag == HTML.Tag.P && !headingFound) {
                collectingLeadParagraph = true;
                leadParagraph = new StringBuilder();
            }
        }

        @Override
        public void handleEndTag(HTML.Tag tag, int position) {
            if (tag == HTML.Tag.TABLE && inInfobox) {
                tableDepth--;
                if (tableDepth == 0) {
                    inInfobox = false;
                }
                return;
            }

            if (inInfobox) {
                if (tableDepth != 1) {
                    return;
                }
                if (tag == HTML.Tag.TH && activeCell != null) {
                    rowLabel = normalizeText(activeCell.toString());
                    activeCell = null;
                } else if (tag == HTML.Tag.TD && activeCell != null) {
                    rowValue = normalizeText(activeCell.toString());
                    activeCell = null;
                } else if (tag == HTML.Tag.TR) {
                    addInfoboxEntry();
                }
                return;
            }

            if (tag == HTML.Tag.P && collectingLeadParagraph) {
                appendLeadParagraph();
                collectingLeadParagraph = false;
                leadParagraph = null;
            } else if (tag == HTML.Tag.H2) {
                headingFound = true;
            }
        }

        @Override
        public void handleSimpleTag(HTML.Tag tag, MutableAttributeSet attributes, int position) {
            if (tag == HTML.Tag.BR) {
                appendText(" ");
            }
        }

        @Override
        public void handleText(char[] data, int position) {
            appendText(new String(data));
        }

        private void appendText(String text) {
            if (inInfobox && tableDepth == 1 && activeCell != null) {
                activeCell.append(text).append(' ');
            } else if (!inInfobox && collectingLeadParagraph && leadParagraph != null) {
                leadParagraph.append(text).append(' ');
            }
        }

        private void addInfoboxEntry() {
            if (rowLabel == null || rowValue == null || rowLabel.isBlank() || rowValue.isBlank()) {
                return;
            }
            if (rowLabel.length() > 100 || rowValue.length() > 600 || infobox.size() >= 20) {
                return;
            }
            infobox.add(new InfoboxEntry(rowLabel, rowValue));
        }

        private void appendLeadParagraph() {
            String paragraph = normalizeText(leadParagraph.toString());
            if (paragraph.isEmpty() || excerpt.length() >= MAX_EXTRACT_LENGTH) {
                return;
            }
            if (excerpt.length() > 0) {
                excerpt.append(' ');
            }
            int remaining = MAX_EXTRACT_LENGTH - excerpt.length();
            if (paragraph.length() > remaining) {
                int boundary = paragraph.lastIndexOf(' ', remaining);
                excerpt.append(paragraph, 0, boundary > 0 ? boundary : remaining);
            } else {
                excerpt.append(paragraph);
            }
        }

        private static String normalizeText(String value) {
            return value.replaceAll("\\s+", " ")
                .replaceAll("\\s+([,.;:!?])", "$1")
                .replaceAll("\\[\\s+(\\d+)\\s+]", "[$1]")
                .strip();
        }
    }
}
