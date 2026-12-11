package com.dsa.analyzer.io;

import com.dsa.analyzer.model.Dataset;
import com.dsa.analyzer.model.RetailRecord;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes a sorted copy of the dataset: same header, same 8 columns, every record verbatim. */
public final class SortedCsvWriter {

    private SortedCsvWriter() { }

    /** @return time spent writing, in nanoseconds (kept separate from sorting time) */
    public static long write(Path target, Dataset original, RetailRecord[] sorted) throws IOException {
        long t0 = System.nanoTime();
        if (target.getParent() != null) Files.createDirectories(target.getParent());
        try (BufferedWriter w = new BufferedWriter(
                new OutputStreamWriter(Files.newOutputStream(target), StandardCharsets.UTF_8), 1 << 16)) {
            if (original.hasBom()) w.write('\uFEFF');
            w.write(original.getHeaderLine());
            w.write('\n');
            for (RetailRecord r : sorted) {
                w.write(r.getRawLine());
                w.write('\n');
            }
        }
        return System.nanoTime() - t0;
    }
}
