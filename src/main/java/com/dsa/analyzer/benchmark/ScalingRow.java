package com.dsa.analyzer.benchmark;

/** Measured growth of one algorithm over increasing input sizes (empirical complexity check). */
public record ScalingRow(String algorithm, int[] sizes, long[] nanos, double[] localExponents,
                         double fittedExponent, String interpretation) { }
