package com.dsa.analyzer.web;

import com.dsa.analyzer.util.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Entry point of the web dashboard. Uses the HTTP server built into the JDK, so there is nothing to
 * install. Listens on 127.0.0.1 only.  Options: --port N (default 8080)  --root DIR  --open
 */
public final class WebServer {

    private static final long MAX_UPLOAD = 100L << 20;
    private static final List<String> FILES = List.of(
            "sorted_bubble_sort.csv", "sorted_selection_sort.csv", "sorted_insertion_sort.csv",
            "sorted_merge_sort.csv", "sorted_quick_sort.csv", "sorted_heap_sort.csv",
            "timing_results.csv", "benchmark_report.txt", "benchmark_results.json");
    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html", "css", "text/css", "js", "text/javascript", "svg", "image/svg+xml",
            "csv", "text/csv", "txt", "text/plain", "json", "application/json", "zip", "application/zip");

    private final AnalyzerService service;
    private final Path frontend;

    private WebServer(Path root) {
        this.service = new AnalyzerService(root);
        this.frontend = root.resolve("frontend").toAbsolutePath().normalize();
    }

    /** Starts the server and returns it (port 0 picks a free port; used by the tests). */
    public static HttpServer start(Path root, int port) throws IOException {
        WebServer app = new WebServer(root);
        HttpServer http = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        http.createContext("/", app::handle);
        http.setExecutor(Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "http");
            t.setDaemon(true);
            return t;
        }));
        http.start();
        return http;
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        Path root = Paths.get("");
        boolean open = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--port" -> port = Integer.parseInt(args[++i]);
                case "--root" -> root = Paths.get(args[++i]);
                case "--open" -> open = true;
                default -> { System.err.println("Unknown option: " + args[i]); System.exit(2); }
            }
        }
        try {
            start(root.toAbsolutePath(), port);
        } catch (BindException e) {
            System.err.println("Port " + port + " is already in use. Try:  web.bat --port 8090");
            System.exit(1);
        }
        String url = "http://localhost:" + port + "/";
        System.out.println("DSA Performance Analyzer is running at " + url + "\nPress Ctrl+C to stop.");
        if (open && System.getProperty("os.name").startsWith("Windows")) {
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
        }
        Thread.currentThread().join();
    }

    private void handle(HttpExchange x) throws IOException {
        try (x) {
            try {
                route(x);
            } catch (AnalyzerService.ApiException e) {
                json(x, e.status, Map.of("error", e.getMessage()));
            } catch (Exception e) {
                e.printStackTrace();
                json(x, 500, Map.of("error", "Server error: " + e.getMessage()));
            }
        }
    }

    private void route(HttpExchange x) throws IOException {
        // Refuse requests addressed to any other host name (blocks DNS-rebinding from web pages).
        String host = x.getRequestHeaders().getFirst("Host");
        String allowedHost = System.getenv("APP_ALLOWED_HOST");
        boolean localHost = host != null && host.matches("(?i)(localhost|127\\.0\\.0\\.1)(:\\d+)?");
        boolean renderHost = host != null && host.matches("(?i)[a-z0-9-]+\\.onrender\\.com(:\\d+)?");
        boolean customHost = host != null && allowedHost != null && host.equalsIgnoreCase(allowedHost);
        if (!(localHost || renderHost || customHost)) {
            throw new AnalyzerService.ApiException(403, "Unrecognized host header");
        }
        String path = x.getRequestURI().getPath(), method = x.getRequestMethod();
        Map<String, String> q = query(x.getRequestURI().getRawQuery());
        if (!path.startsWith("/api/")) {
            staticFile(x, path);
            return;
        }
        if (method.equals("POST")) {
            // A custom header cannot be sent cross-site without CORS permission, which is never granted.
            if (!"1".equals(x.getRequestHeaders().getFirst("X-DSA"))) {
                throw new AnalyzerService.ApiException(403, "Missing X-DSA header");
            }
            switch (path) {
                case "/api/sort" -> { service.startSort(q.get("algorithm")); json(x, 202, service.status()); }
                case "/api/cancel" -> { service.cancel(); json(x, 202, service.status()); }
                case "/api/dataset/upload" -> {
                    service.upload(q.get("name"), x.getRequestBody(), MAX_UPLOAD);
                    json(x, 200, service.datasetInfo());
                }
                case "/api/dataset/reset" -> { service.useOriginal(); json(x, 200, service.datasetInfo()); }
                default -> throw new AnalyzerService.ApiException(404, "Unknown API endpoint");
            }
            return;
        }
        if (!method.equals("GET")) throw new AnalyzerService.ApiException(405, "Method not allowed");
        switch (path) {
            case "/api/status" -> json(x, 200, service.status());
            case "/api/dataset" -> json(x, 200, service.datasetInfo());
            case "/api/results" -> json(x, 200, service.results());
            case "/api/sorted" -> json(x, 200, service.sortedPage(intOf(q.get("from"), 0), intOf(q.get("limit"), 15)));
            case "/api/search/binary" -> json(x, 200, service.search("binary", q.get("key")));
            case "/api/search/bst" -> json(x, 200, service.search("bst", q.get("key")));
            case "/api/files" -> json(x, 200, files());
            case "/api/download/sorted_all.zip" -> zip(x);
            default -> {
                if (!path.startsWith("/api/download/")) throw new AnalyzerService.ApiException(404, "Unknown API endpoint");
                download(x, path.substring("/api/download/".length()));
            }
        }
    }

    private Map<String, Object> files() throws IOException {
        List<Object> list = new ArrayList<>();
        Path dir = null;
        try { dir = service.resultsDir(); } catch (AnalyzerService.ApiException ignored) { }
        for (String name : FILES) {
            Path f = dir == null ? null : dir.resolve(name);
            boolean there = f != null && Files.isRegularFile(f);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", name);
            m.put("available", there);
            m.put("bytes", there ? Files.size(f) : 0L);
            m.put("modified", there ? Files.getLastModifiedTime(f).toString() : null);
            list.add(m);
        }
        return Map.of("files", list);
    }

    private void download(HttpExchange x, String name) throws IOException {
        if (!FILES.contains(name)) throw new AnalyzerService.ApiException(404, "Unknown file");
        Path f = service.resultsDir().resolve(name);
        if (!Files.isRegularFile(f)) {
            throw new AnalyzerService.ApiException(404, name + " has not been generated yet. Run that benchmark first.");
        }
        x.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + name + "\"");
        sendFile(x, f);
    }

    private void zip(HttpExchange x) throws IOException {
        Path dir = service.resultsDir();
        List<String> present = FILES.stream()
                .filter(n -> n.startsWith("sorted_") && Files.isRegularFile(dir.resolve(n))).toList();
        if (present.isEmpty()) throw new AnalyzerService.ApiException(404, "No sorted files yet.");
        x.getResponseHeaders().set("Content-Type", "application/zip");
        x.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"sorted_csv_files.zip\"");
        x.sendResponseHeaders(200, 0);
        try (ZipOutputStream out = new ZipOutputStream(x.getResponseBody())) {
            for (String n : present) {
                out.putNextEntry(new ZipEntry(n));
                Files.copy(dir.resolve(n), out);
                out.closeEntry();
            }
        }
    }

    private void staticFile(HttpExchange x, String path) throws IOException {
        Path f = frontend.resolve(path.equals("/") ? "index.html" : path.substring(1)).normalize();
        if (!f.startsWith(frontend) || !Files.isRegularFile(f)) throw new AnalyzerService.ApiException(404, "Not found");
        sendFile(x, f);
    }

    private static void sendFile(HttpExchange x, Path f) throws IOException {
        String name = f.getFileName().toString();
        String type = TYPES.getOrDefault(name.substring(name.lastIndexOf('.') + 1), "application/octet-stream");
        x.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(200, Files.size(f));
        try (OutputStream out = x.getResponseBody()) {
            Files.copy(f, out);
        }
    }

    private static void json(HttpExchange x, int status, Object body) throws IOException {
        byte[] bytes = Json.toJson(body).getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = x.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> m = new HashMap<>();
        if (raw == null) return m;
        for (String part : raw.split("&")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            m.put(part.substring(0, eq), URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    private static int intOf(String s, int fallback) {
        try { return s == null ? fallback : Integer.parseInt(s); } catch (NumberFormatException e) { return fallback; }
    }
}
