package com.dsa.analyzer.sorting;

/**
 * Carries progress reporting and cancellation into a running sort. The slow O(n^2) sorts call
 * {@link #tick(double)} once per outer-loop iteration; reports are throttled by time so the
 * overhead is negligible and the console shows steady progress instead of flooding.
 */
public final class SortContext {

    @FunctionalInterface
    public interface ProgressListener {
        void onProgress(String algorithm, double fraction, long elapsedNanos);
    }

    private final String algorithmName;
    private final ProgressListener listener;
    private final long intervalNanos;
    private final CancellationToken token;
    private final long timeoutNanos; // 0 = no timeout (default)
    private long startNanos;
    private long lastReportNanos;

    public SortContext(String algorithmName, ProgressListener listener, long intervalNanos,
                       CancellationToken token, long timeoutNanos) {
        this.algorithmName = algorithmName;
        this.listener = listener;
        this.intervalNanos = intervalNanos;
        this.token = token;
        this.timeoutNanos = timeoutNanos;
    }

    public static SortContext silent(String algorithmName) {
        return new SortContext(algorithmName, null, 0, new CancellationToken(), 0);
    }

    /** Call immediately before sorting starts. */
    public void begin() {
        startNanos = System.nanoTime();
        lastReportNanos = startNanos;
    }

    /**
     * @param fraction estimated fraction of work finished, 0..1
     * @throws SortCancelledException if the user cancelled or an explicit timeout expired
     */
    public void tick(double fraction) {
        long now = System.nanoTime();
        if (token.isCancelled()) {
            throw new SortCancelledException(algorithmName + " was cancelled by the user", false);
        }
        if (timeoutNanos > 0 && now - startNanos > timeoutNanos) {
            throw new SortCancelledException(algorithmName + " exceeded the configured timeout of "
                    + (timeoutNanos / 1_000_000_000L) + " s", true);
        }
        if (listener != null && now - lastReportNanos >= intervalNanos) {
            lastReportNanos = now;
            listener.onProgress(algorithmName, Math.max(0.0, Math.min(1.0, fraction)), now - startNanos);
        }
    }
}
