package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.AnalysisThread;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.*;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class WorkerFailureTest {
    private final Logger logger = Logger.getLogger(AnalysisThread.class.getName());
    private final List<LogRecord> diagnostics = new ArrayList<>();
    private boolean parentHandlers;
    private final Handler capture = new Handler() {
        @Override public void publish(LogRecord record) { diagnostics.add(record); }
        @Override public void flush() { }
        @Override public void close() { }
    };

    @BeforeEach void captureExpectedFailures() {
        parentHandlers = logger.getUseParentHandlers();
        logger.setUseParentHandlers(false);
        logger.addHandler(capture);
    }

    @AfterEach void restoreLogging() {
        logger.removeHandler(capture);
        logger.setUseParentHandlers(parentHandlers);
    }

    @Test void monitorFailureStopsAfterThreeTriesWithoutTerminatingApplication() {
        java.util.concurrent.atomic.AtomicInteger attempts = new java.util.concurrent.atomic.AtomicInteger();
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection getAndValidateConnection(Connection ignored) throws Exception {
                attempts.incrementAndGet();
                throw new SQLException("synthetic monitoring failure");
            }
            @Override protected void waitBeforeRetry(int nextTry) { }
        };
        monitor.run();
        assertFalse(monitor.isConnected());
        assertTrue(monitor.isInError());
        assertEquals(3, attempts.get());
        assertTrue(monitor.getErrorMessage().contains("database availability"));
        assertTrue(diagnostics.stream().anyMatch(record -> record.getLevel() == Level.SEVERE
                && record.getThrown() == null));
    }

    @Test void interruptionStopsConnectionRetryWithoutReportingFailure() throws Exception {
        CountDownLatch connecting = new CountDownLatch(1);
        CountDownLatch block = new CountDownLatch(1);
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection connect(String user, String password, String url) throws Exception {
                connecting.countDown();
                block.await();
                throw new AssertionError("Connection should have been interrupted");
            }
        };
        AtomicBoolean interruptionPreserved = new AtomicBoolean();
        Thread worker = new Thread(() -> {
            monitor.run();
            interruptionPreserved.set(Thread.currentThread().isInterrupted());
        }, "test-monitor-interruption");
        worker.setDaemon(true); // A regression must not leave the test JVM hanging.
        worker.start();
        try {
            assertTrue(connecting.await(2, TimeUnit.SECONDS));
            worker.interrupt();
            worker.join(2000);
            assertFalse(worker.isAlive(), "Interrupted monitor must stop promptly");
            assertTrue(interruptionPreserved.get());
            assertFalse(monitor.isConnected());
            assertFalse(monitor.isInError());
        } finally {
            worker.interrupt();
            worker.join(2000);
        }
    }

    @Test void pollingFailureClosesTheActiveConnection() {
        AtomicBoolean closed = new AtomicBoolean();
        Connection connection = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("close")) {
                        closed.set(true);
                        return null;
                    }
                    if (method.getName().equals("prepareStatement")) {
                        throw new SQLException("synthetic query failure");
                    }
                    throw new AssertionError("Unexpected JDBC call: " + method.getName());
                });
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection getAndValidateConnection(Connection ignored) { return connection; }
        };
        monitor.run();
        assertTrue(closed.get());
        assertTrue(monitor.isInError());
        assertFalse(monitor.isConnected());
    }

    @Test void closedConnectionIsCleanedUpBeforeReplacement() {
        AtomicBoolean closed = new AtomicBoolean();
        Connection stale = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "isClosed": return true;
                        case "close": closed.set(true); return null;
                        default: throw new AssertionError("Unexpected JDBC call: " + method.getName());
                    }
                });
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection connect(String user, String password, String url) throws Exception {
                assertTrue(closed.get(), "Old connection must be closed before a new one is attempted");
                throw new InterruptedException("Stop the synthetic attempt");
            }
        };
        assertThrows(InterruptedException.class, () -> monitor.getAndValidateConnection(stale));
        assertTrue(closed.get());
    }
}
