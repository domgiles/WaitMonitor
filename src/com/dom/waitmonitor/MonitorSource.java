package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import java.io.PrintWriter;
import java.util.*;
import java.util.concurrent.Semaphore;

/** Presentation-independent source for polling, recording and bounded chart history. */
final class MonitorSource implements Runnable {
    final MonitoredDatabase database;
    final AnalysisThread monitor;
    private final RecordingCursor recording=new RecordingCursor();
    private final Deque<SampleSnapshot> history=new ArrayDeque<>();
    private long sequence;
    private final Semaphore again=new Semaphore(0);
    private volatile boolean stopped;
    MonitorSource(MonitoredDatabase database,Preference preferences) throws Exception {
        this(database,new AnalysisThread(database.getUsername(),database.getPassword(),
            "jdbc:oracle:thin:@"+database.getConnectString(),database.getCredentialsLocation(),preferences));
    }
    MonitorSource(MonitoredDatabase database,AnalysisThread monitor) { this.database=database; this.monitor=monitor; }
    /** Monitors until interrupted. Once it has given up on the database, it waits to be told to try again. */
    @Override public void run() {
        try {
            while(!Thread.currentThread().isInterrupted()) {
                monitor.run();
                if(Thread.currentThread().isInterrupted()) return;
                stopped=true; again.acquire();
            }
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
        finally { stopped=true; }
    }
    /** Whether it has given up on the database. */
    boolean stopped() { return stopped; }
    synchronized void retry() { if(stopped) { stopped=false; again.release(); } }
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
