package com.portofino.rtmuworldconverter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** 変換できなかった物の一覧。チャンクは複数のスレッドで変換される。 */
final class ConversionReport {
    private static final long INTERVAL_NANOS = 5_000_000_000L;

    private final Path file;
    private final TreeMap<String, Integer> lost = new TreeMap<>();
    private long lastWrite = System.nanoTime() - INTERVAL_NANOS;

    ConversionReport(Path file) {
        this.file = file;
        try {
            if (Files.isRegularFile(file)) {
                for (String line : Files.readAllLines(file)) {
                    int tab = line.lastIndexOf('\t');
                    if (tab > 0 && !line.startsWith("#")) {
                        this.lost.put(line.substring(0, tab), Integer.parseInt(line.substring(tab + 1)));
                    }
                }
            }
        } catch (IOException | NumberFormatException e) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] report.txt を読めませんでした");
        }
    }

    /** kind は block / item / entity */
    synchronized void lost(String kind, String name) {
        boolean first = this.lost.merge(kind + "\t" + name, 1, Integer::sum) == 1;
        long now = System.nanoTime();
        if (first || now - this.lastWrite > INTERVAL_NANOS) {
            this.lastWrite = now;
            this.write();
        }
    }

    private void write() {
        List<String> lines = new ArrayList<>();
        lines.add("# 変換先が無かった物 (種類 / 名前 / 個数)。ブロックは block_mapping.txt で置き換え先を指定できます。");
        lines.add("# Things that could not be converted (kind / name / count). Counts are approximate.");
        this.lost.forEach((name, count) -> lines.add(name + "\t" + count));
        try {
            Files.write(this.file, lines);
        } catch (IOException e) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] report.txt を書けませんでした", e);
        }
    }
}
