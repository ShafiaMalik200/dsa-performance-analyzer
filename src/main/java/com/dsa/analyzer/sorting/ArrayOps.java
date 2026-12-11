package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

/** Tiny shared helper (package-private). */
final class ArrayOps {
    private ArrayOps() { }

    static void swap(RetailRecord[] a, int i, int j) {
        RetailRecord t = a[i];
        a[i] = a[j];
        a[j] = t;
    }
}
