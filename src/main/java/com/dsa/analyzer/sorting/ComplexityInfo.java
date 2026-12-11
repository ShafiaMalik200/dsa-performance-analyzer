package com.dsa.analyzer.sorting;

/** Textbook complexity facts for one algorithm (theory - measured data is reported separately). */
public record ComplexityInfo(String best, String average, String worst, String space,
                             boolean stable, boolean inPlace, boolean quadratic) { }
