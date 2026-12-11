package com.dsa.analyzer.search;

import com.dsa.analyzer.model.RetailRecord;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Binary Search Tree keyed by Quantity.
 * <ul>
 *   <li>Duplicates: one node per DISTINCT Quantity; the node keeps every record with that key
 *       (in insertion order). This keeps the tree small and avoids degenerate chains of equal keys.</li>
 *   <li>Negative values work naturally (plain int comparison, no subtraction overflow).</li>
 *   <li>Insert, search, height and in-order traversal are all iterative, so even a fully
 *       degenerate (sorted-insert) tree cannot cause a StackOverflowError.</li>
 * </ul>
 */
public final class BinarySearchTree {

    private static final class Node {
        final int key;
        final ArrayList<RetailRecord> records = new ArrayList<>(2);
        Node left, right;
        Node(int key) { this.key = key; }
    }

    private Node root;
    private int distinctKeys;
    private int recordCount;

    public void insert(RetailRecord r) {
        int k = r.getQuantity();
        recordCount++;
        if (root == null) {
            root = new Node(k);
            root.records.add(r);
            distinctKeys = 1;
            return;
        }
        Node cur = root;
        while (true) {
            if (k == cur.key) { cur.records.add(r); return; }
            if (k < cur.key) {
                if (cur.left == null) { cur.left = new Node(k); cur.left.records.add(r); distinctKeys++; return; }
                cur = cur.left;
            } else {
                if (cur.right == null) { cur.right = new Node(k); cur.right.records.add(r); distinctKeys++; return; }
                cur = cur.right;
            }
        }
    }

    /** Builds a tree by inserting records in the given order. */
    public static BinarySearchTree build(RetailRecord[] records) {
        BinarySearchTree t = new BinarySearchTree();
        for (RetailRecord r : records) t.insert(r);
        return t;
    }

    /** Fast lookup without timing overhead. Returns all records with this key, or null. */
    public List<RetailRecord> find(int key) {
        Node cur = root;
        while (cur != null) {
            if (key == cur.key) return cur.records;
            cur = (key < cur.key) ? cur.left : cur.right;
        }
        return null;
    }

    /** Full search with comparison counting and nanoTime timing. */
    public SearchResult search(int key) {
        long t0 = System.nanoTime();
        long comparisons = 0;
        Node cur = root, hit = null;
        while (cur != null) {
            comparisons++;
            if (key == cur.key) { hit = cur; break; }
            cur = (key < cur.key) ? cur.left : cur.right;
        }
        long nanos = System.nanoTime() - t0;
        return new SearchResult("BST Search", key, hit != null,
                hit == null ? 0 : hit.records.size(), -1, -1, comparisons, 0, nanos,
                hit == null ? null : hit.records.get(0).getRawLine());
    }

    public int getDistinctKeys() { return distinctKeys; }
    public int getRecordCount()  { return recordCount; }

    /** Height in nodes along the longest root-to-leaf path (0 for an empty tree). */
    public int height() {
        if (root == null) return 0;
        int best = 0;
        ArrayDeque<Node> nodes = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        nodes.push(root);
        depths.push(1);
        while (!nodes.isEmpty()) {
            Node n = nodes.pop();
            int d = depths.pop();
            if (d > best) best = d;
            if (n.left != null)  { nodes.push(n.left);  depths.push(d + 1); }
            if (n.right != null) { nodes.push(n.right); depths.push(d + 1); }
        }
        return best;
    }

    /** Distinct keys in ascending order via iterative in-order traversal (used for verification). */
    public int[] inOrderKeys() {
        int[] out = new int[distinctKeys];
        int idx = 0;
        ArrayDeque<Node> stack = new ArrayDeque<>();
        Node cur = root;
        while (cur != null || !stack.isEmpty()) {
            while (cur != null) { stack.push(cur); cur = cur.left; }
            cur = stack.pop();
            out[idx++] = cur.key;
            cur = cur.right;
        }
        return out;
    }
}
