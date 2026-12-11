package com.dsa.analyzer.search;

/**
 * Outcome of one search by Quantity.
 *
 * @param comparisons      3-way key comparisons needed to locate a match (or prove absence)
 * @param rangeComparisons extra comparisons used to find the first/last duplicate (binary search only)
 * @param firstPosition    index of first match in the sorted array (-1 for BST / not found)
 * @param lastPosition     index of last match in the sorted array (-1 for BST / not found)
 * @param firstRecordRaw   the first matching original CSV record, or null if not found
 */
public record SearchResult(String algorithm, int key, boolean found, int matchCount,
                           int firstPosition, int lastPosition, long comparisons,
                           long rangeComparisons, long nanos, String firstRecordRaw) { }
