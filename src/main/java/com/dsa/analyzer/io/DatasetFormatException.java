package com.dsa.analyzer.io;

import java.io.IOException;

/** Thrown when the CSV is malformed (wrong column count, non-integer Quantity, ...). */
public class DatasetFormatException extends IOException {
    private static final long serialVersionUID = 1L;
    public DatasetFormatException(String message) { super(message); }
}
