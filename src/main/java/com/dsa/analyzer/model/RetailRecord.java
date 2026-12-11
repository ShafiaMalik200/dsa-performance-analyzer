package com.dsa.analyzer.model;

/**
 * One data row of the dataset. The complete original CSV record (all 8 columns) is kept
 * untouched in {@code rawLine}; only the sort/search key (Quantity) is parsed to an int.
 * Instances are immutable, so sorting only ever moves references - no data is modified.
 */
public final class RetailRecord {

    private final int originalIndex; // 0-based position of the record in the source file
    private final int quantity;      // the integer sorting / searching key
    private final String rawLine;    // the exact original CSV record

    public RetailRecord(int originalIndex, int quantity, String rawLine) {
        this.originalIndex = originalIndex;
        this.quantity = quantity;
        this.rawLine = rawLine;
    }

    public int getOriginalIndex() { return originalIndex; }
    public int getQuantity()      { return quantity; }
    public String getRawLine()    { return rawLine; }

    @Override
    public String toString() {
        return "#" + originalIndex + " [qty=" + quantity + "] " + rawLine;
    }
}
