package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import org.junit.jupiter.api.Test;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class ChartSnapshotTest {
    @Test void modelUpdatesRunOnSwingThreadAndUseOneCompletedSample() throws Exception {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(Collections.singletonList(new SampleCalculator.Counter("read","User I/O",0,0)),0,0,0,2);
        SampleSnapshot sample=calculator.sample(Collections.singletonList(new SampleCalculator.Counter("read","User I/O",20,20)),0,1_000_000_000L,1,2);
        AnalysisThread monitor=new AnalysisThread() {
            @Override public String getShortConnectString() { return "unused"; }
            @Override public boolean isConnected() { return true; }
            @Override public SampleSnapshot getSnapshot() { return sample; }
        };
        AtomicReference<WaitChart> chart=new AtomicReference<>();
        AtomicReference<AbstractTableModel> model=new AtomicReference<>();
        AtomicBoolean onEdt=new AtomicBoolean();
        CountDownLatch updated=new CountDownLatch(1);
        SwingUtilities.invokeAndWait(()-> {
            WaitChart panel=new WaitChart(monitor,"Test DB",new Preference(10,true,Preference.EventTypes.ForegroundOnly));
            chart.set(panel);
            try {
                Field field=WaitChart.class.getDeclaredField("waitEventsModel");
                field.setAccessible(true);
                model.set((AbstractTableModel)field.get(panel));
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            model.get().addTableModelListener(event -> { onEdt.set(SwingUtilities.isEventDispatchThread()); updated.countDown(); });
        });
        Thread worker=new Thread(chart.get(),"test-chart");
        worker.setDaemon(true);
        try {
            worker.start();
            assertTrue(updated.await(3,TimeUnit.SECONDS));
            assertTrue(onEdt.get());
            SwingUtilities.invokeAndWait(()-> {
                assertEquals(1,model.get().getRowCount());
                assertEquals("read",model.get().getValueAt(0,0));
            });
        } finally { worker.interrupt(); worker.join(2000); }
        assertFalse(worker.isAlive());
    }
}
