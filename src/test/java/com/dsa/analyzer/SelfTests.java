package com.dsa.analyzer;

import com.dsa.analyzer.benchmark.SortVerifier;
import com.dsa.analyzer.io.CsvParser;
import com.dsa.analyzer.model.RetailRecord;
import com.dsa.analyzer.search.BinarySearch;
import com.dsa.analyzer.search.BinarySearchTree;
import com.dsa.analyzer.search.SearchResult;
import com.dsa.analyzer.sorting.SortContext;
import com.dsa.analyzer.sorting.SortCancelledException;
import com.dsa.analyzer.sorting.CancellationToken;
import com.dsa.analyzer.sorting.SortingAlgorithm;
import com.dsa.analyzer.sorting.SortingAlgorithms;

import java.util.List;
import java.util.Random;

/**
 * Dependency-free self tests (no JUnit needed). Run: java -cp out com.dsa.analyzer.SelfTests
 * Exit code 0 = all passed, 1 = at least one failure. Each check is really executed and counted.
 */
public final class SelfTests {

    private static int passed = 0, failed = 0;

    public static void main(String[] args) {
        testCsvParser();
        testSortsOnEdgeCases();
        testSortsOnRandomData();
        testBinarySearch();
        testBst();
        testCancellation();
        System.out.println();
        System.out.println("SELF-TEST SUMMARY: " + passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ helpers
    private static void check(boolean cond, String name) {
        if (cond) { passed++; } else { failed++; System.out.println("  FAIL: " + name); }
    }

    private static RetailRecord[] make(int... q) {
        RetailRecord[] a = new RetailRecord[q.length];
        for (int i = 0; i < q.length; i++) a[i] = new RetailRecord(i, q[i], "row" + i + "," + q[i]);
        return a;
    }

    private static boolean sortsCorrectly(SortingAlgorithm algo, RetailRecord[] original) {
        RetailRecord[] work = original.clone();
        algo.sort(work, SortContext.silent(algo.getName()));
        return SortVerifier.verify(work, original).ok();
    }

    // ------------------------------------------------------------------ tests
    private static void testCsvParser() {
        System.out.println("CSV parser");
        List<String> f = CsvParser.splitFields("536365,85123A,\"HEART, WHITE \"\"XL\"\"\",6,12/1/2010 8:26,2.55,,United Kingdom");
        check(f.size() == 8, "8 fields incl. quoted comma and empty CustomerID");
        check(f.get(2).equals("HEART, WHITE \"XL\""), "quoted comma + doubled quote decoded");
        check(f.get(6).isEmpty(), "empty field preserved");
        check(CsvParser.scan("a,\"unfinished", null), "detects open quote (multi-line record)");
        check(!CsvParser.scan("a,\"done\"", null), "closed quote detected");
        check(CsvParser.splitFields("a,5\" nail,c").size() == 3, "mid-field quote is literal");
    }

    private static void testSortsOnEdgeCases() {
        System.out.println("Sorting edge cases (all six algorithms)");
        int[][] cases = {
                {}, {5}, {2, 1}, {1, 2}, {7, 7, 7, 7, 7},
                {1, 2, 3, 4, 5, 6, 7, 8}, {8, 7, 6, 5, 4, 3, 2, 1},
                {-3, -1, -2, 0, 5, -5, 2}, {0, -1, 0, -1, 0, -1},
                {Integer.MAX_VALUE, Integer.MIN_VALUE, 0, -1, 1},          // overflow-safe comparisons
                {3, 1, 2, 3, 1, 2, 3, 1, 2},
        };
        for (SortingAlgorithm algo : SortingAlgorithms.all()) {
            boolean all = true;
            for (int[] c : cases) all &= sortsCorrectly(algo, make(c));
            check(all, algo.getName() + " handles empty/single/equal/sorted/reversed/negative/extreme values");
        }
    }

    private static void testSortsOnRandomData() {
        System.out.println("Sorting random + duplicate-heavy data (3,000 records, seeded)");
        Random rnd = new Random(12345);
        int n = 3000;
        int[] wide = new int[n], dupes = new int[n], negs = new int[n], organ = new int[n];
        for (int i = 0; i < n; i++) {
            wide[i] = rnd.nextInt(2_000_001) - 1_000_000;
            dupes[i] = rnd.nextInt(7) - 2;           // only 7 distinct values, like the real dataset
            negs[i] = -rnd.nextInt(500);
            organ[i] = i < n / 2 ? i : n - i;        // ascending then descending
        }
        for (SortingAlgorithm algo : SortingAlgorithms.all()) {
            check(sortsCorrectly(algo, make(wide)),  algo.getName() + " random wide range");
            check(sortsCorrectly(algo, make(dupes)), algo.getName() + " heavy duplicates");
            check(sortsCorrectly(algo, make(negs)),  algo.getName() + " all negative");
            check(sortsCorrectly(algo, make(organ)), algo.getName() + " organ-pipe pattern");
        }
        // stability claims
        for (SortingAlgorithm algo : SortingAlgorithms.all()) {
            RetailRecord[] orig = make(dupes);
            RetailRecord[] w = orig.clone();
            algo.sort(w, SortContext.silent(algo.getName()));
            boolean stable = SortVerifier.verify(w, orig).stableObserved();
            if (algo.getComplexity().stable()) check(stable, algo.getName() + " is declared stable and IS stable");
        }
        // Quick Sort must survive a large already-sorted and all-equal input without blowing the stack
        RetailRecord[] big = new RetailRecord[200_000];
        for (int i = 0; i < big.length; i++) big[i] = new RetailRecord(i, i, "x");
        SortingAlgorithm quick = SortingAlgorithms.byKey("quick");
        check(sortsCorrectly(quick, big), "Quick Sort 200,000 already-sorted records (no O(n^2) / stack overflow)");
        for (int i = 0; i < big.length; i++) big[i] = new RetailRecord(i, 42, "x");
        check(sortsCorrectly(quick, big), "Quick Sort 200,000 equal records");
    }

    private static void testBinarySearch() {
        System.out.println("Binary Search");
        RetailRecord[] s = make(-5, -5, -1, 0, 3, 3, 3, 3, 9);
        SearchResult r = BinarySearch.search(s, 3);
        check(r.found() && r.matchCount() == 4 && r.firstPosition() == 4 && r.lastPosition() == 7, "duplicate range 3 -> [4..7]");
        r = BinarySearch.search(s, -5);
        check(r.found() && r.matchCount() == 2 && r.firstPosition() == 0 && r.lastPosition() == 1, "negative duplicates at start");
        check(BinarySearch.search(s, 9).matchCount() == 1, "last element");
        check(!BinarySearch.search(s, 4).found(), "absent inside range");
        check(!BinarySearch.search(s, 100).found() && !BinarySearch.search(s, -100).found(), "absent outside range");
        check(!BinarySearch.search(make(), 1).found(), "empty array");
        check(BinarySearch.findIndex(s, 0) == 3, "findIndex unique key");
        check(BinarySearch.lowerBound(s, 3) == 4 && BinarySearch.upperBound(s, 3) == 8, "lower/upper bound");
    }

    private static void testBst() {
        System.out.println("Binary Search Tree");
        RetailRecord[] a = make(5, 3, 8, 3, -2, 5, 5, 10, -7);
        BinarySearchTree t = BinarySearchTree.build(a);
        check(t.getRecordCount() == 9 && t.getDistinctKeys() == 6, "9 records, 6 distinct keys");
        SearchResult r = t.search(5);
        check(r.found() && r.matchCount() == 3, "duplicate key 5 holds 3 records");
        check(r.firstRecordRaw().startsWith("row0,"), "first match is the earliest original record");
        check(t.search(-7).found() && t.search(-2).matchCount() == 1, "negative keys");
        check(!t.search(4).found() && !t.search(99).found(), "absent keys");
        int[] keys = t.inOrderKeys();
        boolean inc = true;
        for (int i = 1; i < keys.length; i++) if (keys[i - 1] >= keys[i]) inc = false;
        check(inc && keys.length == 6, "in-order traversal strictly increasing");
        check(!BinarySearchTree.build(make()).search(1).found(), "empty tree");

        // worst-case shape: DISTINCT keys inserted in sorted order = a chain as deep as the key count
        RetailRecord[] chain = new RetailRecord[100_000];
        for (int i = 0; i < chain.length; i++) chain[i] = new RetailRecord(i, i - 50_000, "c");
        long t0 = System.nanoTime();
        BinarySearchTree deg = BinarySearchTree.build(sampleChain(chain));
        check(deg.height() == 20_000, "degenerate chain height computed iteratively (20,000 nodes)");
        check(deg.search(-50_000 + 19_999).found(), "search in degenerate chain, no stack overflow");
        System.out.println("  (degenerate chain test took " + (System.nanoTime() - t0) / 1_000_000 + " ms)");
    }

    /** First 20,000 sorted keys -> 20,000-deep chain; insertion is O(n^2) there, so keep it modest. */
    private static RetailRecord[] sampleChain(RetailRecord[] chain) {
        RetailRecord[] r = new RetailRecord[20_000];
        System.arraycopy(chain, 0, r, 0, r.length);
        return r;
    }

    private static void testCancellation() {
        System.out.println("Explicit cancellation / timeout is reported, never silent");
        CancellationToken tok = new CancellationToken();
        tok.cancel();
        SortContext ctx = new SortContext("Bubble Sort", null, 0, tok, 0);
        ctx.begin();
        RetailRecord[] rev = new RetailRecord[2000];
        for (int i = 0; i < rev.length; i++) rev[i] = new RetailRecord(i, rev.length - i, "x");
        boolean thrown = false;
        try { SortingAlgorithms.byKey("bubble").sort(rev, ctx); }
        catch (SortCancelledException e) { thrown = !e.isTimeout(); }
        check(thrown, "cancelled token stops Bubble Sort with SortCancelledException");

        SortContext timeoutCtx = new SortContext("Selection Sort", null, 0, new CancellationToken(), 1); // 1 ns
        timeoutCtx.begin();
        boolean timedOut = false;
        try { SortingAlgorithms.byKey("selection").sort(rev, timeoutCtx); }
        catch (SortCancelledException e) { timedOut = e.isTimeout(); }
        check(timedOut, "1 ns timeout stops Selection Sort with a timeout exception");
    }
}
