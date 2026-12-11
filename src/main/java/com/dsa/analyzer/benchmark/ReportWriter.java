package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.model.DatasetStats;
import com.dsa.analyzer.search.SearchResult;
import com.dsa.analyzer.util.Fmt;
import com.dsa.analyzer.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Turns a BenchmarkReport into a text report, a JSON file and a CSV timing table. */
public final class ReportWriter {

    private ReportWriter() { }

    public static void writeAll(BenchmarkReport r, Path dir) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("benchmark_report.txt"), textReport(r), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("benchmark_results.json"), Json.toJson(toMap(r)), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("timing_results.csv"), timingCsv(r), StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------- text
    public static String textReport(BenchmarkReport r) {
        StringBuilder sb = new StringBuilder();
        Formatter f = new Formatter(sb, Locale.ROOT);
        DatasetStats s = r.stats();
        String bar = "=".repeat(118);

        sb.append(bar).append("\nDSA PERFORMANCE ANALYZER - BACKEND BENCHMARK REPORT\n").append(bar).append('\n');
        sb.append("Generated : ").append(r.generatedAt()).append('\n');
        sb.append("Java      : ").append(r.environment().get("javaVersion")).append(" (").append(r.environment().get("javaVendor")).append(")\n");
        sb.append("Machine   : ").append(r.environment().get("os")).append(", ").append(r.environment().get("availableProcessors"))
                .append(" CPU(s), max heap ").append(Fmt.mb((Long) r.environment().get("maxHeapBytes"))).append('\n');
        sb.append("Input     : ").append(r.config().input()).append(" (").append(Fmt.mb(s.fileSizeBytes())).append(")\n\n");

        sb.append("1. DATASET ANALYSIS\n");
        sb.append("   Data records (header excluded) : ").append(Fmt.num(s.rowCount())).append('\n');
        sb.append("   Columns                        : ").append(s.columnCount()).append(" ").append(s.columnNames()).append('\n');
        sb.append("   Quantity (sort/search key)     : min ").append(s.minQuantity()).append(", max ").append(s.maxQuantity())
                .append(" | negative ").append(Fmt.num(s.negativeCount())).append(", zero ").append(s.zeroCount())
                .append(", positive ").append(Fmt.num(s.positiveCount())).append('\n');
        sb.append("   Duplicates                     : ").append(s.distinctQuantities()).append(" distinct values; ")
                .append(Fmt.num(s.duplicateRecords())).append(" records repeat an existing Quantity; most frequent = ")
                .append(s.mostFrequentQuantity()).append(" (").append(Fmt.num(s.mostFrequentCount())).append(" records)\n\n");

        sb.append("2. TIME BREAKDOWN (reading, sorting and writing are measured separately, System.nanoTime())\n");
        sb.append("   File read + parse : ").append(Fmt.human(r.readNanos())).append('\n');
        sb.append("   Dataset analysis  : ").append(Fmt.human(r.analysisNanos())).append('\n');
        long sortSum = 0, writeSum = 0;
        for (AlgorithmResult a : r.results()) { sortSum += a.completed() ? a.avgSortNanos() : 0; writeSum += a.writeNanos(); }
        sb.append("   Sorting, sum of average sort times  : ").append(Fmt.human(sortSum)).append('\n');
        sb.append("   Writing sorted CSV files, sum       : ").append(Fmt.human(writeSum)).append('\n');
        sb.append("   TOTAL wall-clock processing time of the run : ").append(Fmt.human(r.totalWallNanos()))
                .append("  (includes copies, verification, search, scaling tests, GC)\n");
        sb.append("   Heap in use: ").append(Fmt.mb(r.heapUsedAfterLoadBytes())).append(" after loading, ")
                .append(Fmt.mb(r.heapUsedAtEndBytes())).append(" at end (approximate)\n\n");

        sb.append("3. SORTING RESULTS (Quantity ascending)\n");
        f.format("   %-15s %-10s %4s %14s %14s %12s %14s %-6s %-6s %-7s %-6s%n", "Algorithm", "Status", "Runs",
                "Avg sort", "Min sort", "Write CSV", "Stage total", "Sorted", "Perm.", "Stable", "File");
        for (AlgorithmResult a : r.results()) {
            if (!a.completed()) {
                f.format("   %-15s %-10s  %s%n", a.name(), a.status(), a.statusDetail());
                continue;
            }
            f.format("   %-15s %-10s %4d %14s %14s %12s %14s %-6s %-6s %-7s %-6s%n", a.name(), a.status(), a.runs(),
                    Fmt.human(a.avgSortNanos()), Fmt.human(a.minSortNanos()), Fmt.human(a.writeNanos()),
                    Fmt.human(a.stageWallNanos()), yn(a.sortedByQuantity()), yn(a.permutationOk()),
                    yn(a.stableObserved()), yn(a.fileVerified()));
        }
        sb.append("   Sorted = Quantity non-decreasing | Perm. = exactly the original records, none lost/duplicated/changed\n");
        sb.append("   Stable = equal-Quantity records kept original order (observed) | File = CSV re-read from disk and checked\n");
        sb.append("   Quantity sequences identical across all completed algorithms : ").append(yn(r.allQuantitySequencesIdentical())).append('\n');
        sb.append("   Stable algorithms produce the identical full record order    : ").append(yn(r.stableSortsIdentical())).append("\n\n");

        sb.append("   Speed relative to the fastest completed algorithm (by average sort time):\n");
        long fastest = Long.MAX_VALUE;
        for (AlgorithmResult a : r.results()) if (a.completed() && a.avgSortNanos() > 0) fastest = Math.min(fastest, a.avgSortNanos());
        List<AlgorithmResult> ranked = new ArrayList<>();
        for (AlgorithmResult a : r.results()) if (a.completed()) ranked.add(a);
        // order the (at most 6) rows by hand - no built-in sort anywhere in this project
        for (int i = 1; i < ranked.size(); i++) {
            AlgorithmResult key = ranked.get(i);
            int j = i - 1;
            while (j >= 0 && ranked.get(j).avgSortNanos() > key.avgSortNanos()) { ranked.set(j + 1, ranked.get(j)); j--; }
            ranked.set(j + 1, key);
        }
        int rank = 1;
        for (AlgorithmResult a : ranked) {
            f.format("   %d. %-15s %14s   x%,.1f%n", rank++, a.name(), Fmt.human(a.avgSortNanos()),
                    fastest == Long.MAX_VALUE ? 0 : (double) a.avgSortNanos() / fastest);
        }
        sb.append('\n');

        sb.append("4. COMPLEXITY COMPARISON\n");
        f.format("   %-15s %-11s %-11s %-11s %-9s %-7s %-9s %-16s%n", "Algorithm", "Best", "Average", "Worst", "Space",
                "Stable", "In-place", "Measured exponent");
        Map<String, ScalingRow> sc = new HashMap<>();
        for (ScalingRow row : r.scaling()) sc.put(row.algorithm(), row);
        for (AlgorithmResult a : r.results()) {
            var c = a.complexity();
            ScalingRow row = sc.get(a.name());
            String ex = row == null || Double.isNaN(row.fittedExponent()) ? "-" : String.format(Locale.ROOT, "%.2f", row.fittedExponent());
            f.format("   %-15s %-11s %-11s %-11s %-9s %-7s %-9s %-16s%n", a.name(), c.best(), c.average(), c.worst(),
                    c.space(), yn(c.stable()), yn(c.inPlace()), ex);
        }
        if (!r.scaling().isEmpty()) {
            sb.append("\n   Empirical growth (best-of-run sort time in ms by input size; exponent k from time ~ n^k):\n");
            for (ScalingRow row : r.scaling()) {
                StringBuilder line = new StringBuilder();
                for (int i = 0; i < row.sizes().length; i++)
                    line.append(String.format(Locale.ROOT, "n=%,d: %.3f ms   ", row.sizes()[i], row.nanos()[i] / 1e6));
                f.format("   %-15s %s%n", row.algorithm(), line);
                f.format("   %-15s fitted k = %.2f -> %s%n", "", row.fittedExponent(), row.interpretation());
            }
            sb.append("   (O(n log n) shows k slightly above 1; O(n^2) shows k near 2. Small sizes are noisy.)\n");
        }
        sb.append('\n');

        sb.append("5. SEARCH RESULTS\n");
        SearchReport sr = r.search();
        if (sr == null) {
            sb.append("   not run (no sorted array available)\n");
        } else {
            sb.append("   Binary Search runs on the output of ").append(sr.sortedSourceAlgorithm()).append(".\n");
            f.format("   BST: built from the ORIGINAL order in %s | %s records | %d distinct keys (one node per key) | height %d%n",
                    Fmt.human(sr.bstBuildNanos()), Fmt.num(sr.bstRecords()), sr.bstDistinctKeys(), sr.bstHeight());
            f.format("   Correctness: in-order keys strictly increasing: %s | BST vs Binary Search agree on all %d keys (counts + first/last positions): %s%n",
                    yn(sr.inOrderStrictlyIncreasing()), sr.crossCheckKeys(), yn(sr.crossCheckPassed()));
            sb.append("   'cold' = one single timed call; 'avg' = mean over ").append(Fmt.num(sr.repetitions())).append(" repeated calls.\n");
            f.format("   %-31s %8s %-5s %8s | %-14s %5s %10s %11s | %-14s %5s %10s %11s%n", "Query", "Key", "Found", "Matches",
                    "Binary: cmp", "+rng", "cold ns", "avg ns", "BST: cmp", "", "cold ns", "avg ns");
            for (SearchReport.Row row : sr.rows()) {
                SearchResult b = row.binary(), t = row.bst();
                f.format("   %-31s %8d %-5s %8d | %-14d %5d %10d %11.1f | %-14d %5s %10d %11.1f%n", row.label(), row.key(),
                        yn(b.found()), b.matchCount(), b.comparisons(), b.rangeComparisons(), b.nanos(), row.binaryAvgNanos(),
                        t.comparisons(), "", t.nanos(), row.bstAvgNanos());
            }
            sb.append("   Theory: Binary Search O(log n) on the sorted array (n=").append(Fmt.num(s.rowCount()))
                    .append("); BST search O(h), h = tree height (O(log k) balanced, O(k) degenerate, k = distinct keys).\n");
        }
        sb.append('\n').append(bar).append('\n');
        return sb.toString();
    }

    private static String yn(boolean b) { return b ? "YES" : "NO"; }

    // ---------------------------------------------------------------- csv
    public static String timingCsv(BenchmarkReport r) {
        StringBuilder sb = new StringBuilder();
        sb.append("algorithm,status,runs,avg_sort_ns,min_sort_ns,avg_sort_ms,write_ns,copy_ns,stage_total_ns,")
          .append("sorted,permutation_ok,stable_observed,file_verified,best,average,worst,space,output_file\n");
        for (AlgorithmResult a : r.results()) {
            var c = a.complexity();
            sb.append(String.join(",", a.name(), a.status(), String.valueOf(a.runs()), String.valueOf(a.avgSortNanos()),
                    String.valueOf(a.minSortNanos()), String.format(Locale.ROOT, "%.3f", a.avgSortNanos() / 1e6),
                    String.valueOf(a.writeNanos()), String.valueOf(a.copyNanos()), String.valueOf(a.stageWallNanos()),
                    String.valueOf(a.sortedByQuantity()), String.valueOf(a.permutationOk()),
                    String.valueOf(a.stableObserved()), String.valueOf(a.fileVerified()),
                    c.best(), c.average(), c.worst(), c.space(), "\"" + a.outputFile() + "\"")).append('\n');
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- json
    public static Map<String, Object> toMap(BenchmarkReport r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("generatedAt", r.generatedAt());
        m.put("environment", r.environment());
        DatasetStats s = r.stats();
        Map<String, Object> ds = new LinkedHashMap<>();
        ds.put("rows", s.rowCount()); ds.put("columns", s.columnCount()); ds.put("columnNames", s.columnNames());
        ds.put("minQuantity", s.minQuantity()); ds.put("maxQuantity", s.maxQuantity());
        ds.put("negativeCount", s.negativeCount()); ds.put("zeroCount", s.zeroCount()); ds.put("positiveCount", s.positiveCount());
        ds.put("distinctQuantities", s.distinctQuantities()); ds.put("duplicateRecords", s.duplicateRecords());
        ds.put("mostFrequentQuantity", s.mostFrequentQuantity()); ds.put("mostFrequentCount", s.mostFrequentCount());
        ds.put("fileSizeBytes", s.fileSizeBytes());
        m.put("dataset", ds);

        Map<String, Object> t = new LinkedHashMap<>();
        t.put("readNanos", r.readNanos()); t.put("analysisNanos", r.analysisNanos());
        t.put("totalWallNanos", r.totalWallNanos());
        t.put("heapUsedAfterLoadBytes", r.heapUsedAfterLoadBytes()); t.put("heapUsedAtEndBytes", r.heapUsedAtEndBytes());
        m.put("timing", t);

        List<Object> algos = new ArrayList<>();
        for (AlgorithmResult a : r.results()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("name", a.name()); x.put("status", a.status()); x.put("statusDetail", a.statusDetail());
            x.put("runs", a.runs()); x.put("sortRunsNanos", a.sortRunsNanos());
            x.put("avgSortNanos", a.avgSortNanos()); x.put("minSortNanos", a.minSortNanos());
            x.put("copyNanos", a.copyNanos()); x.put("writeNanos", a.writeNanos()); x.put("stageWallNanos", a.stageWallNanos());
            x.put("sortedByQuantity", a.sortedByQuantity()); x.put("permutationOk", a.permutationOk());
            x.put("stableObserved", a.stableObserved()); x.put("fileVerified", a.fileVerified());
            x.put("outputFile", a.outputFile());
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("best", a.complexity().best()); c.put("average", a.complexity().average());
            c.put("worst", a.complexity().worst()); c.put("space", a.complexity().space());
            c.put("stable", a.complexity().stable()); c.put("inPlace", a.complexity().inPlace());
            x.put("complexity", c);
            algos.add(x);
        }
        m.put("algorithms", algos);
        m.put("allQuantitySequencesIdentical", r.allQuantitySequencesIdentical());
        m.put("stableSortsIdentical", r.stableSortsIdentical());

        List<Object> scaling = new ArrayList<>();
        for (ScalingRow row : r.scaling()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("algorithm", row.algorithm());
            List<Object> pts = new ArrayList<>();
            for (int i = 0; i < row.sizes().length; i++) {
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("n", row.sizes()[i]); p.put("nanos", row.nanos()[i]);
                pts.add(p);
            }
            x.put("points", pts); x.put("fittedExponent", row.fittedExponent()); x.put("interpretation", row.interpretation());
            scaling.add(x);
        }
        m.put("scaling", scaling);

        SearchReport sr = r.search();
        if (sr != null) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("binarySearchRanOn", sr.sortedSourceAlgorithm()); x.put("bstBuildNanos", sr.bstBuildNanos());
            x.put("bstRecords", sr.bstRecords()); x.put("bstDistinctKeys", sr.bstDistinctKeys()); x.put("bstHeight", sr.bstHeight());
            x.put("inOrderStrictlyIncreasing", sr.inOrderStrictlyIncreasing());
            x.put("crossCheckKeys", sr.crossCheckKeys()); x.put("crossCheckPassed", sr.crossCheckPassed());
            x.put("repetitions", sr.repetitions());
            List<Object> rows = new ArrayList<>();
            for (SearchReport.Row row : sr.rows()) {
                Map<String, Object> q = new LinkedHashMap<>();
                q.put("query", row.label()); q.put("key", row.key());
                q.put("found", row.binary().found()); q.put("matchCount", row.binary().matchCount());
                q.put("firstPosition", row.binary().firstPosition()); q.put("lastPosition", row.binary().lastPosition());
                q.put("binaryComparisons", row.binary().comparisons()); q.put("binaryRangeComparisons", row.binary().rangeComparisons());
                q.put("binaryColdNanos", row.binary().nanos()); q.put("binaryAvgNanos", row.binaryAvgNanos());
                q.put("bstComparisons", row.bst().comparisons()); q.put("bstColdNanos", row.bst().nanos());
                q.put("bstAvgNanos", row.bstAvgNanos());
                q.put("firstRecord", row.binary().firstRecordRaw());
                rows.add(q);
            }
            x.put("queries", rows);
            m.put("search", x);
        }
        return m;
    }
}
