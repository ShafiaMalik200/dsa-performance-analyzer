package com.dsa.analyzer.benchmark;

import com.dsa.analyzer.io.DatasetLoader;
import com.dsa.analyzer.model.Dataset;
import com.dsa.analyzer.model.RetailRecord;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Re-reads a written CSV from disk and proves it is a Quantity-sorted copy of the original. */
public final class OutputFileVerifier {

    public record FileCheck(boolean ok, String detail) { }

    private final Dataset original;
    private final Map<String, Integer> originalLineCounts = new HashMap<>();

    public OutputFileVerifier(Dataset original) {
        this.original = original;
        for (RetailRecord r : original.getRecords()) originalLineCounts.merge(r.getRawLine(), 1, Integer::sum);
    }

    public FileCheck verify(Path file) {
        try {
            if (Files.size(file) != original.getFileSizeBytes())
                return new FileCheck(false, "file size differs from original");
            Dataset out = DatasetLoader.load(file);
            if (out.size() != original.size())
                return new FileCheck(false, "row count " + out.size() + " != " + original.size());
            if (!out.getHeaderLine().equals(original.getHeaderLine()) || out.getColumnCount() != original.getColumnCount())
                return new FileCheck(false, "header/columns differ");
            RetailRecord[] recs = out.getRecords();
            Map<String, Integer> counts = new HashMap<>();
            for (int i = 0; i < recs.length; i++) {
                if (i > 0 && recs[i - 1].getQuantity() > recs[i].getQuantity())
                    return new FileCheck(false, "not sorted at data row " + (i + 1));
                counts.merge(recs[i].getRawLine(), 1, Integer::sum);
            }
            if (!counts.equals(originalLineCounts))
                return new FileCheck(false, "records differ from the original (lost/changed/duplicated rows)");
            return new FileCheck(true, "re-read from disk: " + out.size() + " rows, "
                    + out.getColumnCount() + " columns, sorted, identical record set");
        } catch (IOException e) {
            return new FileCheck(false, "could not re-read file: " + e.getMessage());
        }
    }
}
