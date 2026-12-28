package com.dom.waitmonitor.dbmonitor;


import com.dom.util.OracleUtilities;
import com.dom.util.OracleUtilities.OraclePlatform;
import com.dom.waitmonitor.Preference;
import com.dom.waitmonitor.WaitMonitorFactory;
import oracle.jdbc.OracleConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;


public class AnalysisThread implements Runnable {

    private volatile boolean connected = false;
    private volatile boolean inError = false;
    private int cpuCount = 0;
    private final SampleCalculator calculator = new SampleCalculator();
    private volatile SampleSnapshot snapshot = SampleSnapshot.empty();
    private final java.util.function.LongSupplier clock;
    private Preference preference = new Preference();
    private Preference.EventTypes currentMonitorType = Preference.EventTypes.ForegroundOnly;
    private static final Logger logger = Logger.getLogger(AnalysisThread.class.getName());
    private String connectString = null;
    private String password = null;
    private String username = null;
    private String credentials = null;
    private WalletCredentials wallet;
    private int databaseVersion = 10;
    private volatile String errorMessage = null;
    private volatile int nextTry = 1;


    public AnalysisThread(String username, String password, String connectString, String credentials, Preference preference) throws Exception, Error {
        this.clock = System::nanoTime;
        try {
            this.connectString = connectString;
            currentMonitorType = preference.getMonitoredEvents();
            this.username = username;
            this.password = WaitMonitorFactory.decryptPassword(password);
            this.preference = preference;
            this.credentials = credentials;
            logger.fine("AnalysisThread configured");
        } catch (Exception e) {
            logger.fine("Creation of AnalysisThread failed with Exception, rethrowing Exception : ");
            throw e;
        } catch (Error er) {
            logger.fine("Creation of AnalysisThread failed with Error, rethrowing Error : ");
            throw er;
        }
    }

    public Connection getAndValidateConnection(Connection connection) throws Exception {
        if (connection != null) {
            // A one-second ping can fail under workload even while the session is usable.
            // Actual monitoring queries have deadlines and feed the normal recovery path.
            if(!connection.isClosed()) return connection;
            logger.fine("Replacing a closed monitoring connection");
        }
        closeConnection(connection);
        connected = false;
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Monitoring stopped");
        Connection opened = null;
        try {
            opened = connect(username, password, connectString);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Monitoring stopped");
            ((OracleConnection) opened).setDefaultRowPrefetch(250);
            databaseVersion = OracleUtilities.getOracleVersion(opened);
            resetBaselines();
            errorMessage = null;
            inError = false;
            connected = true;
            return opened;
        } catch (Exception e) {
            closeConnection(opened);
            throw e;
        }
    }

    private void closeConnection(Connection connection) {
        ConnectionCleanup.close(connection,logger);
    }

    private void resetBaselines() { calculator.reset(); }

    /** While the database isn't answering, which of the RetryPolicy.ATTEMPTS comes next. */
    public int getNextTry() { return nextTry; }

    protected void waitBeforeRetry(int nextTry) throws InterruptedException {
        Thread.sleep(RetryPolicy.DELAY_MILLIS);
    }

    private ResultSet executeQuery(PreparedStatement statement) throws SQLException {
        statement.setQueryTimeout(10);
        return statement.executeQuery();
    }

    public AnalysisThread() { this(System::nanoTime); }
    public AnalysisThread(java.util.function.LongSupplier clock) { this.clock = java.util.Objects.requireNonNull(clock); }

    /** Returns when interrupted, or once it has given up on the database. It can then be run again. */
    public void run() {
        Connection connection = null;
        int counter = 0;
        boolean waiting = false;
        RetryPolicy.Tries tries = new RetryPolicy.Tries();
        inError = false;
        errorMessage = null;
        try {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    connection = getAndValidateConnection(connection);
                    if (Thread.currentThread().isInterrupted()) break;
                    if (counter % 10 == 0) findCPUCount(connection);
                    pollWaitEvents(connection);
                    tries.worked();
                    waiting = false;
                    Thread.sleep(preference.getRefreshRate());
                    counter++;
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    if (Thread.currentThread().isInterrupted()) break;
                    connected = false;
                    errorMessage = com.dom.waitmonitor.ErrorReporter.describe(e);
                    inError = true;
                    closeConnection(connection);
                    connection = null;
                    if (!tries.again(e)) {
                        com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Monitoring has stopped trying to reach the database",e);
                        break;
                    }
                    if (!waiting) com.dom.waitmonitor.ErrorReporter.report(logger,Level.WARNING,"Database unavailable; monitoring will retry",e);
                    waiting = true;
                    nextTry = tries.next();
                    resetBaselines();
                    counter = 0;
                    waitBeforeRetry(nextTry);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            connected = false;
            closeConnection(connection);
            if(wallet!=null) {
                try { wallet.close(); }
                catch (java.io.IOException e) { com.dom.waitmonitor.ErrorReporter.report(logger,Level.WARNING,"Unable to remove temporary wallet",e); }
                wallet=null;
            }
        }
    }


    private void findCPUCount(Connection connection) throws SQLException {
        OraclePlatform op = OracleUtilities.getPlatform(connection);
        String sqlString = null;
        if (op == OraclePlatform.ON_PREMISES) {
            sqlString = "SELECT\n" +
                    "MAX(DECODE(STAT_NAME,'NUM_CPU_CORES',VALUE,1)) CPU_CORES\n" +
                    "FROM\n" +
                    "V$OSSTAT";
        } else {
            sqlString = "select value from V$PARAMETER\n" +
                        "where name = 'cpu_count'";
        }
        logger.fine(String.format("Connecting to platform %s", op));
        try (PreparedStatement cps = connection.prepareStatement(sqlString)) {
            try (ResultSet rs = executeQuery(cps)) {
                if (rs.next()) {
                    cpuCount = rs.getInt(1);
                } else {
                    cpuCount = 1;
                }
            }
            logger.fine("CPU Count = " + cpuCount);
        } catch (SQLException sqle) {
            logger.fine("Exception thrown. Closing resources and rethrowing exception");
            throw sqle;
        }
    }

    public void print(List<WaitEvent> wel) {
        System.out.format(String.format("%1$-50s %2$20s %3$20s %4$20s\n", "Event", "Total Wait", "Time Waited", "Percentage Waited"));
        for (WaitEvent we : wel) {
            System.out.format("%1$-50s %2$-20s %3$20s %4$20s\n", we.getEvent(), we.getTotalWaits(), we.getTimeWaited(), we.getPercentageCallTime());
        }
    }

    public void print(Map<String, WaitEvent> wel) {
        System.out.format(String.format("%1$-50s %2$20s %3$20s\n", "Event", "Total Wait", "Time Waited", "Percentage Waited"));
        for (WaitEvent we : wel.values()) {
            System.out.format("%1$-50s %2$-20s %3$20s %4$20s\n", we.getEvent(), we.getTotalWaits(), we.getTimeWaited(), we.getPercentageCallTime());
        }
    }


    public Map<String, WaitEvent> getWaitEventClasses() {
        return snapshot.getClasses();
    }

    public List<WaitEvent> getWaitEvents() {
        return snapshot.getEvents();
    }

    public String getErrorMessage() { return errorMessage;}

    public boolean isInError() {return inError;}


    public SampleSnapshot getSnapshot() { return snapshot; }

    public void pollWaitEvents(Connection connection) throws SQLException {
        Preference.EventTypes requested = preference.getMonitoredEvents();
        if (requested != currentMonitorType) {
            calculator.reset();
            currentMonitorType = requested;
        }
        boolean combined = databaseVersion < 11 || requested == Preference.EventTypes.BothForegroundAndBackground;
        String suffix = combined ? "" : "_fg";
        String sql = "select event, total_waits" + suffix + ", time_waited" + suffix
                + ", wait_class from v$system_event where wait_class != 'Idle'";
        List<SampleCalculator.Counter> counters = new ArrayList<>();
        double cpu = 0;
        boolean foundCpu = false;
        try (PreparedStatement events = connection.prepareStatement(sql);
             PreparedStatement times = connection.prepareStatement("select value, stat_name from V$sys_time_model where stat_name in ('DB CPU', 'background cpu time')")) {
            try (ResultSet rows = executeQuery(events)) {
                while (rows.next()) counters.add(new SampleCalculator.Counter(rows.getString(1),rows.getString(4),rows.getLong(2),rows.getLong(3)));
            }
            try (ResultSet rows = executeQuery(times)) {
                while (rows.next()) {
                    String name=rows.getString(2);
                    if ("DB CPU".equals(name)) foundCpu = true;
                    if ("DB CPU".equals(name) || (combined && "background cpu time".equals(name))) cpu += rows.getLong(1)/10000d;
                }
            }
        }
        if (!foundCpu) throw new SQLException("DB CPU counter missing from the sample");
        snapshot = calculator.sample(counters,cpu,clock.getAsLong(),System.currentTimeMillis(),cpuCount);
    }

    public Connection connect(String username, String password, String connectString) throws Exception {
        if(credentials!=null && wallet==null) wallet=WalletCredentials.open(java.nio.file.Paths.get(credentials));
        return MonitorConnections.connect(username, password, connectString,wallet);
    }

    /** Compatibility entry point; both event and class views now come from one complete reading. */
    public void pollWaitEventClasses(Connection connection) throws SQLException { pollWaitEvents(connection); }

    public void setCpuCount(int cpuCount) {
        this.cpuCount = cpuCount;
    }

    public int getCpuCount() {
        return cpuCount;
    }

    public String getConnectString() {
        return connectString;
    }

    public String getShortConnectString() {
        int s = connectString.indexOf("@");
        return connectString.substring(s + 1, connectString.length());
    }

    public boolean isConnected() {
        return connected;
    }

    public int getDatabaseVersion() {
        return databaseVersion;
    }
}
