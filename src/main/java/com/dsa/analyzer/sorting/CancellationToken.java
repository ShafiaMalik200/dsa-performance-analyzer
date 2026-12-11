package com.dsa.analyzer.sorting;

/** Explicit, user-requested cancellation flag. Nothing is ever cancelled silently. */
public final class CancellationToken {
    private volatile boolean cancelled;
    public void cancel()           { cancelled = true; }
    public boolean isCancelled()   { return cancelled; }
}
