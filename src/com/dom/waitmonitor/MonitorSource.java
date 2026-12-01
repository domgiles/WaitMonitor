package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import java.io.PrintWriter;
import java.util.*;

/** Presentation-independent source for polling, recording and bounded chart history. */
final class MonitorSource {
    final MonitoredDatabase database;
    final AnalysisThread monitor;
    private final RecordingCursor recording=new RecordingCursor();
    private final Deque<SampleSnapshot> history=new ArrayDeque<>();
    private long sequence;
    MonitorSource(MonitoredDatabase database,Preference preferences) throws Exception {
        this(database,new AnalysisThread(database.getUsername(),database.getPassword(),
            "jdbc:oracle:thin:@"+database.getConnectString(),database.getCredentialsLocation(),preferences));
    }
    MonitorSource(MonitoredDatabase database,AnalysisThread monitor) { this.database=database; this.monitor=monitor; }
    void record(PrintWriter writer) { recording.write(writer,database.getDisplayName(),monitor,sample->values(sample.getClasses())); }
    synchronized List<SampleSnapshot> history() {
        SampleSnapshot sample=monitor.getSnapshot();
        if(monitor.isConnected() && sample.getSequence()>sequence) {
            history.addLast(sample); sequence=sample.getSequence();
            while(history.size()>120) history.removeFirst();
        }
        return List.copyOf(history);
    }
    static Long[] values(Map<String,WaitEvent> values) {
        Long[] result=new Long[WaitClassPalette.METRICS.size()];
        for(int i=0;i<result.length;i++) {
            WaitEvent event=values.get(WaitClassPalette.METRICS.get(i));
            result[i]=event==null ? 0L : event.getTimeWaited();
        }
        return result;
    }
}
