package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/**
 * Quick Sort built for this dataset's many duplicate Quantity values:
 * <ul>
 *   <li>median-of-three pivot (no O(n^2) collapse on already-sorted / reverse-sorted input),</li>
 *   <li>3-way (Dutch national flag) partitioning, so runs of equal keys are finished in one pass,</li>
 *   <li>recurse into the smaller side and loop on the larger one, bounding stack depth to O(log n).</li>
 * </ul>
 * Not stable. A specially crafted input could still force O(n^2), which is the textbook worst case.
 */
public final class QuickSort implements SortingAlgorithm {

    @Override public String getName() { return "Quick Sort"; }

    @Override public ComplexityInfo getComplexity() {
        return new ComplexityInfo("O(n log n)", "O(n log n)", "O(n^2)", "O(log n)", false, true, false);
    }

    @Override
    public void sort(RetailRecord[] a, SortContext ctx) {
        if (a.length < 2) return;
        quickSort(a, 0, a.length - 1);
    }

    private void quickSort(RetailRecord[] a, int lo, int hi) {
        while (lo < hi) {
            int mid = lo + ((hi - lo) >>> 1);
            int pivot = median(a[lo].getQuantity(), a[mid].getQuantity(), a[hi].getQuantity());

            int lt = lo, i = lo, gt = hi;
            while (i <= gt) {
                int q = a[i].getQuantity();
                if (q < pivot)      ArrayOps.swap(a, lt++, i++);
                else if (q > pivot) ArrayOps.swap(a, i, gt--);
                else                i++;
            }
            // a[lo..lt-1] < pivot, a[lt..gt] == pivot (never empty), a[gt+1..hi] > pivot
            if (lt - lo < hi - gt) {
                quickSort(a, lo, lt - 1);
                lo = gt + 1;
            } else {
                quickSort(a, gt + 1, hi);
                hi = lt - 1;
            }
        }
    }

    private static int median(int x, int y, int z) {
        if (x < y) {
            if (y < z) return y;
            return (x < z) ? z : x;
        } else {
            if (x < z) return x;
            return (y < z) ? z : y;
        }
    }
}
