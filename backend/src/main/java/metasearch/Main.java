package metasearch;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import metasearch.core.Aggregator;
import metasearch.core.SimpleCache;
import metasearch.engine.BraveEngine;
import metasearch.engine.SearchEngine;
import metasearch.engine.WikipediaEngine;
import metasearch.model.SearchResponse;
import metasearch.model.SearchResult;
import metasearch.util.JsonParser;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public final class Main {
    private static final int PORT = 8080;
    private static final int MAX_QUERY_LENGTH = 256;
    private static final System.Logger LOGGER = System.getLogger(Main.class.getName());

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        String braveApiKey = System.getenv("BRAVE_API_KEY");
        List<SearchEngine> engines = List.of(
            new BraveEngine(braveApiKey),
            new WikipediaEngine()
        );
        Aggregator aggregator = new Aggregator(engines, new SimpleCache());
        Path webRoot = findWebRoot();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 0);
        server.createContext("/search", exchange -> handleSearch(exchange, aggregator));
        server.createContext("/", exchange -> serveStatic(exchange, webRoot));
        var executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(0);
            aggregator.close();
            executor.close();
        }));
        server.start();
        System.out.printf("MetaBuscador iniciado em http://127.0.0.1:%d/%n", PORT);
    }

    private static void handleSearch(HttpExchange exchange, Aggregator aggregator) throws IOException {
        addSecurityHeaders(exchange);
        if (!exchange.getRequestURI().getPath().equals("/search")) {
            sendJson(exchange, 404, Map.of("error", "Endpoint não encontrado."));
            return;
        }
        if (!exchange.getRequestMethod().equals("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendJson(exchange, 405, Map.of("error", "Use o método GET."));
            return;
        }

        String query;
        try {
            query = readQueryParameter(exchange.getRequestURI().getRawQuery(), "q").strip();
        } catch (IllegalArgumentException error) {
            sendJson(exchange, 400, Map.of("error", "A consulta possui codificação inválida."));
            return;
        }
        if (query.isEmpty()) {
            sendJson(exchange, 400, Map.of("error", "Digite algo para pesquisar."));
            return;
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            sendJson(exchange, 400, Map.of("error", "A pesquisa pode ter até 256 caracteres."));
            return;
        }

        try {
            SearchResponse response = aggregator.search(query);
            sendJson(exchange, 200, toJsonObject(response));
        } catch (IOException error) {
            sendJson(exchange, 503, Map.of("error", error.getMessage()));
        } catch (RuntimeException error) {
            LOGGER.log(System.Logger.Level.ERROR, "Falha interna ao processar uma pesquisa.");
            sendJson(exchange, 500, Map.of("error", "Erro interno ao processar a pesquisa."));
        }
    }

    private static void addSecurityHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("X-Frame-Options", "DENY");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponseHeaders().set(
            "Permissions-Policy",
            "camera=(self), microphone=(self), geolocation=()"
        );
        exchange.getResponseHeaders().set(
            "Content-Security-Policy",
            "default-src 'self'; base-uri 'self'; object-src 'none'; frame-ancestors 'none'; "
                + "form-action 'self'; script-src 'self'; "
                + "style-src 'self' https://fonts.googleapis.com; "
                + "font-src 'self' https://fonts.gstatic.com; "
                + "img-src 'self' https: data: blob:; media-src 'self' blob:; "
                + "connect-src 'self' https://fonts.googleapis.com https://fonts.gstatic.com"
        );
    }

    private static String readQueryParameter(String rawQuery, String parameterName) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return "";
        }
        for (String part : rawQuery.split("&")) {
            int separator = part.indexOf('=');
            String name = separator < 0 ? part : part.substring(0, separator);
            String value = separator < 0 ? "" : part.substring(separator + 1);
            if (URLDecoder.decode(name, StandardCharsets.UTF_8).equals(parameterName)) {
                return URLDecoder.decode(value, StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    private static Map<String, Object> toJsonObject(SearchResponse response) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", response.query());
        body.put("results", response.results().stream().map(Main::toJsonObject).toList());
        body.put("instantAnswer", response.instantAnswer() == null
            ? null
            : toJsonObject(response.instantAnswer()));
        return body;
    }

    private static Map<String, Object> toJsonObject(SearchResult result) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", result.title());
        body.put("url", result.url());
        body.put("snippet", result.snippet());
        body.put("source", result.source());
        body.put("rank", result.rank());
        body.put("score", result.score());
        body.put("infobox", result.infobox().stream().map(entry -> Map.of(
            "label", entry.label(),
            "value", entry.value()
        )).toList());
        return body;
    }

    private static Path findWebRoot() throws IOException {
        Path current = Path.of(System.getProperty("user.dir")).toRealPath();
        for (Path candidate = current; candidate != null; candidate = candidate.getParent()) {
            if (Files.isRegularFile(candidate.resolve("index.html"))) {
                return candidate;
            }
        }
        throw new IOException("Não foi possível localizar index.html para servir a interface.");
    }

    private static void serveStatic(HttpExchange exchange, Path webRoot) throws IOException {
        addSecurityHeaders(exchange);
        if (!exchange.getRequestMethod().equals("GET") && !exchange.getRequestMethod().equals("HEAD")) {
            exchange.getResponseHeaders().set("Allow", "GET, HEAD");
            sendText(exchange, 405, "Método não permitido.");
            return;
        }

        String requestPath = exchange.getRequestURI().getPath();
        String relativePath = switch (requestPath) {
            case "/" -> "index.html";
            case "/resultados" -> "resultados.html";
            case "/index.html", "/resultados.html", "/style.css", "/script.js" ->
                requestPath.substring(1);
            default -> requestPath.startsWith("/scripts/")
                ? requestPath.substring(1)
                : null;
        };
        if (relativePath == null) {
            sendText(exchange, 404, "Arquivo não encontrado.");
            return;
        }

        Path allowedRoot = requestPath.startsWith("/scripts/")
            ? webRoot.resolve("scripts").toRealPath()
            : webRoot;
        Path target = webRoot.resolve(relativePath).normalize();
        if (!target.startsWith(allowedRoot)
            || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            sendText(exchange, 404, "Arquivo não encontrado.");
            return;
        }

        Path realTarget = target.toRealPath();
        if (!realTarget.startsWith(allowedRoot)) {
            sendText(exchange, 404, "Arquivo não encontrado.");
            return;
        }

        byte[] content = Files.readAllBytes(realTarget);
        exchange.getResponseHeaders().set("Content-Type", contentType(realTarget));
        if (exchange.getRequestMethod().equals("HEAD")) {
            exchange.sendResponseHeaders(200, -1);
        } else {
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
        }
        exchange.close();
    }

    private static String contentType(Path path) {
        String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".html")) {
            return "text/html; charset=UTF-8";
        }
        if (name.endsWith(".css")) {
            return "text/css; charset=UTF-8";
        }
        if (name.endsWith(".js")) {
            return "text/javascript; charset=UTF-8";
        }
        return "application/octet-stream";
    }

    private static void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] content = JsonParser.stringify(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
    }

    private static void sendText(HttpExchange exchange, int status, String body) throws IOException {
        byte[] content = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
    }
}
