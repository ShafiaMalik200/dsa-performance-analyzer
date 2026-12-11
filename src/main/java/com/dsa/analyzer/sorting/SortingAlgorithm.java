package com.dsa.analyzer.sorting;

import com.dsa.analyzer.model.RetailRecord;

import java.util.Locale;

/** Contract for every manually implemented sorting algorithm. Sorts by Quantity, ascending. */
public interface SortingAlgorithm {

    String getName();

    ComplexityInfo getComplexity();

    /** Sorts {@code data} in place by Quantity. Must not use any built-in sorting routine. */
    void sort(RetailRecord[] data, SortContext context);

    /** e.g. "Bubble Sort" -> "bubble_sort" (used for output file names). */
    default String getFileSafeName() {
        return getName().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
