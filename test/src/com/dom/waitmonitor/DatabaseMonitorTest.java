package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseMonitorTest {
    private static final class Fake extends AnalysisThread {
        volatile SampleSnapshot sample=SampleSnapshot.empty();
        volatile boolean online,error;
        final CountDownLatch running=new CountDownLatch(1),stopped=new CountDownLatch(1);
        @Override public SampleSnapshot getSnapshot() { return sample; }
        @Override public boolean isConnected() { return online; }
        @Override public boolean isInError() { return error; }
        @Override public String getErrorMessage() { return error ? "No listener" : null; }
        @Override public void run() {
            running.countDown();
            try { Thread.sleep(60_000); } catch(InterruptedException e) { Thread.currentThread().interrupt(); } finally { stopped.countDown(); }
        }
    }
    private final SampleCalculator calculator=new SampleCalculator();
    private long second;
    private SampleSnapshot next() {
        second++;
        return calculator.sample(List.of(new SampleCalculator.Counter("read","User I/O",second*20,second*50)),second*150,second*1_000_000_000L,second*1000,4);
    }
    private static DatabaseMonitor monitor(Fake fake) {
        MonitoredDatabase database=new MonitoredDatabase(); database.setDisplayName("Test"); database.setConnectString("//host/service");
        return new DatabaseMonitor(database,new MonitorSource(database,fake),null);
    }
    @Test void samplesBecomeActiveSessionsOnceEach() {
        Fake fake=new Fake(); DatabaseMonitor monitor=monitor(fake);
        assertEquals(DatabaseMonitor.State.CONNECTING,monitor.state());
        next(); fake.sample=next(); fake.online=true;
        assertTrue(monitor.refresh(1000));
        assertEquals(2.0,monitor.activeSessions(),1e-9); // Half a session waiting and one and a half on CPU.
        assertFalse(monitor.refresh(1000),"The same sample must not be charted twice");
        assertEquals(1,monitor.points().size());
    }
    @Test void anOutageLeavesAGapAndSaysWhy() {
        Fake fake=new Fake(); DatabaseMonitor monitor=monitor(fake);
        next(); fake.sample=next(); fake.online=true; monitor.refresh(1000);
        fake.online=false; fake.error=true;
        assertTrue(monitor.refresh(1000)); assertEquals(DatabaseMonitor.State.RETRYING,monitor.state()); assertEquals("No listener",monitor.message());
        fake.online=true; fake.error=false; fake.sample=next(); monitor.refresh(1000);
        assertEquals(DatabaseMonitor.State.CONNECTED,monitor.state()); assertEquals("",monitor.message());
        assertEquals(List.of(false,true),monitor.points().stream().map(DatabaseMonitor.Point::afterGap).toList());
    }
    @Test void historyIsBounded() {
        Fake fake=new Fake(); fake.online=true; DatabaseMonitor monitor=monitor(fake);
        for(int i=0;i<300;i++) { fake.sample=next(); monitor.refresh(1000); }
        assertEquals(120,monitor.points().size());
    }
    @Test void closingOneDatabaseStopsItsWorkerAndNoOther() throws Exception {
        Fake one=new Fake(),two=new Fake(); DatabaseMonitor first=monitor(one),second=monitor(two);
        first.start(); second.start();
        try {
            assertTrue(one.running.await(3,TimeUnit.SECONDS)); assertTrue(two.running.await(3,TimeUnit.SECONDS));
            first.requestStop(); first.close();
            assertTrue(one.stopped.await(3,TimeUnit.SECONDS)); assertEquals(1,two.stopped.getCount());
            first.refresh(1000); assertEquals(DatabaseMonitor.State.STOPPED,first.state());
        } finally { second.close(); }
    }
    @Test void axisStepsAreRoundAndCoresDoNotFlattenASmallLoad() {
        assertEquals(2,WaitHistoryChart.step(8.6,5),1e-9); assertEquals(.05,WaitHistoryChart.step(.2,5),1e-9); assertEquals(50,WaitHistoryChart.step(210,5),1e-9);
        assertTrue(WaitHistoryChart.showCores(8,3.4)); assertFalse(WaitHistoryChart.showCores(128,2)); assertFalse(WaitHistoryChart.showCores(0,2));
    }
}
