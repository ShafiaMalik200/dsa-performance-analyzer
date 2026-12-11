package com.dsa.analyzer.web;

import com.dsa.analyzer.benchmark.*;
import com.dsa.analyzer.io.*;
import com.dsa.analyzer.model.Dataset;
import com.dsa.analyzer.model.DatasetStats;
import com.dsa.analyzer.model.RetailRecord;
import com.dsa.analyzer.search.BinarySearch;
import com.dsa.analyzer.search.BinarySearchTree;
import com.dsa.analyzer.search.SearchResult;
import com.dsa.analyzer.sorting.*;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Application state: the active dataset, the one background benchmark job, and the search structures. */
final class AnalyzerService {

    /** An error whose message is meant for the person using the dashboard. */
    static final class ApiException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final int status;
        ApiException(int status, String message) { super(message); this.status = status; }
    }

    private static final int PREVIEW_ROWS = 15, MATCH_ROWS = 20, SEARCH_REPEATS = 100_000;
    private static final Pattern PROGRESS = Pattern.compile("^\\s+\\[(.+? Sort)\\]\\s+([\\d.]+)%");
    private static final Pattern STARTED = Pattern.compile("^\\s+- (.+? Sort)\\b");
    private static final Pattern FINISHED = Pattern.compile("^\\s+(COMPLETED|FAILED_VERIFICATION): sort avg|reported as (CANCELLED|TIMED_OUT)");

    private final Path original, uploadDir, outputRoot;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "benchmark");
        t.setDaemon(true);
        return t;
    });

    // active dataset (guarded by "this")
    private Dataset dataset;
    private DatasetStats stats;
    private String datasetName, loadError;
    private Path outputDir;
    private boolean usingOriginal;
    private int datasetVersion;
    private RetailRecord[] sorted;   // built lazily with the project's own MergeSort
    private BinarySearchTree bst;    // built lazily
    private long sortedNanos, bstNanos;

    // job
    private volatile Job job;
    private volatile long resultsVersion;

    private static final class Job {
        List<String> names;
        final List<String> finished = new ArrayList<>();
        volatile String state = "RUNNING", message = "", phase = "Reading the dataset", current = "";
        volatile double fraction = -1;
        volatile BenchmarkRunner runner;
        volatile boolean cancelRequested;
        final long start = System.nanoTime();
        volatile long end;
    }

    AnalyzerService(Path root) {
        original = root.resolve("data").resolve("online_retail_100001.csv");
        uploadDir = root.resolve("uploads");
        outputRoot = root.resolve("output");
        useOriginal();
    }

    // ------------------------------------------------------------------ dataset
    synchronized void useOriginal() {
        requireIdle();
        try {
            activate(DatasetLoader.load(original), original.getFileName().toString(), outputRoot, true);
        } catch (IOException e) {
            dataset = null;
            loadError = "Could not load " + original + ": " + e.getMessage();
            datasetVersion++;
        }
    }

    private void activate(Dataset ds, String name, Path out, boolean isOriginal) {
        dataset = ds;
        stats = DatasetAnalyzer.analyze(ds);
        datasetName = name;
        outputDir = out;
        usingOriginal = isOriginal;
        loadError = null;
        sorted = null;
        bst = null;
        datasetVersion++;
    }

    /** Validates an uploaded CSV and makes a separate working copy; the original file is never touched. */
    void upload(String name, InputStream body, long maxBytes) throws IOException {
        requireIdle();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".csv"))
            throw new ApiException(400, "Choose a file whose name ends in .csv");
        Files.createDirectories(uploadDir);
        Path raw = Files.createTempFile(uploadDir, "incoming", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(raw)) {
                byte[] buf = new byte[1 << 16];
                long total = 0;
                for (int n; (n = body.read(buf)) > 0; ) {
                    total += n;
                    if (total > maxBytes) throw new ApiException(413, "File is larger than " + maxBytes / (1 << 20) + " MB");
                    out.write(buf, 0, n);
                }
            }
            try { // strict check: the loader would silently replace undecodable bytes
                StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(Files.readAllBytes(raw)));
            } catch (CharacterCodingException e) {
                throw new ApiException(400, "The file is not UTF-8 text. In Excel use Save As > CSV UTF-8, then upload again.");
            }
            Dataset ds;
            try {
                ds = DatasetLoader.load(raw);
            } catch (DatasetFormatException e) {
                throw new ApiException(400, "Invalid CSV: " + e.getMessage().replace(raw.toString(), name));
            }
            if (ds.size() == 0) throw new ApiException(400, "Invalid CSV: it has a header but no data records.");

            String id = "dataset_" + System.currentTimeMillis();
            Path copy = uploadDir.resolve(id + ".csv");
            SortedCsvWriter.write(copy, ds, ds.getRecords()); // same records, same order, LF line endings
            Dataset loaded = DatasetLoader.load(copy);
            synchronized (this) {
                requireIdle();
                activate(loaded, name, outputRoot.resolve("uploads").resolve(id), false);
            }
        } finally {
            Files.deleteIfExists(raw);
        }
    }

    synchronized Map<String, Object> datasetInfo() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("loaded", dataset != null);
        m.put("usingOriginal", usingOriginal);
        if (dataset == null) {
            m.put("error", loadError);
            return m;
        }
        m.put("fileName", datasetName);
        m.put("rows", stats.rowCount());
        m.put("columns", stats.columnCount());
        m.put("columnNames", stats.columnNames());
        m.put("sortColumn", dataset.getColumnNames().get(dataset.getQuantityColumnIndex()));
        m.put("sortColumnIndex", dataset.getQuantityColumnIndex());
        m.put("fileSizeBytes", stats.fileSizeBytes());
        m.put("minQuantity", stats.minQuantity());
        m.put("maxQuantity", stats.maxQuantity());
        m.put("negativeCount", stats.negativeCount());
        m.put("zeroCount", stats.zeroCount());
        m.put("positiveCount", stats.positiveCount());
        m.put("distinctQuantities", stats.distinctQuantities());
        m.put("mostFrequentQuantity", stats.mostFrequentQuantity());
        m.put("mostFrequentCount", stats.mostFrequentCount());
        m.put("preview", rows(dataset.getRecords(), 0, PREVIEW_ROWS));
        return m;
    }

    private static List<Object> rows(RetailRecord[] a, int from, int count) {
        List<Object> out = new ArrayList<>();
        for (int i = from; i < Math.min(a.length, from + count); i++) {
            out.add(new ArrayList<Object>(CsvParser.splitFields(a[i].getRawLine())));
        }
        return out;
    }

    // ------------------------------------------------------------------ benchmark job
    private boolean running() { return job != null && "RUNNING".equals(job.state); }

    private void requireIdle() {
        if (running()) throw new ApiException(409, "A benchmark is running. Wait for it to finish or cancel it.");
    }

    private void requireDataset() {
        if (dataset == null) throw new ApiException(409, loadError);
    }

    /** @param key "all" or one of bubble, selection, insertion, merge, quick, heap */
    synchronized void startSort(String key) {
        requireIdle();
        requireDataset();
        if (key == null || key.isBlank()) throw new ApiException(400, "Choose an algorithm.");
        List<SortingAlgorithm> algos;
        try {
            algos = key.equals("all") ? SortingAlgorithms.all() : List.of(SortingAlgorithms.byKey(key));
        } catch (IllegalArgumentException e) {
            throw new ApiException(400, e.getMessage());
        }
        Job j = new Job();
        j.names = algos.stream().map(SortingAlgorithm::getName).toList();
        job = j;
        Path input = dataset.getSource(), out = outputDir;
        worker.submit(() -> runJob(j, input, out, algos));
    }

    private void runJob(Job j, Path input, Path out, List<SortingAlgorithm> algos) {
        Path staging = out.resolve(".staging"); // finished files are moved into place only after verification
        try (PrintStream log = new PrintStream(new ProgressStream(j), true, StandardCharsets.UTF_8)) {
            BenchmarkConfig cfg = new BenchmarkConfig(input, staging, algos, 5, false, 0, true, true, 1);
            BenchmarkRunner runner = new BenchmarkRunner(cfg, log);
            j.runner = runner;
            if (j.cancelRequested) runner.cancellationToken().cancel();
            BenchmarkReport report = runner.run();

            Files.createDirectories(out);
            List<AlgorithmResult> published = new ArrayList<>();
            List<String> problems = new ArrayList<>();
            for (AlgorithmResult r : report.results()) {
                if (r.completed()) {
                    Path from = Paths.get(r.outputFile()), to = out.resolve(from.getFileName().toString());
                    try {
                        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
                        r = withFile(r, "COMPLETED", "", to.toString());
                    } catch (IOException e) {
                        r = withFile(r, "FAILED_VERIFICATION", "could not replace " + to.getFileName()
                                + " (is it open in Excel?)", "");
                    }
                }
                if (!r.completed()) problems.add(r.name() + ": " + r.status() + " - " + r.statusDetail());
                published.add(r);
            }
            ResultsStore.save(out, new BenchmarkReport(report.generatedAt(), report.environment(), report.config(),
                    report.stats(), report.readNanos(), report.analysisNanos(), report.heapUsedAfterLoadBytes(),
                    report.heapUsedAtEndBytes(), published, report.allQuantitySequencesIdentical(),
                    report.stableSortsIdentical(), report.search(), report.scaling(), report.totalWallNanos()));
            resultsVersion++;
            j.message = problems.isEmpty() ? "Finished and verified." : String.join("; ", problems);
            end(j, problems.isEmpty() ? "COMPLETED" : j.cancelRequested ? "CANCELLED" : "FAILED");
        } catch (Throwable e) { // includes OutOfMemoryError: the job must never stay "RUNNING"
            e.printStackTrace();
            j.message = "Benchmark failed: " + e;
            end(j, "FAILED");
        } finally {
            deleteTree(staging);
        }
    }

    private static void end(Job j, String state) {
        j.end = System.nanoTime();
        j.state = state;
    }

    private static AlgorithmResult withFile(AlgorithmResult r, String status, String detail, String file) {
        return new AlgorithmResult(r.name(), r.complexity(), status, detail, r.runs(), r.sortRunsNanos(),
                r.avgSortNanos(), r.minSortNanos(), r.copyNanos(), r.writeNanos(), r.stageWallNanos(),
                r.sortedByQuantity(), r.permutationOk(), r.stableObserved(), "COMPLETED".equals(status),
                r.fileVerifyDetail(), file, r.quantityChecksum(), r.orderChecksum());
    }

    private static void deleteTree(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
            for (Path f : files) Files.deleteIfExists(f);
        } catch (IOException ignored) { }
        try { Files.deleteIfExists(dir); } catch (IOException ignored) { }
    }

    void cancel() {
        Job j = job;
        if (!running()) throw new ApiException(409, "Nothing is running.");
        j.cancelRequested = true;
        if (j.runner != null) j.runner.cancellationToken().cancel();
    }

    /** Turns the BenchmarkRunner's console lines into structured progress (and still prints them). */
    private static final class ProgressStream extends OutputStream {
        private final Job job;
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        ProgressStream(Job job) { this.job = job; }

        @Override public void write(int b) {
            if (b == '\r') return;
            if (b != '\n') { line.write(b); return; }
            String s = line.toString(StandardCharsets.UTF_8);
            line.reset();
            System.out.println(s);
            Matcher m;
            if ((m = PROGRESS.matcher(s)).find()) {
                job.fraction = Double.parseDouble(m.group(2)) / 100;
            } else if (s.startsWith("[2/6]")) job.phase = "Warming up the Java runtime";
            else if (s.startsWith("[3/6]")) job.phase = "Sorting";
            else if (s.startsWith("[4/6]")) { job.phase = "Testing searches"; job.current = ""; }
            else if (s.startsWith("[5/6]")) job.phase = "Measuring growth on smaller samples";
            else if (s.startsWith("[6/6]")) job.phase = "Saving reports";
            else if ((m = STARTED.matcher(s)).find()) { job.current = m.group(1); job.fraction = -1; }
            else if (FINISHED.matcher(s).find()) {
                synchronized (job.finished) { job.finished.add(job.current); }
                job.fraction = -1;
            }
        }
    }

    Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("application", "UP");
        m.put("datasetVersion", datasetVersion);
        m.put("resultsVersion", resultsVersion);
        Job j = job;
        if (j == null) {
            m.put("job", null);
            return m;
        }
        Map<String, Object> x = new LinkedHashMap<>();
        x.put("state", j.state);
        x.put("algorithms", j.names);
        x.put("current", j.current);
        x.put("phase", j.phase);
        x.put("fraction", j.fraction);
        synchronized (j.finished) { x.put("finished", new ArrayList<>(j.finished)); }
        x.put("message", j.message);
        x.put("cancelRequested", j.cancelRequested);
        x.put("elapsedNanos", (j.end == 0 ? System.nanoTime() : j.end) - j.start);
        m.put("job", x);
        return m;
    }

    // ------------------------------------------------------------------ results
    synchronized Map<String, Object> results() {
        requireDataset();
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> r = ResultsStore.load(outputDir, stats.rowCount(), stats.fileSizeBytes());
        m.put("available", r != null);
        m.put("results", r);
        return m;
    }

    /** Where the generated files of the active dataset live; only files from a matching run are offered. */
    synchronized Path resultsDir() {
        requireDataset();
        if (ResultsStore.load(outputDir, stats.rowCount(), stats.fileSizeBytes()) == null)
            throw new ApiException(404, "No benchmark results for this dataset yet. Run an algorithm first.");
        return outputDir;
    }

    // ------------------------------------------------------------------ searching
    private void ensureSorted() {
        if (sorted != null) return;
        RetailRecord[] work = dataset.getRecords().clone();
        SortingAlgorithm merge = new MergeSort();
        long t0 = System.nanoTime();
        merge.sort(work, SortContext.silent(merge.getName()));
        sortedNanos = System.nanoTime() - t0;
        if (!SortVerifier.verify(work, dataset.getRecords()).ok()) throw new IllegalStateException("sort check failed");
        sorted = work;
    }

    synchronized Map<String, Object> sortedPage(int from, int limit) {
        requireIdle();
        requireDataset();
        ensureSorted();
        from = Math.max(0, Math.min(from, sorted.length - 1));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("from", from);
        m.put("total", sorted.length);
        m.put("columnNames", dataset.getColumnNames());
        m.put("sortedBy", "Merge Sort");
        m.put("sortNanos", sortedNanos);
        m.put("rows", rows(sorted, from, Math.max(1, Math.min(limit, 100))));
        return m;
    }

    synchronized Map<String, Object> search(String type, String text) {
        requireIdle(); // searching during a benchmark would disturb its timings
        requireDataset();
        if (text == null || text.isBlank()) throw new ApiException(400, "Enter a Quantity value to search for.");
        int key;
        try {
            key = Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Quantity must be a whole number, such as 6 or -1.");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        SearchResult r;
        RetailRecord[] matches = new RetailRecord[0];
        long acc = 0;
        double avg;
        if ("binary".equals(type)) {
            ensureSorted();
            r = BinarySearch.search(sorted, key);
            if (r.found()) matches = Arrays.copyOfRange(sorted, r.firstPosition(),
                    r.firstPosition() + Math.min(MATCH_ROWS, r.matchCount()));
            for (int i = 0; i < SEARCH_REPEATS / 10; i++) acc += BinarySearch.findIndex(sorted, key);
            long t0 = System.nanoTime();
            for (int i = 0; i < SEARCH_REPEATS; i++) acc += BinarySearch.findIndex(sorted, key);
            avg = (double) (System.nanoTime() - t0) / SEARCH_REPEATS;
        } else {
            if (bst == null) {
                long t0 = System.nanoTime();
                bst = BinarySearchTree.build(dataset.getRecords());
                bstNanos = System.nanoTime() - t0;
            }
            r = bst.search(key);
            List<RetailRecord> found = bst.find(key);
            if (found != null) matches = found.subList(0, Math.min(MATCH_ROWS, found.size())).toArray(new RetailRecord[0]);
            for (int i = 0; i < SEARCH_REPEATS / 10; i++) { var l = bst.find(key); acc += l == null ? -1 : l.size(); }
            long t0 = System.nanoTime();
            for (int i = 0; i < SEARCH_REPEATS; i++) { var l = bst.find(key); acc += l == null ? -1 : l.size(); }
            avg = (double) (System.nanoTime() - t0) / SEARCH_REPEATS;
            m.put("bstHeight", bst.height());
            m.put("bstDistinctKeys", bst.getDistinctKeys());
            m.put("bstRecords", bst.getRecordCount());
            m.put("bstBuildNanos", bstNanos);
        }
        m.put("key", key);
        m.put("found", r.found());
        m.put("matchCount", r.matchCount());
        m.put("firstPosition", r.firstPosition());
        m.put("lastPosition", r.lastPosition());
        m.put("comparisons", r.comparisons());
        m.put("rangeComparisons", r.rangeComparisons());
        m.put("nanos", r.nanos());
        m.put("averageNanos", avg);
        m.put("repeats", SEARCH_REPEATS);
        m.put("checksum", acc); // uses the loop result so the JIT cannot remove the timed loop
        m.put("columnNames", dataset.getColumnNames());
        m.put("matches", rows(matches, 0, MATCH_ROWS));
        return m;
    }
}
