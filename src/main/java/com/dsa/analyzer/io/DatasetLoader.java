package com.dsa.analyzer.io;

import com.dsa.analyzer.model.Dataset;
import com.dsa.analyzer.model.RetailRecord;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Reads the CSV into {@link RetailRecord}s. Every original line is preserved verbatim. */
public final class DatasetLoader {

    private DatasetLoader() { }

    public static Dataset load(Path file) throws IOException {
        long t0 = System.nanoTime();
        long fileSize = Files.size(file);

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8), 1 << 16)) {

            String header = reader.readLine();
            if (header == null) throw new DatasetFormatException("File is empty: " + file);
            boolean bom = header.startsWith("\uFEFF");
            if (bom) header = header.substring(1);

            List<String> columns = CsvParser.splitFields(header);
            int qtyCol = -1;
            for (int i = 0; i < columns.size(); i++) {
                if (columns.get(i).trim().equalsIgnoreCase("Quantity")) { qtyCol = i; break; }
            }
            if (qtyCol < 0) throw new DatasetFormatException("No 'Quantity' column in header: " + header);

            ArrayList<RetailRecord> list = new ArrayList<>(110_000);
            List<String> fields = new ArrayList<>(columns.size());
            String line;
            int recordNo = 0;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) continue; // ignore blank lines
                String record = line;
                // A quoted field may legitimately contain a line break: keep reading until it closes.
                while (CsvParser.scan(record, null)) {
                    String next = reader.readLine();
                    if (next == null) throw new DatasetFormatException(
                            "Unterminated quoted field in data record " + (recordNo + 1));
                    record = record + "\n" + next;
                }
                fields.clear();
                CsvParser.scan(record, fields);
                if (fields.size() != columns.size()) {
                    throw new DatasetFormatException("Data record " + (recordNo + 1) + " has "
                            + fields.size() + " columns, expected " + columns.size());
                }
                int qty;
                try {
                    qty = Integer.parseInt(fields.get(qtyCol).trim());
                } catch (NumberFormatException e) {
                    throw new DatasetFormatException("Data record " + (recordNo + 1)
                            + ": Quantity '" + fields.get(qtyCol) + "' is not an integer");
                }
                list.add(new RetailRecord(recordNo++, qty, record));
            }
            long elapsed = System.nanoTime() - t0;
            return new Dataset(file, header, bom, columns, qtyCol,
                    list.toArray(new RetailRecord[0]), fileSize, elapsed);
        }
    }
}
