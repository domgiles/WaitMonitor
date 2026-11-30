package com.dom.waitmonitor;

import com.dom.waitmonitor.concurrent.WorkerGroup;
import com.dom.waitmonitor.dbmonitor.AnalysisThread;
import java.sql.Connection;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class WorkerGroupTest {
    @Test void registrationDoesNotStartTasksAndStartIsOneShot() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch ran = new CountDownLatch(1);
        try (WorkerGroup workers = new WorkerGroup()) {
            workers.add("test-start", () -> { calls.incrementAndGet(); ran.countDown(); });
            assertEquals(0, calls.get());
            workers.start();
            assertTrue(ran.await(2, TimeUnit.SECONDS));
            assertThrows(IllegalStateException.class, workers::start);
            assertThrows(IllegalStateException.class, () -> workers.add("late", () -> {}));
        }
        assertEquals(1, calls.get());
    }

    @Test void shutdownInterruptsAllWorkersBeforeWaitingAndRunsCleanup() throws Exception {
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch cleaned = new CountDownLatch(2);
        WorkerGroup workers = new WorkerGroup();
        Runnable task = () -> {
            started.countDown();
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { cleaned.countDown(); }
        };
        workers.add("test-first", task);
        workers.add("test-second", task);
        try {
            workers.start();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            workers.requestStop();
            assertTrue(workers.awaitStopped(2, TimeUnit.SECONDS));
            assertEquals(0, cleaned.getCount());
            workers.close();
        } finally { workers.close(); }
    }

    @Test void stopBeforeStartPreventsLaterStartup() throws Exception {
        WorkerGroup workers = new WorkerGroup();
        workers.add("never-started", () -> fail("Task must not run"));
        workers.close();
        workers.close();
        assertTrue(workers.awaitStopped(0, TimeUnit.SECONDS));
        assertThrows(IllegalStateException.class, workers::start);
    }

    @Test void boundedWaitReportsUncooperativeWorkerWithoutHanging() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        WorkerGroup workers = new WorkerGroup();
        workers.add("test-blocked-driver", () -> {
            started.countDown();
            boolean interrupted = false;
            while (true) {
                try { release.await(); break; }
                catch (InterruptedException e) { interrupted = true; }
            }
            if (interrupted) Thread.currentThread().interrupt();
        });
        try {
            workers.start();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            workers.requestStop();
            assertFalse(workers.awaitStopped(10, TimeUnit.MILLISECONDS));
        } finally {
            release.countDown();
            workers.close();
        }
    }

    @Test void cancellationClosesAConnectionReturnedAfterStop() throws Exception {
        CountDownLatch connecting = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicBoolean closed = new AtomicBoolean();
        Connection connection = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("close")) { closed.set(true); return null; }
                    throw new AssertionError("Cancelled connection must not be used: " + method.getName());
                });
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection connect(String user, String password, String url) {
                connecting.countDown();
                boolean interrupted = false;
                while (true) {
                    try { release.await(); break; }
                    catch (InterruptedException e) { interrupted = true; }
                }
                if (interrupted) Thread.currentThread().interrupt();
                return connection;
            }
        };
        WorkerGroup workers = new WorkerGroup();
        workers.add("test-late-connection", monitor);
        try {
            workers.start();
            assertTrue(connecting.await(2, TimeUnit.SECONDS));
            workers.requestStop();
            release.countDown();
            assertTrue(workers.awaitStopped(2, TimeUnit.SECONDS));
            assertTrue(closed.get());
            assertFalse(monitor.isInError());
        } finally { release.countDown(); workers.close(); }
    }

    @Test void workerHasAnExplicitNameAndCannotHoldJvmOpen() throws Exception {
        AtomicBoolean daemon = new AtomicBoolean();
        java.util.concurrent.atomic.AtomicReference<String> name = new java.util.concurrent.atomic.AtomicReference<>();
        CountDownLatch ran = new CountDownLatch(1);
        try (WorkerGroup workers = new WorkerGroup()) {
            workers.add("test-named-worker", () -> {
                daemon.set(Thread.currentThread().isDaemon());
                name.set(Thread.currentThread().getName());
                ran.countDown();
            });
            workers.start();
            assertTrue(ran.await(2, TimeUnit.SECONDS));
        }
        assertTrue(daemon.get());
        assertEquals("test-named-worker", name.get());
    }

    @Test void shutdownClosesAnActiveConnectionWithoutReportingACancellationAsFailure() throws Exception {
        CountDownLatch querying = new CountDownLatch(1);
        AtomicBoolean closed = new AtomicBoolean();
        Connection connection = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("close")) { closed.set(true); return null; }
                    if (method.getName().equals("prepareStatement")) {
                        querying.countDown();
                        try { new CountDownLatch(1).await(); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        throw new java.sql.SQLException("synthetic cancelled JDBC request");
                    }
                    throw new AssertionError("Unexpected JDBC call: " + method.getName());
                });
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection getAndValidateConnection(Connection ignored) { return connection; }
        };
        try (WorkerGroup workers = new WorkerGroup()) {
            workers.add("test-active-connection", monitor);
            workers.start();
            assertTrue(querying.await(2, TimeUnit.SECONDS));
            workers.requestStop();
            assertTrue(workers.awaitStopped(2, TimeUnit.SECONDS));
        }
        assertTrue(closed.get());
        assertFalse(monitor.isInError());
        assertFalse(monitor.isConnected());
    }

    @Test void populatedMonitorConstructionDoesNotConnect() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        AnalysisThread monitor = new AnalysisThread(
                "dummy", "enc(" + WaitMonitorFactory.encrypt("dummy") + ")", "//unused", null, new Preference()) {
            @Override public Connection connect(String user, String password, String url) {
                attempts.incrementAndGet();
                throw new AssertionError("Constructor must not connect");
            }
        };
        assertEquals(0, attempts.get());
        assertFalse(monitor.isConnected());
        assertFalse(Thread.class.isAssignableFrom(monitor.getClass()));
    }
}
