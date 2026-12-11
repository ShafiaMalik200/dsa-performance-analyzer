package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/**
 * Heap Sort: bottom-up max-heap construction, then repeatedly swap the root to the end and
 * restore the heap. Iterative sift-down, in place, guaranteed O(n log n). Not stable.
 */
public final class HeapSort implements SortingAlgorithm {

    @Override public String getName() { return "Heap Sort"; }

    @Override public ComplexityInfo getComplexity() {
        return new ComplexityInfo("O(n log n)", "O(n log n)", "O(n log n)", "O(1)", false, true, false);
    }

    @Override
    public void sort(RetailRecord[] a, SortContext ctx) {
        int n = a.length;
        if (n < 2) return;
        for (int i = n / 2 - 1; i >= 0; i--) siftDown(a, i, n);
        for (int end = n - 1; end > 0; end--) {
            ArrayOps.swap(a, 0, end);
            siftDown(a, 0, end);
        }
    }

    private void siftDown(RetailRecord[] a, int i, int size) {
        RetailRecord item = a[i];
        int key = item.getQuantity();
        while (true) {
            int child = 2 * i + 1;
            if (child >= size) break;
            if (child + 1 < size && a[child + 1].getQuantity() > a[child].getQuantity()) child++;
            if (a[child].getQuantity() <= key) break;
            a[i] = a[child];
            i = child;
        }
        a[i] = item;
    }
}
