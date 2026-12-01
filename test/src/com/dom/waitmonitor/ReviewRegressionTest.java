package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import org.junit.jupiter.api.Test;
import javax.swing.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class ReviewRegressionTest {
    SampleSnapshot sample(SampleCalculator calculator,long time,long timestamp) {
        return calculator.sample(Collections.singletonList(new SampleCalculator.Counter("read","User I/O",time,time)),time,time*1000000000L,timestamp,1);
    }
    @Test void staleAndDisconnectedReadingsAreNotRecordedAgain() {
        SampleCalculator calculator=new SampleCalculator();
        sample(calculator,0,0);
        AtomicReference<SampleSnapshot> current=new AtomicReference<>(sample(calculator,1,1000));
        AtomicBoolean online=new AtomicBoolean(true);
        AnalysisThread monitor=new AnalysisThread() {
            public SampleSnapshot getSnapshot() { return current.get(); }
            public boolean isConnected() { return online.get(); }
        };
        RecordingCursor cursor=new RecordingCursor();
        StringWriter text=new StringWriter(); PrintWriter writer=new PrintWriter(text);
        java.util.function.Function<SampleSnapshot,Number[]> values=s->new Number[]{1,0,0,0,0,0,0,0,0,0,0,0};
        cursor.write(writer,"DB",monitor,values);
        cursor.write(writer,"DB",monitor,values);
        online.set(false); cursor.write(writer,"DB",monitor,values);
        online.set(true); cursor.write(writer,"DB",monitor,values);
        assertEquals(1,text.toString().split("\r\n").length);
        assertTrue(text.toString().contains(java.text.DateFormat.getTimeInstance().format(new Date(1000))));
        current.set(sample(calculator,2,2000));
        cursor.write(writer,"DB",monitor,values);
        assertEquals(2,text.toString().split("\r\n").length);
    }
    @Test void openingChoicesPreservesCombinedMonitoring() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            Preference preference=new Preference(2,true,Preference.EventTypes.BothForegroundAndBackground);
            JComboBox<Preference.EventTypes> choices=new JComboBox<>();
            PreferencesFrame.initializeMonitoringChoices(choices,preference);
            assertEquals(Preference.EventTypes.BothForegroundAndBackground,choices.getSelectedItem());
            assertEquals(Preference.EventTypes.BothForegroundAndBackground,preference.getMonitoredEvents());
        });
    }
    @Test void singleWaitOverTenSecondsRemainsVisible() {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(Collections.singletonList(new SampleCalculator.Counter("read","User I/O",0,0)),0,0,0,1);
        SampleSnapshot sample=calculator.sample(Collections.singletonList(new SampleCalculator.Counter("read","User I/O",1,0)),0,10000000000L,1,1);
        assertEquals(1,sample.getEvents().size());
        assertEquals(1,sample.getEvents().get(0).getTotalWaits());
    }
    @Test void startupRunsOnEdtAndPreservesFailures() throws Exception {
        SwingStartup.run(()->assertTrue(SwingUtilities.isEventDispatchThread()));
        SwingUtilities.invokeAndWait(()-> {
            try { SwingStartup.run(()->assertTrue(SwingUtilities.isEventDispatchThread())); }
            catch(Exception e) { throw new AssertionError(e); }
        });
        IOException expected=new IOException("synthetic startup failure");
        assertSame(expected,assertThrows(IOException.class,()->SwingStartup.run(()-> { throw expected; })));
    }
}
