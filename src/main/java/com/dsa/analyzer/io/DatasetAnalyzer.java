package com.dsa.analyzer.io;

import com.dsa.analyzer.model.Dataset;
import com.dsa.analyzer.model.DatasetStats;
import com.dsa.analyzer.model.RetailRecord;

import java.util.HashMap;
import java.util.Map;

/** Computes row/column counts and Quantity statistics (min, max, negatives, duplicates...). */
public final class DatasetAnalyzer {

    private DatasetAnalyzer() { }

    public static DatasetStats analyze(Dataset ds) {
        RetailRecord[] recs = ds.getRecords();
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, neg = 0, zero = 0, pos = 0;
        Map<Integer, Integer> freq = new HashMap<>();
        for (RetailRecord r : recs) {
            int q = r.getQuantity();
            if (q < min) min = q;
            if (q > max) max = q;
            if (q < 0) neg++; else if (q == 0) zero++; else pos++;
            freq.merge(q, 1, Integer::sum);
        }
        int bestKey = 0, bestCount = 0;
        for (Map.Entry<Integer, Integer> e : freq.entrySet()) {
            if (e.getValue() > bestCount || (e.getValue() == bestCount && e.getKey() < bestKey)) {
                bestCount = e.getValue();
                bestKey = e.getKey();
            }
        }
        return new DatasetStats(recs.length, ds.getColumnCount(), ds.getColumnNames(),
                recs.length == 0 ? 0 : min, recs.length == 0 ? 0 : max,
                neg, zero, pos, freq.size(), bestKey, bestCount, ds.getFileSizeBytes());
    }
}
