package com.dsa.analyzer.model;

import java.nio.file.Path;
import java.util.List;

/** The loaded dataset: header information plus every record, in original file order. */
public final class Dataset {

    private final Path source;
    private final String headerLine;
    private final boolean hasBom;
    private final List<String> columnNames;
    private final int quantityColumnIndex;
    private final RetailRecord[] records;
    private final long fileSizeBytes;
    private final long readNanos;

    public Dataset(Path source, String headerLine, boolean hasBom, List<String> columnNames,
                   int quantityColumnIndex, RetailRecord[] records, long fileSizeBytes, long readNanos) {
        this.source = source;
        this.headerLine = headerLine;
        this.hasBom = hasBom;
        this.columnNames = List.copyOf(columnNames);
        this.quantityColumnIndex = quantityColumnIndex;
        this.records = records;
        this.fileSizeBytes = fileSizeBytes;
        this.readNanos = readNanos;
    }

    public Path getSource()             { return source; }
    public String getHeaderLine()       { return headerLine; }
    public boolean hasBom()             { return hasBom; }
    public List<String> getColumnNames(){ return columnNames; }
    public int getColumnCount()         { return columnNames.size(); }
    public int getQuantityColumnIndex() { return quantityColumnIndex; }
    public int size()                   { return records.length; }
    public long getFileSizeBytes()      { return fileSizeBytes; }
    /** Time spent reading + parsing the CSV file (never mixed with sorting time). */
    public long getReadNanos()          { return readNanos; }

    /** Returns the internal array in original order. Callers must clone() before sorting. */
    public RetailRecord[] getRecords()  { return records; }
}
