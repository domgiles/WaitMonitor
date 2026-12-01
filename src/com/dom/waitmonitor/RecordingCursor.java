package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import java.io.PrintWriter;
import java.text.DateFormat;
import java.util.Date;
import java.util.function.Function;

/** Records each completed reading once, using its measurement timestamp. */
final class RecordingCursor {
    private long recordedSequence;
    void write(PrintWriter writer,String name,AnalysisThread monitor,Function<SampleSnapshot,Number[]> values) {
        SampleSnapshot sample=monitor.getSnapshot();
        if(!monitor.isConnected()) { recordedSequence=Math.max(recordedSequence,sample.getSequence()); return; }
        if(sample.getSequence()<=recordedSequence) return;
        RecordingCsv.writeSample(writer,name,DateFormat.getTimeInstance().format(new Date(sample.getTimestampMillis())),values.apply(sample));
        recordedSequence=sample.getSequence();
    }
}
