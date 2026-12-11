package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.search.SearchResult;

import java.util.List;

public record SearchReport(
        String sortedSourceAlgorithm,
        long bstBuildNanos,
        int bstRecords,
        int bstDistinctKeys,
        int bstHeight,
        boolean inOrderStrictlyIncreasing,
        int crossCheckKeys,
        boolean crossCheckPassed,
        int repetitions,
        List<Row> rows) {

    public record Row(String label, int key, SearchResult binary, SearchResult bst,
                      double binaryAvgNanos, double bstAvgNanos) { }
}
