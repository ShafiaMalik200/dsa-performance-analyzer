package com.dsa.analyzer;

import com.dsa.analyzer.web.WebServer;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

/**
 * End-to-end tests of the dashboard server over real HTTP, on generated data in a temporary folder
 * (your data/ and output/ folders are not touched). Run: java -cp out com.dsa.analyzer.WebTests
 */
public final class WebTests {

    private static int passed, failed, port;
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("dsa-web-test");
        Path data = root.resolve("data/online_retail_100001.csv");
        Files.createDirectories(data.getParent());
        Files.createDirectories(root.resolve("frontend"));
        Files.writeString(root.resolve("frontend/index.html"), "<h1>ok</h1>");

        StringBuilder csv = new StringBuilder("InvoiceNo,Description,Quantity\n");
        Random rnd = new Random(7);
        int sevens = 0;
        for (int i = 0; i < 60_000; i++) {
            int q = rnd.nextInt(400) - 20;
            if (q == 7) sevens++;
            csv.append(i).append(",\"ITEM, ").append(i).append("\",").append(q).append('\n');
        }
        Files.writeString(data, csv.toString());
        byte[] originalBytes = Files.readAllBytes(data);

        HttpServer server = WebServer.start(root, 0);
        port = server.getAddress().getPort();
        try {
            check(get("/").body().contains("ok"), "serves the frontend");
            check(get("/api/status").body().contains("\"UP\""), "status endpoint");
            String ds = get("/api/dataset").body();
            check(ds.contains("\"rows\": 60000") && ds.contains("\"columns\": 3"), "dataset information");
            check(ds.contains("ITEM, 0"), "preview keeps quoted commas");
            check(get("/api/results").body().contains("\"available\": false"), "no results before a run");
            check(get("/api/download/timing_results.csv").statusCode() == 404, "missing output file gives 404");

            check(get("/api/search/binary?key=").statusCode() == 400, "empty search rejected");
            check(get("/api/search/bst?key=abc").statusCode() == 400, "non-numeric search rejected");
            check(get("/api/search/bst?key=99999999999").statusCode() == 400, "out-of-int-range search rejected");
            for (String type : new String[]{"binary", "bst"}) {
                String hit = get("/api/search/" + type + "?key=7").body();
                check(hit.contains("\"found\": true") && number(hit, "matchCount") == sevens, type + " finds every match");
                check(get("/api/search/" + type + "?key=100000").body().contains("\"found\": false"), type + " reports absent key");
            }
            check(get("/api/sorted?from=0&limit=5").body().contains("\"-20\""), "sorted preview starts at the minimum");

            check(post("/api/sort?algorithm=bogus", new byte[0], true).statusCode() == 400, "unknown algorithm rejected");
            check(post("/api/sort?algorithm=quick", new byte[0], false).statusCode() == 403, "POST without X-DSA refused");

            check(post("/api/sort?algorithm=all", new byte[0], true).statusCode() == 202, "run all accepted");
            check(post("/api/sort?algorithm=quick", new byte[0], true).statusCode() == 409, "duplicate submission refused");
            check(get("/api/search/bst?key=7").statusCode() == 409, "search paused while running");
            check(await().contains("\"COMPLETED\""), "all six complete");
            String results = get("/api/results").body();
            check(count(results, "\"status\": \"COMPLETED\"") == 6, "six verified results");
            for (String n : new String[]{"bubble", "selection", "insertion", "merge", "quick", "heap"}) {
                HttpResponse<String> r = get("/api/download/sorted_" + n + "_sort.csv");
                check(r.statusCode() == 200 && r.body().lines().count() == 60_001, "download sorted CSV: " + n);
            }
            for (String f : new String[]{"timing_results.csv", "benchmark_report.txt", "benchmark_results.json"}) {
                check(get("/api/download/" + f).statusCode() == 200, "download " + f);
            }
            int entries = 0;
            byte[] zip = HTTP.send(request("/api/download/sorted_all.zip").build(),
                    HttpResponse.BodyHandlers.ofByteArray()).body();
            try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
                while (z.getNextEntry() != null) entries++;
            }
            check(entries == 6, "ZIP holds six files");

            post("/api/sort?algorithm=merge", new byte[0], true);
            await();
            check(count(get("/api/results").body(), "\"status\": \"COMPLETED\"") == 6, "single run keeps the other results");
            check(get("/api/download/timing_results.csv").body().lines().count() == 7, "timing CSV still has six rows");

            long bubbleBefore = number(get("/api/results").body(), "avgSortNanos");
            post("/api/sort?algorithm=bubble", new byte[0], true);
            check(post("/api/cancel", new byte[0], true).statusCode() == 202, "cancel accepted");
            check(await().contains("\"CANCELLED\""), "cancelled run is reported");
            check(number(get("/api/results").body(), "avgSortNanos") == bubbleBefore, "cancel keeps the earlier result");

            check(upload("x.txt", "a,Quantity\n1,2\n").statusCode() == 400, "non-CSV name rejected");
            check(upload("x.csv", "").statusCode() == 400, "empty file rejected");
            check(upload("x.csv", "a,b\n1,2\n").statusCode() == 400, "missing Quantity column rejected");
            check(upload("x.csv", "a,Quantity\n1,two\n").statusCode() == 400, "non-integer Quantity rejected");
            check(upload("x.csv", "a,Quantity\n1,2,3\n").statusCode() == 400, "wrong column count rejected");
            check(upload("x.csv", "a,Quantity\n").statusCode() == 400, "header-only file rejected");
            check(post("/api/dataset/upload?name=x.csv", new byte[]{'a', ',', (byte) 0xff, '\n'}, true).statusCode() == 400,
                    "non-UTF-8 file rejected");
            check(get("/api/dataset").body().contains("\"rows\": 60000"), "bad uploads leave the dataset unchanged");

            check(upload("win.csv", "a,Quantity\r\nx,3\r\ny,-1\r\nz,2").statusCode() == 200, "Windows CSV accepted");
            check(get("/api/results").body().contains("\"available\": false"), "new dataset starts without results");
            post("/api/sort?algorithm=all", new byte[0], true);
            check(await().contains("\"COMPLETED\""), "uploaded CRLF file sorts and verifies");
            check(post("/api/dataset/reset", new byte[0], true).body().contains("\"rows\": 60000"), "reset to original");
            check(count(get("/api/results").body(), "\"status\": \"COMPLETED\"") == 6, "original results still there");
            check(java.util.Arrays.equals(originalBytes, Files.readAllBytes(data)), "original dataset unchanged");

            check(get("/..%2fdata%2fonline_retail_100001.csv").statusCode() == 404, "path traversal blocked");
            check(get("/api/download/..%2f..%2fx").statusCode() == 404, "only generated files downloadable");
            try (Socket s = new Socket("127.0.0.1", port)) {
                s.getOutputStream().write("GET /api/status HTTP/1.1\r\nHost: evil.example\r\nConnection: close\r\n\r\n"
                        .getBytes(StandardCharsets.US_ASCII));
                check(new String(s.getInputStream().readNBytes(15)).contains("403"), "foreign Host header refused");
            }
        } finally {
            server.stop(0);
            try (var walk = Files.walk(root)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        System.out.println("\nWEB TEST SUMMARY: " + passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static void check(boolean ok, String name) {
        if (ok) passed++; else { failed++; System.out.println("  FAIL: " + name); }
    }

    private static HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    }

    private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return HTTP.send(request(path).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String path, byte[] body, boolean header) throws Exception {
        HttpRequest.Builder b = request(path).POST(HttpRequest.BodyPublishers.ofByteArray(body));
        if (header) b.header("X-DSA", "1");
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> upload(String name, String text) throws Exception {
        return post("/api/dataset/upload?name=" + name, text.getBytes(StandardCharsets.UTF_8), true);
    }

    private static String await() throws Exception {
        for (int i = 0; i < 3000; i++) {
            String s = get("/api/status").body();
            if (!s.contains("\"RUNNING\"")) return s;
            Thread.sleep(100);
        }
        throw new IllegalStateException("benchmark did not finish");
    }

    private static long number(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\": (-?\\d+)").matcher(json);
        return m.find() ? Long.parseLong(m.group(1)) : Long.MIN_VALUE;
    }

    private static int count(String text, String part) {
        return (text.length() - text.replace(part, "").length()) / part.length();
    }
}
