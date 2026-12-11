package com.dsa.analyzer.sorting;

/** Thrown when a sort is stopped on purpose (user cancel or an explicitly configured timeout). */
public class SortCancelledException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final boolean timeout;
    public SortCancelledException(String message, boolean timeout) {
        super(message);
        this.timeout = timeout;
    }
    public boolean isTimeout() { return timeout; }
}
