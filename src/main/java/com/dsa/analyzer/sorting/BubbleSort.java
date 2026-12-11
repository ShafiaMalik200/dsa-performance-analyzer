package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/**
 * Bubble Sort (optimised): repeatedly swaps adjacent out-of-order pairs. After each pass the
 * scan boundary shrinks to the position of the last swap, and the sort stops as soon as a pass
 * makes no swap. Stable (equal keys are never swapped).
 */
public final class BubbleSort implements SortingAlgorithm {

    @Override public String getName() { return "Bubble Sort"; }

    @Override public ComplexityInfo getComplexity() {
        return new ComplexityInfo("O(n)", "O(n^2)", "O(n^2)", "O(1)", true, true, true);
    }

    @Override
    public void sort(RetailRecord[] a, SortContext ctx) {
        int n = a.length;
        if (n < 2) return;
        int end = n - 1; // a[end+1..] is already in final position
        double denom = (double) (n - 1) * (n - 1);
        while (end > 0) {
            int lastSwap = 0;
            for (int j = 0; j < end; j++) {
                if (a[j].getQuantity() > a[j + 1].getQuantity()) {
                    RetailRecord t = a[j]; a[j] = a[j + 1]; a[j + 1] = t;
                    lastSwap = j;
                }
            }
            end = lastSwap;
            // remaining work shrinks roughly with end^2
            ctx.tick(1.0 - ((double) end * end) / denom);
        }
    }
}
