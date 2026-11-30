package com.dom.waitmonitor;

import java.io.PrintWriter;
import java.util.Objects;

/** CSV layout for one named monitor at one sampling timestamp. */
final class RecordingCsv {
    private static final String HEADER = "Name,Time,CPU Time,Scheduler,User I/O,System I/O,Concurrency,Application,Commit,Configuration,Administrative,Network,Queuing,Other";
    private static final int METRIC_COUNT = 12;

    private RecordingCsv() { }

    static void writeHeader(PrintWriter writer) {
        writer.print(HEADER + "\r\n");
    }

    static void writeSample(PrintWriter writer, String name, String time, Integer[] values) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("DisplayName is required");
        Objects.requireNonNull(time, "time");
        if (values == null || values.length != METRIC_COUNT) {
            throw new IllegalArgumentException("A recording sample requires twelve metrics");
        }
        StringBuilder row = new StringBuilder(escape(name)).append(',').append(escape(time));
        for (Integer value : values) row.append(',').append(Objects.requireNonNull(value, "metric"));
        writer.print(row.append("\r\n").toString());
    }

    private static String escape(String value) {
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
