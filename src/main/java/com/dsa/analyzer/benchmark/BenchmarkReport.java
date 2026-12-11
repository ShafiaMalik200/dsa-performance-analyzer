package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.model.DatasetStats;

import java.util.List;
import java.util.Map;

/** Everything measured in one run; consumed by ReportWriter (and later by the REST layer). */
public record BenchmarkReport(
        String generatedAt,
        Map<String, Object> environment,
        BenchmarkConfig config,
        DatasetStats stats,
        long readNanos,
        long analysisNanos,
        long heapUsedAfterLoadBytes,
        long heapUsedAtEndBytes,
        List<AlgorithmResult> results,
        boolean allQuantitySequencesIdentical,
        boolean stableSortsIdentical,
        SearchReport search,
        List<ScalingRow> scaling,
        long totalWallNanos) { }
