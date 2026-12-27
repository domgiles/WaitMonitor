package com.dom.waitmonitor;

import com.dom.waitmonitor.concurrent.WorkerGroup;
import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import java.util.*;

/**
 * One database on the display, with its own workers so that it can come and go while the others carry on.
 * History and state belong to the Swing event thread; the workers only publish snapshots.
 */
final class DatabaseMonitor {
    interface Factory { DatabaseMonitor create(MonitoredDatabase database); }
    enum State { CONNECTING, CONNECTED, RETRYING, STOPPED }
    /** Active sessions in each wait class at a moment, in the order of WaitClassPalette.METRICS. */
    record Point(long time,double[] sessions,boolean afterGap) {
        double total() { double total=0; for(double value:sessions) total+=value; return total; }
    }
    private static final int SAMPLES=120;

    final MonitoredDatabase database;
    final MonitorSource source;
    final SessionWorker sessions;
    private final WorkerGroup workers=new WorkerGroup();
    private final String failure;
    private final Deque<Point> points=new ArrayDeque<>();
    private volatile boolean ended;
    private SampleSnapshot sample=SampleSnapshot.empty();
    private State state=State.CONNECTING;
    private String message="";
    private long sequence;
    private boolean gap;

    /** @param sessions null when Active Session History isn't enabled */
    DatabaseMonitor(MonitoredDatabase database,MonitorSource source,SessionWorker sessions) { this(database,source,sessions,null); }
    /** A database that can't be started, shown with the reason. */
    static DatabaseMonitor failed(MonitoredDatabase database,String reason) { return new DatabaseMonitor(database,null,null,reason); }
    private DatabaseMonitor(MonitoredDatabase database,MonitorSource source,SessionWorker sessions,String failure) {
        this.database=database; this.source=source; this.sessions=sessions; this.failure=failure;
        if(failure!=null) { state=State.STOPPED; message=failure; }
        if(source!=null) workers.add("waitmonitor-poll "+database.getDisplayName(),()->{ try { source.monitor.run(); } finally { ended=true; } });
        if(sessions!=null) workers.add("waitmonitor-ash "+database.getDisplayName(),sessions);
    }

    String name() { return database.getDisplayName(); }
    String connectString() { return database.getConnectString(); }
    State state() { return state; }
    boolean connected() { return state==State.CONNECTED; }
    String message() { return message; }
    SampleSnapshot sample() { return sample; }
    Collection<Point> points() { return Collections.unmodifiableCollection(points); }
    double activeSessions() { return points.isEmpty() ? 0 : points.getLast().total(); }
    boolean measured() { return !points.isEmpty() && connected(); }

    void start() { workers.start(); }
    void requestStop() { workers.requestStop(); }
    /** Waits for the workers, so never call it on the Swing event thread. */
    void close() { workers.close(); }

    /** Takes in anything new from the worker. True when there is something to redraw. */
    boolean refresh(int refreshMillis) {
        if(source==null) return false;
        AnalysisThread monitor=source.monitor;
        State before=state; String said=message;
        if(monitor.isConnected()) { state=State.CONNECTED; message=""; }
        else if(ended) { state=State.STOPPED; message=Objects.requireNonNullElse(monitor.getErrorMessage(),"Monitoring has stopped."); }
        else if(monitor.isInError()) { state=State.RETRYING; message=Objects.requireNonNullElse(monitor.getErrorMessage(),"The database isn\u2019t answering."); }
        else if(state!=State.CONNECTED) { state=State.CONNECTING; message=""; }
        if(!connected()) gap=true;
        boolean changed=state!=before || !message.equals(said);
        SampleSnapshot latest=monitor.getSnapshot();
        if(connected() && latest.getSequence()>sequence) {
            sequence=latest.getSequence(); sample=latest;
            Long[] rates=MonitorSource.values(latest.getClasses());
            double[] active=new double[rates.length];
            for(int i=0;i<active.length;i++) active[i]=Math.max(0,rates[i])/100d; // A hundred centiseconds of waiting a second is one session.
            points.addLast(new Point(latest.getTimestampMillis(),active,gap && !points.isEmpty())); gap=false;
            while(points.size()>SAMPLES || points.getFirst().time()<latest.getTimestampMillis()-(long)SAMPLES*refreshMillis) points.removeFirst();
            changed=true;
        }
        return changed;
    }
}
