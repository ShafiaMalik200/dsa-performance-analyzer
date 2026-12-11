package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/**
 * Top-down Merge Sort with ONE auxiliary array allocated up front (O(n) extra memory, no
 * per-merge allocation). Stable: on equal keys the left element is taken first.
 */
public final class MergeSort implements SortingAlgorithm {

    @Override public String getName() { return "Merge Sort"; }

    @Override public ComplexityInfo getComplexity() {
        return new ComplexityInfo("O(n log n)", "O(n log n)", "O(n log n)", "O(n)", true, false, false);
    }

    @Override
    public void sort(RetailRecord[] a, SortContext ctx) {
        if (a.length < 2) return;
        RetailRecord[] aux = new RetailRecord[a.length];
        mergeSort(a, aux, 0, a.length - 1);
    }

    private void mergeSort(RetailRecord[] a, RetailRecord[] aux, int lo, int hi) {
        if (lo >= hi) return;
        int mid = lo + ((hi - lo) >>> 1);
        mergeSort(a, aux, lo, mid);
        mergeSort(a, aux, mid + 1, hi);
        merge(a, aux, lo, mid, hi);
    }

    private void merge(RetailRecord[] a, RetailRecord[] aux, int lo, int mid, int hi) {
        System.arraycopy(a, lo, aux, lo, hi - lo + 1); // copying, not sorting
        int i = lo, j = mid + 1;
        for (int k = lo; k <= hi; k++) {
            if (i > mid)                                          a[k] = aux[j++];
            else if (j > hi)                                      a[k] = aux[i++];
            else if (aux[j].getQuantity() < aux[i].getQuantity()) a[k] = aux[j++];
            else                                                  a[k] = aux[i++]; // <= keeps stability
        }
    }
}
