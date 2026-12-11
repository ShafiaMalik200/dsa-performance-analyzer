package com.dsa.analyzer.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tiny dependency-free JSON reader (the counterpart of util.Json), used to re-read benchmark_results.json. */
final class JsonReader {

    private final String s;
    private int i;

    private JsonReader(String s) { this.s = s; }

    /** @throws RuntimeException if the text is not valid enough to read */
    static Object parse(String text) { return new JsonReader(text).value(); }

    private char peek() {
        while (Character.isWhitespace(s.charAt(i))) i++;
        return s.charAt(i);
    }

    private Object value() {
        char c = peek();
        if (c == '{') return object();
        if (c == '[') return array();
        if (c == '"') return string();
        if (s.startsWith("true", i))  { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i))  { i += 4; return null; }
        int start = i;
        while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
        String n = s.substring(start, i);
        if (n.indexOf('.') >= 0 || n.indexOf('e') >= 0 || n.indexOf('E') >= 0) return Double.valueOf(n);
        return Long.valueOf(n);
    }

    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++;
        if (peek() == '}') { i++; return m; }
        while (true) {
            peek();
            String key = string();
            if (peek() != ':') throw new IllegalArgumentException("expected ':'");
            i++;
            m.put(key, value());
            char c = peek();
            i++;
            if (c == '}') return m;
            if (c != ',') throw new IllegalArgumentException("expected ',' or '}'");
        }
    }

    private List<Object> array() {
        List<Object> l = new ArrayList<>();
        i++;
        if (peek() == ']') { i++; return l; }
        while (true) {
            l.add(value());
            char c = peek();
            i++;
            if (c == ']') return l;
            if (c != ',') throw new IllegalArgumentException("expected ',' or ']'");
        }
    }

    private String string() {
        if (s.charAt(i) != '"') throw new IllegalArgumentException("expected string");
        StringBuilder b = new StringBuilder();
        for (i++; s.charAt(i) != '"'; i++) {
            char c = s.charAt(i);
            if (c != '\\') { b.append(c); continue; }
            char e = s.charAt(++i);
            switch (e) {
                case 'n' -> b.append('\n');
                case 'r' -> b.append('\r');
                case 't' -> b.append('\t');
                case 'b' -> b.append('\b');
                case 'f' -> b.append('\f');
                case 'u' -> { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; }
                default -> b.append(e);
            }
        }
        i++;
        return b.toString();
    }
}
