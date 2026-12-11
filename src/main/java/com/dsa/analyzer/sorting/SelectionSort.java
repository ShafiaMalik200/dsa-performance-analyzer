package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/**
 * Selection Sort: for each position finds the minimum of the remaining part and swaps it into
 * place. Always n(n-1)/2 comparisons, at most n-1 swaps. Not stable (the long-distance swap can
 * move an equal key past another).
 */
public final class SelectionSort implements SortingAlgorithm {

    @Override public String getName() { return "Selection Sort"; }

    @Override public ComplexityInfo getComplexity() {
        return new ComplexityInfo("O(n^2)", "O(n^2)", "O(n^2)", "O(1)", false, true, true);
    }

    @Override
    public void sort(RetailRecord[] a, SortContext ctx) {
        int n = a.length;
        if (n < 2) return;
        double denom = (double) (n - 1) * (n - 1);
        for (int i = 0; i < n - 1; i++) {
            int min = i;
            int minVal = a[i].getQuantity();
            for (int j = i + 1; j < n; j++) {
                int q = a[j].getQuantity();
                if (q < minVal) { minVal = q; min = j; }
            }
            if (min != i) ArrayOps.swap(a, i, min);
            double remaining = n - 1 - i;
            ctx.tick(1.0 - (remaining * remaining) / denom);
        }
    }
}
