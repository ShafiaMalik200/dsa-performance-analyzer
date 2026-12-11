package com.dsa.analyzer.cli;

import com.dsa.analyzer.benchmark.BenchmarkConfig;
import com.dsa.analyzer.benchmark.BenchmarkReport;
import com.dsa.analyzer.benchmark.BenchmarkRunner;
import com.dsa.analyzer.benchmark.ReportWriter;
import com.dsa.analyzer.sorting.SortingAlgorithm;
import com.dsa.analyzer.sorting.SortingAlgorithms;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Command-line entry point for Phase 1 (backend only).
 * Options: --input FILE  --output DIR  --algorithms bubble,merge,...  --repeats N  --skip-slow
 *          --timeout-seconds N  --no-warmup  --no-scaling  --progress-seconds N
 */
public final class Main {

    public static void main(String[] args) throws Exception {
        Path input = Paths.get("data", "online_retail_100001.csv");
        Path output = Paths.get("output");
        List<SortingAlgorithm> algos = SortingAlgorithms.all();
        int repeats = 5;
        boolean skipSlow = false, warmup = true, scaling = true;
        long timeout = 0, progress = 3;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--input" -> input = Paths.get(args[++i]);
                case "--output" -> output = Paths.get(args[++i]);
                case "--algorithms" -> {
                    algos = new ArrayList<>();
                    for (String k : args[++i].split(",")) algos.add(SortingAlgorithms.byKey(k));
                }
                case "--repeats" -> repeats = Integer.parseInt(args[++i]);
                case "--skip-slow" -> skipSlow = true;
                case "--timeout-seconds" -> timeout = Long.parseLong(args[++i]);
                case "--progress-seconds" -> progress = Long.parseLong(args[++i]);
                case "--no-warmup" -> warmup = false;
                case "--no-scaling" -> scaling = false;
                case "--help", "-h" -> { usage(); return; }
                default -> { System.err.println("Unknown option: " + args[i]); usage(); System.exit(2); }
            }
        }
        if (!Files.isReadable(input)) {
            System.err.println("Cannot read input file: " + input.toAbsolutePath()
                    + "\nPut the CSV in the data/ folder or pass --input <path>.");
            System.exit(2);
        }

        BenchmarkConfig cfg = new BenchmarkConfig(input, output, algos, repeats, skipSlow, timeout, warmup, scaling, progress);
        BenchmarkReport report = new BenchmarkRunner(cfg, System.out).run();
        ReportWriter.writeAll(report, output);
        System.out.println();
        System.out.println(ReportWriter.textReport(report));
        System.out.println("Files written to: " + output.toAbsolutePath());
    }

    private static void usage() {
        System.out.println("""
                DSA Performance Analyzer - backend runner
                  --input FILE            CSV file (default data/online_retail_100001.csv)
                  --output DIR            output folder (default output)
                  --algorithms LIST       comma list of: bubble,selection,insertion,merge,quick,heap (default all)
                  --repeats N             timed runs for O(n log n) sorts (default 5; O(n^2) sorts run once)
                  --skip-slow             explicitly skip bubble/selection/insertion (reported as SKIPPED)
                  --timeout-seconds N     optional hard limit per sort; reported loudly as TIMED_OUT (default: none)
                  --progress-seconds N    progress print interval for slow sorts (default 3)
                  --no-warmup             disable the JIT warm-up on a small sample
                  --no-scaling            skip the empirical complexity (growth) test""");
    }
}
