package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.sorting.SortingAlgorithm;

import java.nio.file.Path;
import java.util.List;

/**
 * @param repeats          timed runs for the O(n log n) algorithms (the O(n^2) ones always run once)
 * @param skipSlow         explicitly skip Bubble/Selection/Insertion (reported as SKIPPED, never silent)
 * @param timeoutSeconds   0 = never time out; otherwise a loud, reported stop per sort
 */
public record BenchmarkConfig(Path input, Path outputDir, List<SortingAlgorithm> algorithms,
                              int repeats, boolean skipSlow, long timeoutSeconds, boolean warmup,
                              boolean scaling, long progressIntervalSeconds) { }
