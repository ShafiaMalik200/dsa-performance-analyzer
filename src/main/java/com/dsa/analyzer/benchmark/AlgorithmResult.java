package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.sorting.ComplexityInfo;

/** Measured outcome for one sorting algorithm on the full dataset. All times are nanoseconds. */
public record AlgorithmResult(
        String name,
        ComplexityInfo complexity,
        String status,            // COMPLETED | SKIPPED | CANCELLED | TIMED_OUT | FAILED_VERIFICATION
        String statusDetail,
        int runs,
        long[] sortRunsNanos,
        long avgSortNanos,
        long minSortNanos,
        long copyNanos,           // cloning the unsorted array (not part of sort time)
        long writeNanos,          // writing the sorted CSV (not part of sort time)
        long stageWallNanos,      // everything for this algorithm: copy + all sort runs + verify + write
        boolean sortedByQuantity,
        boolean permutationOk,
        boolean stableObserved,
        boolean fileVerified,
        String fileVerifyDetail,
        String outputFile,
        long quantityChecksum,
        long orderChecksum) {

    public boolean completed() { return "COMPLETED".equals(status); }
}
