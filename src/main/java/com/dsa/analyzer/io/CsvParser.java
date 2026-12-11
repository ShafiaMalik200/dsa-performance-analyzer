package com.dsa.analyzer.io;

import java.util.List;

/**
 * Minimal RFC-4180 style CSV field splitter (quoted fields, doubled quotes, commas inside quotes).
 * A quote only opens a quoted field when it is the first character of the field.
 */
public final class CsvParser {

    private CsvParser() { }

    private static final int START = 0, UNQUOTED = 1, QUOTED = 2, QUOTE_IN_QUOTED = 3;

    /**
     * Splits {@code text} into fields.
     *
     * @param out receives the fields (may be null if only the quote state is needed)
     * @return true if the text ends INSIDE an open quoted field (the record continues on the next line)
     */
    public static boolean scan(CharSequence text, List<String> out) {
        int state = START;
        StringBuilder cur = new StringBuilder();
        for (int i = 0, n = text.length(); i < n; i++) {
            char c = text.charAt(i);
            switch (state) {
                case START:
                    if (c == '"') state = QUOTED;
                    else if (c == ',') { if (out != null) out.add(""); }
                    else { cur.append(c); state = UNQUOTED; }
                    break;
                case UNQUOTED:
                    if (c == ',') { if (out != null) out.add(cur.toString()); cur.setLength(0); state = START; }
                    else cur.append(c);
                    break;
                case QUOTED:
                    if (c == '"') state = QUOTE_IN_QUOTED; else cur.append(c);
                    break;
                default: // QUOTE_IN_QUOTED
                    if (c == '"') { cur.append('"'); state = QUOTED; }
                    else if (c == ',') { if (out != null) out.add(cur.toString()); cur.setLength(0); state = START; }
                    else { cur.append(c); state = UNQUOTED; }
                    break;
            }
        }
        if (state == QUOTED) return true;
        if (out != null) out.add(cur.toString());
        return false;
    }

    /** Convenience: split one complete record into its fields. */
    public static List<String> splitFields(String record) {
        List<String> fields = new java.util.ArrayList<>(8);
        scan(record, fields);
        return fields;
    }
}
