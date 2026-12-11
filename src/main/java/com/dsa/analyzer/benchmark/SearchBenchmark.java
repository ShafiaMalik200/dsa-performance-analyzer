package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.model.DatasetStats;
import com.dsa.analyzer.model.RetailRecord;
import com.dsa.analyzer.search.BinarySearch;
import com.dsa.analyzer.search.BinarySearchTree;
import com.dsa.analyzer.search.SearchResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runs Binary Search (on the sorted array) and BST search (tree built from original order). */
public final class SearchBenchmark {

    private static volatile long sink; // defeats dead-code elimination in the timing loops

    private SearchBenchmark() { }

    public static SearchReport run(String sortedSource, RetailRecord[] sorted, RetailRecord[] original,
                                   DatasetStats stats, int reps) {
        long t0 = System.nanoTime();
        BinarySearchTree bst = BinarySearchTree.build(original);
        long buildNanos = System.nanoTime() - t0;

        // ---- correctness: BST vs binary search on EVERY distinct key ----
        int[] keys = bst.inOrderKeys();
        boolean strictlyIncreasing = true;
        for (int i = 1; i < keys.length; i++) if (keys[i - 1] >= keys[i]) strictlyIncreasing = false;
        boolean cross = strictlyIncreasing && keys.length == stats.distinctQuantities()
                && bst.getRecordCount() == sorted.length;
        long total = 0;
        for (int k : keys) {
            SearchResult b = BinarySearch.search(sorted, k);
            SearchResult s = bst.search(k);
            total += b.matchCount();
            boolean rangeOk = b.found() && b.matchCount() == s.matchCount()
                    && sorted[b.firstPosition()].getQuantity() == k && sorted[b.lastPosition()].getQuantity() == k
                    && (b.firstPosition() == 0 || sorted[b.firstPosition() - 1].getQuantity() < k)
                    && (b.lastPosition() == sorted.length - 1 || sorted[b.lastPosition() + 1].getQuantity() > k);
            if (!rangeOk) cross = false;
        }
        if (total != sorted.length) cross = false;

        // ---- query set ----
        Map<String, Integer> q = new LinkedHashMap<>();
        q.put("most frequent Quantity", stats.mostFrequentQuantity());
        q.put("minimum Quantity", stats.minQuantity());
        q.put("maximum Quantity", stats.maxQuantity());
        q.put("negative Quantity (-1 or min)", bst.find(-1) != null ? -1 : stats.minQuantity());
        q.put("middle element of sorted array", sorted[sorted.length / 2].getQuantity());
        q.put("absent, inside range (0)", 0);
        q.put("absent, above max", stats.maxQuantity() + 1);
        q.put("absent, below min", stats.minQuantity() - 1);

        List<SearchReport.Row> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : q.entrySet()) {
            int key = e.getValue();
            SearchResult cb = BinarySearch.search(sorted, key); // single, first-contact measurement
            SearchResult cs = bst.search(key);
            double bAvg = avgBinary(sorted, key, reps);
            double sAvg = avgBst(bst, key, reps);
            rows.add(new SearchReport.Row(e.getKey(), key, cb, cs, bAvg, sAvg));
        }
        return new SearchReport(sortedSource, buildNanos, bst.getRecordCount(), bst.getDistinctKeys(),
                bst.height(), strictlyIncreasing, keys.length, cross, reps, rows);
    }

    private static double avgBinary(RetailRecord[] a, int key, int reps) {
        long acc = 0;
        for (int i = 0; i < reps / 10; i++) acc += BinarySearch.findIndex(a, key); // warm-up
        long t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) acc += BinarySearch.findIndex(a, key);
        long el = System.nanoTime() - t0;
        sink += acc;
        return (double) el / reps;
    }

    private static double avgBst(BinarySearchTree t, int key, int reps) {
        long acc = 0;
        for (int i = 0; i < reps / 10; i++) { var l = t.find(key); acc += l == null ? -1 : l.size(); }
        long t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) { var l = t.find(key); acc += l == null ? -1 : l.size(); }
        long el = System.nanoTime() - t0;
        sink += acc;
        return (double) el / reps;
    }
}
