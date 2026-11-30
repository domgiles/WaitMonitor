package com.dom.waitmonitor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class RecordingCsvTest {
    @TempDir Path temporary;
    private static final String HEADER = "Name,Time,CPU Time,Scheduler,User I/O,System I/O,Concurrency,Application,Commit,Configuration,Administrative,Network,Queuing,Other\r\n";
    private static final Integer[] VALUES = {18,0,16,0,0,0,2,0,0,1,0,0};
    private static final String METRICS = "18,0,16,0,0,0,2,0,0,1,0,0\r\n";

    @Test void multipleMonitorsHaveOneHeaderAndTheirOwnNameAndTimestamp() throws Exception {
        Path file = temporary.resolve("record.csv");
        try (RecordingSession session = new RecordingSession()) {
            session.start(file);
            session.write(RecordingCsv::writeHeader);
            for (String time : new String[]{"20:15:18", "20:15:20"}) {
                session.write(writer -> {
                    RecordingCsv.writeSample(writer, "Production", time, VALUES);
                    RecordingCsv.writeSample(writer, "Reporting", time, VALUES);
                });
            }
        }
        assertEquals(HEADER + "Production,20:15:18," + METRICS + "Reporting,20:15:18," + METRICS
                + "Production,20:15:20," + METRICS + "Reporting,20:15:20," + METRICS,
                new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
    }

    @Test void namesWithCommasQuotesAndLineBreaksAreEscaped() {
        StringWriter output = new StringWriter();
        PrintWriter writer = new PrintWriter(output);
        RecordingCsv.writeSample(writer, "DB, \"West\"\r\nNode", "20:15:18", VALUES);
        writer.flush();
        assertEquals("\"DB, \"\"West\"\"\r\nNode\",20:15:18," + METRICS, output.toString());
    }

    @Test void singleMonitorProducesFourteenColumnsWithoutTrailingComma() {
        StringWriter output = new StringWriter();
        PrintWriter writer = new PrintWriter(output);
        RecordingCsv.writeHeader(writer);
        RecordingCsv.writeSample(writer, "Main DB", "20:15:18", VALUES);
        writer.flush();
        String[] lines = output.toString().split("\r\n");
        assertEquals(2, lines.length);
        assertEquals(14, lines[0].split(",", -1).length);
        assertEquals(14, lines[1].split(",", -1).length);
        assertEquals(HEADER + "Main DB,20:15:18," + METRICS, output.toString());
    }

    @Test void recordingsPreserveValuesLargerThanIntegerRange() {
        StringWriter output=new StringWriter();
        Number[] values={4000000000L,0,0,0,0,0,0,0,0,0,0,0};
        RecordingCsv.writeSample(new PrintWriter(output),"DB","time",values);
        assertTrue(output.toString().startsWith("DB,time,4000000000,"));
    }

    @Test void invalidSampleDoesNotWriteAPartialRow() {
        StringWriter output = new StringWriter();
        PrintWriter writer = new PrintWriter(output);
        assertThrows(IllegalArgumentException.class, () -> RecordingCsv.writeSample(writer, " ", "time", VALUES));
        assertThrows(IllegalArgumentException.class, () -> RecordingCsv.writeSample(writer, "DB", "time", new Integer[]{1}));
        writer.flush();
        assertEquals("", output.toString());
    }
}
