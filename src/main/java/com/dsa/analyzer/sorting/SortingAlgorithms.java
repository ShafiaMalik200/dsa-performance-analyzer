package com.dsa.analyzer.sorting;

import java.util.List;
import java.util.Locale;

/** Registry of the six algorithms, in the order the benchmark runs them. */
public final class SortingAlgorithms {

    private SortingAlgorithms() { }

    public static List<SortingAlgorithm> all() {
        return List.of(new BubbleSort(), new SelectionSort(), new InsertionSort(),
                new MergeSort(), new QuickSort(), new HeapSort());
    }

    /** Looks up by first word of the name: bubble, selection, insertion, merge, quick, heap. */
    public static SortingAlgorithm byKey(String key) {
        String k = key.trim().toLowerCase(Locale.ROOT);
        for (SortingAlgorithm a : all()) {
            if (a.getName().toLowerCase(Locale.ROOT).startsWith(k)) return a;
        }
        throw new IllegalArgumentException("Unknown algorithm '" + key
                + "'. Use: bubble, selection, insertion, merge, quick, heap");
    }
}
