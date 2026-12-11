package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.model.RetailRecord;

/** Independent post-sort checks. None of this code sorts anything. */
public final class SortVerifier {

    private SortVerifier() { }

    /**
     * @param sortedByQuantity  Quantity is non-decreasing from first to last record
     * @param permutationOk     exactly the original records, each exactly once (nothing lost/duplicated/altered)
     * @param stableObserved    equal-Quantity records kept their original relative order
     * @param quantityChecksum  order-sensitive hash of the Quantity sequence (equal for every correct sort)
     * @param orderChecksum     order-sensitive hash of the originalIndex sequence (equal for all stable sorts)
     */
    public record Verification(boolean sortedByQuantity, boolean permutationOk, boolean stableObserved,
                               long quantityChecksum, long orderChecksum, int firstViolationIndex) {
        public boolean ok() { return sortedByQuantity && permutationOk; }
    }

    public static Verification verify(RetailRecord[] sorted, RetailRecord[] original) {
        int n = sorted.length;
        boolean ordered = true, stable = true;
        int violation = -1;
        long qh = 17, oh = 17;
        for (int i = 0; i < n; i++) {
            RetailRecord r = sorted[i];
            qh = qh * 31 + r.getQuantity();
            oh = oh * 31 + r.getOriginalIndex();
            if (i > 0) {
                RetailRecord p = sorted[i - 1];
                if (p.getQuantity() > r.getQuantity()) {
                    if (ordered) violation = i;
                    ordered = false;
                } else if (p.getQuantity() == r.getQuantity() && p.getOriginalIndex() > r.getOriginalIndex()) {
                    stable = false;
                }
            }
        }
        boolean perm = sorted.length == original.length;
        if (perm) {
            boolean[] seen = new boolean[original.length];
            for (RetailRecord r : sorted) {
                int idx = r.getOriginalIndex();
                if (idx < 0 || idx >= original.length || seen[idx] || original[idx] != r) { perm = false; break; }
                seen[idx] = true;
            }
        }
        return new Verification(ordered, perm, stable, qh, oh, violation);
    }
}
