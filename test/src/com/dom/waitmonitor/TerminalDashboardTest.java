package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.*;
import dev.tamboui.buffer.Buffer;
import dev.tamboui.layout.Rect;
import dev.tamboui.tui.event.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TerminalDashboardTest {
    static WaitMonitor configuration() {
        WaitMonitor config=new WaitMonitor(); config.setTitle("Terminal Test");
        for(String name:List.of("First DB","Second DB")) {
            MonitoredDatabase db=new MonitoredDatabase(); db.setDisplayName(name); db.setUsername("unused");
            db.setPassword("unused"); db.setConnectString("//unused/test"); config.getMonitoredDatabase().add(db);
        }
        return config;
    }
    static SampleSnapshot sample() {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(List.of(new SampleCalculator.Counter("read","User I/O",0,0)),0,0,0,4);
        return calculator.sample(List.of(new SampleCalculator.Counter("read","User I/O",20,40)),20,1_000_000_000,1000,4);
    }
    static MonitorSource source(MonitoredDatabase db,Preference preferences) {
        SampleSnapshot sample=sample();
        return new MonitorSource(db,new AnalysisThread() {
            @Override public SampleSnapshot getSnapshot() { return sample; }
            @Override public boolean isConnected() { return true; }
            @Override public void run() {
                try { while(!Thread.currentThread().isInterrupted()) Thread.sleep(1000); }
                catch(InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        });
    }
    static String plain(Buffer buffer) {
        StringBuilder result=new StringBuilder();
        for(int y=0;y<buffer.height();y++) {
            for(int x=0;x<buffer.width();x++) result.append(buffer.get(x,y).symbol());
            result.append('\n');
        }
        return result.toString();
    }
    static TerminalDashboard dashboard(String initial) throws Exception {
        return new TerminalDashboard(configuration(),null,null,initial,true,TerminalDashboardTest::source);
    }
    @Test void rendersWithoutSwingAtSmallStandardAndWideSizes() throws Exception {
        TerminalDashboard dashboard=dashboard(null);
        for(int[] size:new int[][]{{20,5},{40,10},{80,24},{120,35},{200,50}}) {
            Rect rect=new Rect(0,0,size[0],size[1]); Buffer buffer=Buffer.empty(rect);
            assertDoesNotThrow(()->dashboard.render(buffer,rect));
            assertTrue(plain(buffer).contains(size[0]<40?"Terminal too small":"Terminal Test"));
        }
    }
    @Test void databaseSwitchingAndDisabledAshViewUseKeyboardWithoutQueries() throws Exception {
        TerminalDashboard dashboard=dashboard("Second DB"); Rect rect=new Rect(0,0,120,35);
        Buffer buffer=Buffer.empty(rect); dashboard.render(buffer,rect); assertTrue(plain(buffer).contains("Second DB"));
        dashboard.handle(KeyEvent.ofChar(']'),null);
        buffer=Buffer.empty(rect); dashboard.render(buffer,rect); assertTrue(plain(buffer).contains("First DB"));
        dashboard.handle(KeyEvent.ofKey(KeyCode.TAB),null);
        buffer=Buffer.empty(rect); dashboard.render(buffer,rect); assertTrue(plain(buffer).contains("Sessions disabled"));
    }
    @Test void rejectsAmbiguousInitialMonitor() {
        assertThrows(ConfigurationException.class,()->dashboard("Missing"));
    }
    @Test void terminalTextCannotInjectControlSequencesOrNewRows() {
        assertEquals("x [31m y z",TerminalText.safe("x\u001b[31m\ny\tz"));
        assertEquals("abc",TerminalText.fit("abcdef",3)); assertEquals("",TerminalText.fit("abcdef",-1));
    }
    @Test void paletteAndSqlTokensAreIndependentOfSwingComponents() {
        assertEquals(12,WaitClassPalette.METRICS.size());
        assertThrows(UnsupportedOperationException.class,()->WaitClassPalette.COLOURS.clear());
        var tokens=SqlHighlight.tokens("select 'from' -- update\nfrom dual");
        assertEquals(SqlHighlight.Kind.KEYWORD,tokens.get(0).kind());
        assertEquals(SqlHighlight.Kind.STRING,tokens.get(1).kind());
        assertEquals(SqlHighlight.Kind.COMMENT,tokens.get(2).kind());
    }
    @Test void historyAndRecordValuesAreBoundedAndPresentationIndependent() {
        MonitorSource source=source(configuration().getMonitoredDatabase().get(0),new Preference());
        assertEquals(1,source.history().size()); assertEquals(1,source.history().size());
        assertThrows(UnsupportedOperationException.class,()->source.history().clear());
        assertEquals(12,MonitorSource.values(sample().getClasses()).length);
    }
    @Test void cliAliasesAndUnicodeClippingAreSupported() throws Exception {
        assertTrue(WaitMonitorMain.parseCommandLine(new String[]{"--terminal","--ascii","--monitor","First DB"}).containsKey(WaitMonitorMain.CommandLineOptions.TERMINAL));
        assertTrue(WaitMonitorMain.parseCommandLine(new String[]{"--cl"}).containsKey(WaitMonitorMain.CommandLineOptions.TERMINAL));
        assertEquals("\u754c",TerminalText.fit("\u754c\u754c",2));
        assertEquals("caf\u00e9",TerminalText.safe("caf\u00e9"));
    }
    @Test void pausedDisplayRemainsFrozenAcrossResizeAndLoggingIsRestored() throws Exception {
        TerminalDashboard dashboard=dashboard(null);
        dashboard.handle(KeyEvent.ofChar('p'),null);
        Rect full=new Rect(0,0,120,35); Buffer buffer=Buffer.empty(full); dashboard.render(buffer,full);
        assertTrue(plain(buffer).contains("PAUSED DISPLAY"));
        Rect small=new Rect(0,0,80,24); buffer=Buffer.empty(small); dashboard.render(buffer,small);
        assertTrue(plain(buffer).contains("PAUSED DISPLAY"));
        java.util.logging.Logger root=java.util.logging.Logger.getLogger("");
        var handlers=root.getHandlers(); java.nio.file.Path logPath;
        try(TerminalLogging log=new TerminalLogging()) {
            logPath=log.path;
            assertTrue(java.nio.file.Files.exists(logPath));
            assertEquals(1,root.getHandlers().length);
        }
        assertArrayEquals(handlers,root.getHandlers());
        java.nio.file.Files.delete(logPath);
    }
    @Test void historyRetainsOnlyLatest120CompletedReadings() {
        SampleCalculator calculator=new SampleCalculator();
        java.util.concurrent.atomic.AtomicReference<SampleSnapshot> latest=new java.util.concurrent.atomic.AtomicReference<>(SampleSnapshot.empty());
        MonitorSource source=new MonitorSource(configuration().getMonitoredDatabase().get(0),new AnalysisThread() {
            @Override public SampleSnapshot getSnapshot() { return latest.get(); }
            @Override public boolean isConnected() { return true; }
        });
        for(int i=0;i<150;i++) {
            latest.set(calculator.sample(List.of(),i,i*1_000_000_000L,i*1000L,4)); source.history();
        }
        assertEquals(120,source.history().size());
        assertEquals(latest.get().getSequence(),source.history().get(119).getSequence());
    }
    /** Pseudo-terminal probe with synthetic monitoring; never connects to a database. */
    public static void main(String[] arguments) throws Exception { dashboard(null).run(); }
}
