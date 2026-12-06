package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.ConnectionCleanup;
import java.sql.*;
import java.util.*;
import java.util.logging.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConnectionCleanupTest {
    @Test void cancelledLogoffKeepsInterruptFlagWithoutDatabaseFailureOrStackEvenInDebug() {
        for(boolean debug:new boolean[]{false,true}) {
            List<LogRecord> records=new ArrayList<>(); Logger logger=logger(records);
            SQLException failure=new SQLRecoverableException("interrupted logoff",null,18730);
            failure.initCause(new java.io.InterruptedIOException("Socket write interrupted"));
            ErrorReporter.setDebug(debug);
            Thread.currentThread().interrupt();
            try {
                ConnectionCleanup.close(failing(failure),logger);
                assertTrue(Thread.currentThread().isInterrupted());
                assertEquals(1,records.size()); assertEquals(Level.FINE,records.get(0).getLevel());
                assertNull(records.get(0).getThrown());
                assertFalse(records.get(0).getMessage().contains("database availability"));
            } finally { Thread.interrupted(); ErrorReporter.setDebug(false); }
        }
    }
    @Test void unrelatedCloseFailuresRemainVisibleDuringCancellation() {
        List<LogRecord> records=new ArrayList<>(); Logger logger=logger(records); ErrorReporter.setDebug(true);
        Thread.currentThread().interrupt();
        try {
            SQLException failure=new SQLException("unexpected close failure",null,600);
            ConnectionCleanup.close(failing(failure),logger);
            assertSame(failure,records.get(0).getThrown()); assertEquals(Level.INFO,records.get(0).getLevel());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); ErrorReporter.setDebug(false); }
    }
    @Test void interruptionShapedErrorsWithoutCancellationAndOrdinaryTimeoutsAreNotSuppressed() {
        assertFalse(ConnectionCleanup.isExpectedInterruption(new SQLException("interrupted",null,18730)));
        Thread.currentThread().interrupt();
        try { assertFalse(ConnectionCleanup.isExpectedInterruption(new java.net.SocketTimeoutException("read timeout"))); }
        finally { Thread.interrupted(); }
    }
    private static Connection failing(SQLException failure) {
        return SessionActivityTest.proxy(Connection.class,(o,m,a)->{ if(m.getName().equals("close")) throw failure; throw new AssertionError(m.getName()); });
    }
    private static Logger logger(List<LogRecord> records) {
        Logger logger=Logger.getAnonymousLogger(); logger.setUseParentHandlers(false); logger.setLevel(Level.ALL);
        logger.addHandler(new Handler() {
            public void publish(LogRecord record) { records.add(record); }
            public void flush() { }
            public void close() { }
        });
        return logger;
    }
}
