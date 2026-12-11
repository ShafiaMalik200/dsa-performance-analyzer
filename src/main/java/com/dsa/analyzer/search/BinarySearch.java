package com.dsa.analyzer.search;

import com.dsa.analyzer.model.RetailRecord;

/** Iterative Binary Search on an array already sorted by Quantity (ascending). */
public final class BinarySearch {

    private BinarySearch() { }

    /** Classic search: index of ANY record with this Quantity, or -1. No timing overhead. */
    public static int findIndex(RetailRecord[] sorted, int key) {
        int lo = 0, hi = sorted.length - 1;
        while (lo <= hi) {
            int mid = lo + ((hi - lo) >>> 1); // overflow-safe
            int q = sorted[mid].getQuantity();
            if (q == key) return mid;
            if (q < key) lo = mid + 1; else hi = mid - 1;
        }
        return -1;
    }

    /** Index of the first element with Quantity >= key (sorted.length if none). */
    public static int lowerBound(RetailRecord[] sorted, int key) {
        int lo = 0, hi = sorted.length;
        while (lo < hi) {
            int mid = lo + ((hi - lo) >>> 1);
            if (sorted[mid].getQuantity() < key) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    /** Index of the first element with Quantity > key (sorted.length if none). */
    public static int upperBound(RetailRecord[] sorted, int key) {
        int lo = 0, hi = sorted.length;
        while (lo < hi) {
            int mid = lo + ((hi - lo) >>> 1);
            if (sorted[mid].getQuantity() <= key) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    /** Full search with comparison counting, duplicate range (first..last) and nanoTime timing. */
    public static SearchResult search(RetailRecord[] sorted, int key) {
        long t0 = System.nanoTime();

        long comparisons = 0;
        int lo = 0, hi = sorted.length - 1, hit = -1;
        while (lo <= hi) {
            int mid = lo + ((hi - lo) >>> 1);
            int q = sorted[mid].getQuantity();
            comparisons++;
            if (q == key) { hit = mid; break; }
            if (q < key) lo = mid + 1; else hi = mid - 1;
        }

        int first = -1, last = -1, count = 0;
        long rangeCmp = 0;
        if (hit >= 0) {
            // lower bound / upper bound, counting the probes
            int l = 0, h = sorted.length;
            while (l < h) {
                int mid = l + ((h - l) >>> 1);
                rangeCmp++;
                if (sorted[mid].getQuantity() < key) l = mid + 1; else h = mid;
            }
            first = l;
            l = first; h = sorted.length;
            while (l < h) {
                int mid = l + ((h - l) >>> 1);
                rangeCmp++;
                if (sorted[mid].getQuantity() <= key) l = mid + 1; else h = mid;
            }
            last = l - 1;
            count = last - first + 1;
        }
        long nanos = System.nanoTime() - t0;
        return new SearchResult("Binary Search", key, hit >= 0, count, first, last, comparisons, rangeCmp,
                nanos, hit >= 0 ? sorted[first].getRawLine() : null);
    }
}
