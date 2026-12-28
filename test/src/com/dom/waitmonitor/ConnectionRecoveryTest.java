package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import org.junit.jupiter.api.Test;
import oracle.jdbc.pool.OracleDataSource;
import java.sql.*;
import java.util.Properties;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.*;
import static org.junit.jupiter.api.Assertions.*;

class ConnectionRecoveryTest {
    @Test void openConnectionIsRetainedEvenWhenAShortProbeWouldFail() throws Exception {
        AtomicInteger opens=new AtomicInteger(),validations=new AtomicInteger();
        Connection connection=SessionActivityTest.proxy(Connection.class,(o,m,a)->{
            if(m.getName().equals("isClosed")) return false;
            if(m.getName().equals("isValid")) { validations.incrementAndGet(); return false; }
            throw new AssertionError("Healthy connection must not be closed: "+m.getName());
        });
        AnalysisThread monitor=new AnalysisThread() {
            @Override public Connection connect(String user,String password,String url) {
                opens.incrementAndGet(); throw new AssertionError("Unexpected reconnect");
            }
        };
        for(int i=0;i<20;i++) assertSame(connection,monitor.getAndValidateConnection(connection));
        assertEquals(0,validations.get()); assertEquals(0,opens.get());
    }
    @Test void retriesConnectionFailuresButNotOnesThatWouldOnlyRepeat() {
        assertTrue(RetryPolicy.isRetryable(new SQLRecoverableException("network")));
        assertTrue(RetryPolicy.isRetryable(new SQLTimeoutException("timeout")));
        assertTrue(RetryPolicy.isRetryable(new SQLException("connection lost", "08006")));
        assertTrue(RetryPolicy.isRetryable(new SQLException("no listener", "66000", 12541)));
        assertFalse(RetryPolicy.isRetryable(new IllegalArgumentException("invalid wallet")));
        for (int code : new int[]{1017,28000,28001,1031,942,12154,17067,28759,29024}) {
            assertFalse(RetryPolicy.isRetryable(new SQLRecoverableException("permanent", "08006", code)));
        }
        SQLException outer = new SQLRecoverableException("wrapper");
        outer.setNextException(new SQLException("authentication", null, 1017));
        assertFalse(RetryPolicy.isRetryable(outer));
    }

    @Test void threeTriesAreMadeAndAWorkingConnectionThatDropsGetsThreeMore() {
        assertEquals(3, RetryPolicy.ATTEMPTS); assertEquals(5000, RetryPolicy.DELAY_MILLIS);
        SQLException outage = new SQLRecoverableException("outage");
        RetryPolicy.Tries tries = new RetryPolicy.Tries();
        assertTrue(tries.again(outage)); assertEquals(2, tries.next());
        assertTrue(tries.again(outage)); assertEquals(3, tries.next());
        assertFalse(tries.again(outage));
        tries.worked();
        assertTrue(tries.again(outage)); assertEquals(1, tries.next()); // The drop itself wasn't a try.
        assertTrue(tries.again(outage)); assertTrue(tries.again(outage)); assertFalse(tries.again(outage));
        assertFalse(new RetryPolicy.Tries().again(new SQLException("wrong password", "72000", 1017)));
    }

    @Test void connectionDeadlinesAreLocalAndAdministrativeUserSyntaxIsPreserved() throws Exception {
        OracleDataSource source = MonitorConnections.dataSource(" SYS as SYSOPER ", "dummy", "jdbc:oracle:thin:@//unused/service");
        Properties properties = source.getConnectionProperties();
        assertEquals("10000", properties.getProperty("oracle.net.CONNECT_TIMEOUT"));
        assertEquals("15000", properties.getProperty("oracle.net.OUTBOUND_CONNECT_TIMEOUT"));
        assertEquals("20000", properties.getProperty("oracle.jdbc.ReadTimeout"));
        assertEquals(15, source.getLoginTimeout());
        assertEquals("SYS", source.getUser());
        assertEquals("sysoper", properties.getProperty("internal_logon"));
        assertEquals("sysdba", MonitorConnections.dataSource("sys", "dummy", "jdbc:oracle:thin:@unused").getConnectionProperties().getProperty("internal_logon"));
        assertNull(MonitorConnections.dataSource("monitor", "dummy", "jdbc:oracle:thin:@unused").getConnectionProperties().getProperty("internal_logon"));
        assertThrows(IllegalArgumentException.class, () -> MonitorConnections.dataSource(null,"dummy","unused"));
    }

    @Test void cancellingBackoffStopsWithoutAnotherConnectionAttempt() throws Exception {
        CountDownLatch waiting = new CountDownLatch(1);
        AtomicInteger attempts = new AtomicInteger();
        AtomicBoolean interrupted = new AtomicBoolean();
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection getAndValidateConnection(Connection ignored) throws SQLException {
                attempts.incrementAndGet();
                throw new SQLRecoverableException("synthetic outage");
            }
            @Override protected void waitBeforeRetry(int failures) throws InterruptedException {
                waiting.countDown();
                new CountDownLatch(1).await();
            }
        };
        Thread worker = new Thread(() -> { monitor.run(); interrupted.set(Thread.currentThread().isInterrupted()); });
        worker.setDaemon(true);
        Logger logger = Logger.getLogger(AnalysisThread.class.getName());
        boolean parent = logger.getUseParentHandlers();
        logger.setUseParentHandlers(false);
        try {
            worker.start();
            assertTrue(waiting.await(2, TimeUnit.SECONDS));
            worker.interrupt();
            worker.join(2000);
            assertFalse(worker.isAlive());
            assertTrue(interrupted.get());
            assertEquals(1, attempts.get());
        } finally {
            worker.interrupt();
            worker.join(2000);
            logger.setUseParentHandlers(parent);
        }
    }

    @Test void transientFailureRetriesButAuthenticationFailureStops() {
        AtomicInteger attempts = new AtomicInteger(), waits = new AtomicInteger();
        AnalysisThread monitor = new AnalysisThread() {
            @Override public Connection getAndValidateConnection(Connection ignored) throws SQLException {
                if (attempts.incrementAndGet() == 1) throw new SQLRecoverableException("synthetic disconnect");
                throw new SQLException("synthetic authentication failure", "28000", 1017);
            }
            @Override protected void waitBeforeRetry(int nextTry) { assertEquals(2, nextTry); waits.incrementAndGet(); }
        };
        Logger logger = Logger.getLogger(AnalysisThread.class.getName());
        boolean parent = logger.getUseParentHandlers();
        logger.setUseParentHandlers(false);
        try { monitor.run(); }
        finally { logger.setUseParentHandlers(parent); }
        assertEquals(2, attempts.get());
        assertEquals(1, waits.get());
        assertTrue(monitor.isInError());
        assertFalse(monitor.isConnected());
    }
}
