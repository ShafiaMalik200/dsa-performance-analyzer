package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.io.DatasetAnalyzer;
import com.dsa.analyzer.io.DatasetLoader;
import com.dsa.analyzer.io.SortedCsvWriter;
import com.dsa.analyzer.model.Dataset;
import com.dsa.analyzer.model.DatasetStats;
import com.dsa.analyzer.model.RetailRecord;
import com.dsa.analyzer.sorting.*;
import com.dsa.analyzer.util.Fmt;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Orchestrates the whole pipeline. File reading, sorting and file writing are timed SEPARATELY;
 * the total wall-clock time of the entire run is reported as well.
 */
public final class BenchmarkRunner {

    private static final int[] SCALING_SIZES = {5_000, 10_000, 20_000, 40_000};

    private final BenchmarkConfig cfg;
    private final PrintStream out;
    private final CancellationToken token = new CancellationToken();

    public BenchmarkRunner(BenchmarkConfig cfg, PrintStream out) {
        this.cfg = cfg;
        this.out = out;
    }

    /** Lets a caller (the future REST API) request an explicit cancel. */
    public CancellationToken cancellationToken() { return token; }

    public BenchmarkReport run() throws IOException {
        long wallStart = System.nanoTime();

        // 1 ---- read -------------------------------------------------------------
        out.println("[1/6] Reading " + cfg.input() + " ...");
        Dataset ds = DatasetLoader.load(cfg.input());
        out.println("      read + parse time: " + Fmt.human(ds.getReadNanos()));

        long a0 = System.nanoTime();
        DatasetStats stats = DatasetAnalyzer.analyze(ds);
        long analysisNanos = System.nanoTime() - a0;
        long heapAfterLoad = usedHeap();
        printDatasetAnalysis(stats);

        RetailRecord[] original = ds.getRecords();

        // 2 ---- warm-up -----------------------------------------------------------
        if (cfg.warmup()) {
            out.println("[2/6] JIT warm-up on a 3,000-record sample (excluded from all reported times) ...");
            warmUp(original);
        } else {
            out.println("[2/6] JIT warm-up disabled.");
        }

        // 3 ---- sorting ------------------------------------------------------------
        out.println("[3/6] Sorting the full dataset (" + Fmt.num(original.length) + " records, key = Quantity)");
        OutputFileVerifier fileVerifier = new OutputFileVerifier(ds);
        List<AlgorithmResult> results = new ArrayList<>();
        Map<String, RetailRecord[]> sortedByAlgo = new LinkedHashMap<>();
        for (SortingAlgorithm algo : cfg.algorithms()) {
            results.add(runOne(algo, ds, original, fileVerifier, sortedByAlgo));
        }

        // cross-algorithm checks
        long refQ = 0; boolean haveQ = false, allQ = true;
        long refO = 0; boolean haveO = false, stableSame = true;
        for (AlgorithmResult r : results) {
            if (!r.completed()) continue;
            if (!haveQ) { refQ = r.quantityChecksum(); haveQ = true; } else if (refQ != r.quantityChecksum()) allQ = false;
            if (r.complexity().stable()) {
                if (!haveO) { refO = r.orderChecksum(); haveO = true; } else if (refO != r.orderChecksum()) stableSame = false;
            }
        }

        // 4 ---- searching ----------------------------------------------------------
        SearchReport search = null;
        String preferred = null;
        for (String k : new String[]{"Merge Sort", "Quick Sort", "Heap Sort", "Insertion Sort", "Selection Sort", "Bubble Sort"}) {
            if (sortedByAlgo.containsKey(k)) { preferred = k; break; }
        }
        if (preferred != null) {
            out.println("[4/6] Binary Search (on " + preferred + " output) and BST search ...");
            search = SearchBenchmark.run(preferred, sortedByAlgo.get(preferred), original, stats, 200_000);
            out.println("      BST built in " + Fmt.human(search.bstBuildNanos()) + ", height " + search.bstHeight()
                    + ", distinct keys " + search.bstDistinctKeys()
                    + ", cross-check on all " + search.crossCheckKeys() + " keys: "
                    + (search.crossCheckPassed() ? "PASSED" : "FAILED"));
        } else {
            out.println("[4/6] No sorted array available - search benchmark skipped.");
        }

        // 5 ---- empirical scaling --------------------------------------------------
        List<ScalingRow> scaling = new ArrayList<>();
        if (cfg.scaling()) {
            out.println("[5/6] Empirical complexity check on prefixes of the data ("
                    + Arrays.toString(SCALING_SIZES) + " records + full size) ...");
            for (AlgorithmResult r : results) {
                if (!r.completed()) continue;
                SortingAlgorithm algo = cfg.algorithms().stream()
                        .filter(a -> a.getName().equals(r.name())).findFirst().orElseThrow();
                scaling.add(scalingFor(algo, r, original));
            }
        } else {
            out.println("[5/6] Scaling analysis disabled.");
        }

        long heapEnd = usedHeap();
        long total = System.nanoTime() - wallStart;
        out.println("[6/6] Done. Total wall-clock time of this run: " + Fmt.human(total));

        return new BenchmarkReport(OffsetDateTime.now().toString(), environment(), cfg, stats,
                ds.getReadNanos(), analysisNanos, heapAfterLoad, heapEnd, results, allQ, stableSame,
                search, scaling, total);
    }

    // ------------------------------------------------------------------------------------

    private AlgorithmResult runOne(SortingAlgorithm algo, Dataset ds, RetailRecord[] original,
                                   OutputFileVerifier fileVerifier, Map<String, RetailRecord[]> sortedByAlgo) {
        ComplexityInfo cx = algo.getComplexity();
        String name = algo.getName();
        long stage0 = System.nanoTime();
        int n = original.length;

        if (cx.quadratic() && cfg.skipSlow()) {
            out.println("      - " + name + ": SKIPPED (--skip-slow was given explicitly)");
            return skipped(name, cx, "SKIPPED", "skipped on request (--skip-slow)");
        }
        if (cx.quadratic()) {
            double cmp = (double) n * (n - 1) / 2.0;
            out.println("      - " + name + " is " + cx.average() + ": about " + String.format(Locale.ROOT, "%,.0f", cmp)
                    + " comparisons for n=" + Fmt.num(n) + ". This can take from seconds to minutes.");
            out.println("        Progress is printed every " + cfg.progressIntervalSeconds() + " s; it will run to completion"
                    + (cfg.timeoutSeconds() > 0 ? " unless the explicit " + cfg.timeoutSeconds() + " s timeout is hit." : ".")
                    + " (Ctrl+C stops the whole program.)");
        } else {
            out.println("      - " + name + " ...");
        }

        int runs = cx.quadratic() ? 1 : Math.max(1, cfg.repeats());
        long[] sortTimes = new long[runs];
        long copyNanos = 0;
        RetailRecord[] last = null;
        SortVerifier.Verification ver = null;
        String status = "COMPLETED", detail = "";

        SortContext.ProgressListener listener = (nm, f, el) -> {
            double eta = f > 0.02 ? (el * (1 - f) / f) : Double.NaN;
            out.println(String.format(Locale.ROOT, "        [%s] %5.1f%% | elapsed %s | est. remaining %s",
                    nm, f * 100, Fmt.human(el), Double.isNaN(eta) ? "calculating..." : "~" + Fmt.human((long) eta)));
        };

        for (int r = 0; r < runs; r++) {
            long c0 = System.nanoTime();
            RetailRecord[] work = original.clone(); // fresh unsorted copy; NOT part of sort time
            copyNanos = System.nanoTime() - c0;
            System.gc();                            // reduce GC noise inside the timed region
            SortContext ctx = new SortContext(name, cx.quadratic() ? listener : null,
                    cfg.progressIntervalSeconds() * 1_000_000_000L, token, cfg.timeoutSeconds() * 1_000_000_000L);
            try {
                ctx.begin();
                long s0 = System.nanoTime();
                algo.sort(work, ctx);
                sortTimes[r] = System.nanoTime() - s0;   // <-- the ONLY thing counted as sorting time
            } catch (SortCancelledException ex) {
                status = ex.isTimeout() ? "TIMED_OUT" : "CANCELLED";
                detail = ex.getMessage();
                out.println("        !! " + detail + " - reported as " + status + ", no sorted file written for it.");
                return new AlgorithmResult(name, cx, status, detail, 0, new long[0], 0, 0, copyNanos, 0,
                        System.nanoTime() - stage0, false, false, false, false, "", "", 0, 0);
            }
            ver = SortVerifier.verify(work, original);   // outside the timed region
            last = work;
            if (!ver.ok()) { status = "FAILED_VERIFICATION"; detail = "result is not a correct sort (first violation at index " + ver.firstViolationIndex() + ")"; break; }
        }

        long min = Long.MAX_VALUE, sum = 0; int counted = 0;
        for (long t : sortTimes) if (t > 0) { min = Math.min(min, t); sum += t; counted++; }
        long avg = counted == 0 ? 0 : sum / counted;
        if (counted == 0) min = 0;

        long writeNanos = 0; boolean fileOk = false; String fileDetail = "not written", outFile = "";
        if ("COMPLETED".equals(status)) {
            Path target = cfg.outputDir().resolve("sorted_" + algo.getFileSafeName() + ".csv");
            try {
                writeNanos = SortedCsvWriter.write(target, ds, last);
                outFile = target.toString();
                OutputFileVerifier.FileCheck fc = fileVerifier.verify(target);
                fileOk = fc.ok(); fileDetail = fc.detail();
                if (!fileOk) { status = "FAILED_VERIFICATION"; detail = "output file check failed: " + fc.detail(); }
            } catch (IOException ex) {
                status = "FAILED_VERIFICATION"; detail = "could not write output: " + ex.getMessage();
            }
            if ("COMPLETED".equals(status)) sortedByAlgo.put(name, last);
        }
        long stage = System.nanoTime() - stage0;
        out.println(String.format(Locale.ROOT, "        %s: sort avg %s (min %s over %d run%s) | write %s | verified: %s",
                status, Fmt.human(avg), Fmt.human(min), counted, counted == 1 ? "" : "s", Fmt.human(writeNanos),
                (ver != null && ver.ok() && fileOk) ? "sorted + same records + file re-read OK" : "FAILED"));
        return new AlgorithmResult(name, cx, status, detail, counted, Arrays.copyOf(sortTimes, counted), avg, min,
                copyNanos, writeNanos, stage,
                ver != null && ver.sortedByQuantity(), ver != null && ver.permutationOk(),
                ver != null && ver.stableObserved(), fileOk, fileDetail, outFile,
                ver == null ? 0 : ver.quantityChecksum(), ver == null ? 0 : ver.orderChecksum());
    }

    private static AlgorithmResult skipped(String name, ComplexityInfo cx, String status, String detail) {
        return new AlgorithmResult(name, cx, status, detail, 0, new long[0], 0, 0, 0, 0, 0,
                false, false, false, false, "", "", 0, 0);
    }

    private void warmUp(RetailRecord[] original) {
        int m = Math.min(3000, original.length);
        RetailRecord[] sample = Arrays.copyOf(original, m);
        for (SortingAlgorithm a : cfg.algorithms()) {
            for (int i = 0; i < 3; i++) {
                RetailRecord[] w = sample.clone();
                a.sort(w, SortContext.silent(a.getName()));
            }
        }
    }

    private ScalingRow scalingFor(SortingAlgorithm algo, AlgorithmResult full, RetailRecord[] original) {
        List<Integer> sizes = new ArrayList<>();
        for (int s : SCALING_SIZES) if (s < original.length) sizes.add(s);
        sizes.add(original.length);
        int k = sizes.size();
        int[] ns = new int[k];
        long[] ts = new long[k];
        for (int i = 0; i < k; i++) {
            ns[i] = sizes.get(i);
            if (i == k - 1) { ts[i] = full.minSortNanos(); continue; }
            RetailRecord[] prefix = Arrays.copyOf(original, ns[i]);
            int rep = algo.getComplexity().quadratic() ? 1 : 5;
            long best = Long.MAX_VALUE;
            for (int r = 0; r < rep; r++) {
                RetailRecord[] w = prefix.clone();
                SortContext ctx = new SortContext(algo.getName(), null, 0, token, cfg.timeoutSeconds() * 1_000_000_000L);
                ctx.begin();
                long t0 = System.nanoTime();
                try { algo.sort(w, ctx); } catch (SortCancelledException e) { best = 0; break; }
                best = Math.min(best, System.nanoTime() - t0);
            }
            ts[i] = best;
        }
        double[] local = new double[k - 1];
        for (int i = 0; i < k - 1; i++) {
            local[i] = (ts[i] > 0 && ts[i + 1] > 0)
                    ? Math.log((double) ts[i + 1] / ts[i]) / Math.log((double) ns[i + 1] / ns[i]) : Double.NaN;
        }
        // least-squares slope of ln(time) vs ln(n)
        double sx = 0, sy = 0, sxx = 0, sxy = 0; int c = 0;
        for (int i = 0; i < k; i++) {
            if (ts[i] <= 0) continue;
            double x = Math.log(ns[i]), y = Math.log(ts[i]);
            sx += x; sy += y; sxx += x * x; sxy += x * y; c++;
        }
        double slope = c >= 2 ? (c * sxy - sx * sy) / (c * sxx - sx * sx) : Double.NaN;
        String interp = Double.isNaN(slope) ? "n/a"
                : slope >= 1.7 ? "growth is quadratic - consistent with O(n^2)"
                : slope <= 1.45 ? "growth is close to linear-logarithmic - consistent with O(n log n)"
                : "between O(n log n) and O(n^2)";
        return new ScalingRow(algo.getName(), ns, ts, local, slope, interp);
    }

    private void printDatasetAnalysis(DatasetStats s) {
        out.println("      rows (data records, header excluded): " + Fmt.num(s.rowCount()));
        out.println("      columns: " + s.columnCount() + " " + s.columnNames());
        out.println("      Quantity: min " + s.minQuantity() + ", max " + s.maxQuantity() + ", negatives "
                + Fmt.num(s.negativeCount()) + ", zeros " + s.zeroCount() + ", positives " + Fmt.num(s.positiveCount()));
        out.println("      distinct Quantity values: " + s.distinctQuantities() + " -> " + Fmt.num(s.duplicateRecords())
                + " records share a Quantity with an earlier one (most frequent: " + s.mostFrequentQuantity()
                + " x " + Fmt.num(s.mostFrequentCount()) + ")");
    }

    private static long usedHeap() {
        System.gc();
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    private static Map<String, Object> environment() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("javaVersion", System.getProperty("java.version"));
        m.put("javaVendor", System.getProperty("java.vendor"));
        m.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        m.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        m.put("maxHeapBytes", Runtime.getRuntime().maxMemory());
        return m;
    }
}
