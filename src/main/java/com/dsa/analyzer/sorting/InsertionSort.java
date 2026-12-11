package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/**
 * Insertion Sort: grows a sorted prefix by shifting larger elements right and dropping each new
 * element into its slot. Stable, in place, O(n) on already-sorted input.
 */
public final class InsertionSort implements SortingAlgorithm {

    @Override public String getName() { return "Insertion Sort"; }

    @Override public ComplexityInfo getComplexity() {
        return new ComplexityInfo("O(n)", "O(n^2)", "O(n^2)", "O(1)", true, true, true);
    }

    @Override
    public void sort(RetailRecord[] a, SortContext ctx) {
        int n = a.length;
        for (int i = 1; i < n; i++) {
            RetailRecord key = a[i];
            int k = key.getQuantity();
            int j = i - 1;
            while (j >= 0 && a[j].getQuantity() > k) {
                a[j + 1] = a[j];
                j--;
            }
            a[j + 1] = key;
            // expected work grows with i^2
            double f = (double) i / n;
            ctx.tick(f * f);
        }
    }
}
