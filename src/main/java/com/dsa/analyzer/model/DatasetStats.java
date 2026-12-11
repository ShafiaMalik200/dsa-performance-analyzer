package com.dsa.analyzer.model;

import java.util.List;

/** Facts about the dataset that matter for sorting/searching on Quantity. */
public record DatasetStats(
        int rowCount,
        int columnCount,
        List<String> columnNames,
        int minQuantity,
        int maxQuantity,
        int negativeCount,
        int zeroCount,
        int positiveCount,
        int distinctQuantities,
        int mostFrequentQuantity,
        int mostFrequentCount,
        long fileSizeBytes) {

    /** Records that share their Quantity with at least one earlier record. */
    public int duplicateRecords() { return rowCount - distinctQuantities; }
}
