package com.dsa.analyzer.util;

import java.util.Locale;

/** Small formatting helpers for durations and sizes. */
public final class Fmt {
    private Fmt() { }

    public static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.3f ms", nanos / 1_000_000.0);
    }

    /** "12.345 ms", "4.210 s" or "2m 03.4s" depending on magnitude. */
    public static String human(long nanos) {
        if (nanos < 1_000_000_000L) return ms(nanos);
        double s = nanos / 1e9;
        if (s < 60) return String.format(Locale.ROOT, "%.3f s", s);
        long m = (long) (s / 60);
        return String.format(Locale.ROOT, "%dm %04.1fs", m, s - m * 60);
    }

    public static String mb(long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    public static String num(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }
}
