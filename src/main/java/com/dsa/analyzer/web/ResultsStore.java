package com.dsa.analyzer.web;

import com.dsa.analyzer.benchmark.*;
import com.dsa.analyzer.sorting.ComplexityInfo;
import com.dsa.analyzer.sorting.SortingAlgorithm;
import com.dsa.analyzer.sorting.SortingAlgorithms;
import com.dsa.analyzer.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * benchmark_results.json is the single source of truth, whether it was written by run.bat or by the
 * dashboard. When one algorithm is run from the dashboard, the earlier measurements of the others are
 * read back from that file and merged, so a single run never wipes the rest of the table.
 */
final class ResultsStore {

    private ResultsStore() { }

    /** @return the parsed results file if it exists and belongs to this dataset, else null */
    @SuppressWarnings("unchecked")
    static Map<String, Object> load(Path dir, long rows, long fileSize) {
        try {
            Path f = dir.resolve("benchmark_results.json");
            if (!Files.isRegularFile(f)) return null;
            Map<String, Object> m = (Map<String, Object>) JsonReader.parse(Files.readString(f, StandardCharsets.UTF_8));
            Map<String, Object> ds = (Map<String, Object>) m.get("dataset");
            if (num(ds.get("rows")) != rows || num(ds.get("fileSizeBytes")) != fileSize) return null;
            return m;
        } catch (IOException | RuntimeException e) {
            return null; // unreadable or half-written: treated as "no results", never guessed
        }
    }

    /**
     * Merges a fresh report into what is on disk and writes the three report files.
     * A cancelled or failed attempt never replaces an earlier successful measurement.
     */
    @SuppressWarnings("unchecked")
    static void save(Path dir, BenchmarkReport fresh) throws IOException {
        Map<String, AlgorithmResult> results = new HashMap<>();
        Map<String, ScalingRow> scaling = new HashMap<>();
        Map<String, Object> measuredAt = new LinkedHashMap<>();

        Map<String, Object> old = load(dir, fresh.stats().rowCount(), fresh.stats().fileSizeBytes());
        if (old != null) {
            Map<String, Object> extra = (Map<String, Object>) old.get("dashboard");
            Map<String, Object> times = extra == null ? Map.of() : (Map<String, Object>) extra.get("measuredAt");
            for (Object o : (List<Object>) old.get("algorithms")) {
                AlgorithmResult a = result((Map<String, Object>) o);
                results.put(a.name(), a);
                measuredAt.put(a.name(), times.getOrDefault(a.name(), old.get("generatedAt")));
            }
            for (Object o : (List<Object>) old.get("scaling")) {
                ScalingRow row = scalingRow((Map<String, Object>) o);
                scaling.put(row.algorithm(), row);
            }
        }
        for (AlgorithmResult a : fresh.results()) {
            AlgorithmResult before = results.get(a.name());
            if (!a.completed() && before != null && before.completed()) continue;
            results.put(a.name(), a);
            measuredAt.put(a.name(), fresh.generatedAt());
            scaling.remove(a.name());
        }
        for (ScalingRow row : fresh.scaling()) scaling.put(row.algorithm(), row);

        List<AlgorithmResult> merged = new ArrayList<>();
        List<ScalingRow> rows = new ArrayList<>();
        Map<String, Object> times = new LinkedHashMap<>();
        boolean allSame = true, stableSame = true;
        for (SortingAlgorithm algo : SortingAlgorithms.all()) { // canonical order, no sorting needed
            AlgorithmResult a = results.get(algo.getName());
            if (a == null) continue;
            merged.add(a);
            times.put(a.name(), measuredAt.get(a.name()));
            if (scaling.containsKey(a.name())) rows.add(scaling.get(a.name()));
            // Every correct permutation sorted by Quantity has the same Quantity sequence, and every
            // stable one has the same record order, so the per-algorithm checks imply the cross-checks.
            if (a.completed()) {
                allSame &= a.sortedByQuantity() && a.permutationOk();
                if (a.complexity().stable()) stableSame &= a.stableObserved();
            }
        }

        BenchmarkReport out = new BenchmarkReport(fresh.generatedAt(), fresh.environment(), fresh.config(),
                fresh.stats(), fresh.readNanos(), fresh.analysisNanos(), fresh.heapUsedAfterLoadBytes(),
                fresh.heapUsedAtEndBytes(), merged, allSame, stableSame, fresh.search(), rows, fresh.totalWallNanos());
        ReportWriter.writeAll(out, dir);

        StringBuilder note = new StringBuilder("\nDASHBOARD NOTE: algorithms can be run one at a time. "
                + "Read, search and TOTAL times above belong to the latest run only.\n");
        times.forEach((name, at) -> note.append("   ").append(name).append(" measured at ").append(at).append('\n'));
        Files.writeString(dir.resolve("benchmark_report.txt"), note, StandardCharsets.UTF_8, StandardOpenOption.APPEND);

        Map<String, Object> json = ReportWriter.toMap(out);
        json.put("dashboard", Map.of("measuredAt", times));
        Files.writeString(dir.resolve("benchmark_results.json"), Json.toJson(json), StandardCharsets.UTF_8);
    }

    private static long num(Object o) { return o == null ? 0 : ((Number) o).longValue(); }

    private static boolean flag(Object o) { return Boolean.TRUE.equals(o); }

    @SuppressWarnings("unchecked")
    private static AlgorithmResult result(Map<String, Object> x) {
        Map<String, Object> c = (Map<String, Object>) x.get("complexity");
        String average = (String) c.get("average");
        ComplexityInfo cx = new ComplexityInfo((String) c.get("best"), average, (String) c.get("worst"),
                (String) c.get("space"), flag(c.get("stable")), flag(c.get("inPlace")), "O(n^2)".equals(average));
        long[] runs = ((List<Object>) x.get("sortRunsNanos")).stream().mapToLong(ResultsStore::num).toArray();
        return new AlgorithmResult((String) x.get("name"), cx, (String) x.get("status"), (String) x.get("statusDetail"),
                (int) num(x.get("runs")), runs, num(x.get("avgSortNanos")), num(x.get("minSortNanos")),
                num(x.get("copyNanos")), num(x.get("writeNanos")), num(x.get("stageWallNanos")),
                flag(x.get("sortedByQuantity")), flag(x.get("permutationOk")), flag(x.get("stableObserved")),
                flag(x.get("fileVerified")), "", (String) x.get("outputFile"), 0, 0);
    }

    @SuppressWarnings("unchecked")
    private static ScalingRow scalingRow(Map<String, Object> x) {
        List<Object> pts = (List<Object>) x.get("points");
        int[] n = new int[pts.size()];
        long[] t = new long[pts.size()];
        for (int i = 0; i < n.length; i++) {
            Map<String, Object> p = (Map<String, Object>) pts.get(i);
            n[i] = (int) num(p.get("n"));
            t[i] = num(p.get("nanos"));
        }
        double[] local = new double[Math.max(0, n.length - 1)]; // not part of any report
        Object k = x.get("fittedExponent");
        return new ScalingRow((String) x.get("algorithm"), n, t, local,
                k == null ? Double.NaN : ((Number) k).doubleValue(), (String) x.get("interpretation"));
    }
}
