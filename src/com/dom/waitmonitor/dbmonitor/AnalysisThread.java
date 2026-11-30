package com.dom.waitmonitor.dbmonitor;


import com.dom.util.OracleUtilities;
import com.dom.util.OracleUtilities.OraclePlatform;
import com.dom.util.Utilities;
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
    private long previousBackGroundTime = 0;
    private long previousCPUTime = 0;
    private long previousDBTime = 0;
    private long previousDBTime2 = 0;
    private int trashPointer = 0;
    private List<WaitEvent> lastEvents = new ArrayList<>(10);
    private Map<String, WaitEvent> eventClasses = new HashMap<>(12);
    private Map<String, WaitEvent> events = new HashMap<>(250);
    private Map<String, WaitEvent> lastEventClasses = new HashMap<>(12);
    private Preference preference = null;
    private Preference.EventTypes currentMonitorType = Preference.EventTypes.ForegroundOnly;
    private static final int TRASHCOUNT = 3;
    private static final Logger logger = Logger.getLogger(AnalysisThread.class.getName());
    private String connectString = null;
    private String password = null;
    private String username = null;
    private String credentials = null;
    private int databaseVersion = 10;
    private volatile String errorMessage = null;


    public AnalysisThread(String username, String password, String connectString, String credentials, Preference preference) throws Exception, Error {
        try {
            this.connectString = connectString;
            currentMonitorType = preference.getMonitoredEvents();
            this.username = username;
            this.password = WaitMonitorFactory.decrypt(password.substring(password.indexOf("(") + 1, password.length() - 1));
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
        if (connection != null && !connection.isClosed() && connection.isValid(1)) return connection;
        closeConnection(connection);
        connected = false;
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Monitoring stopped");
        Connection opened = null;
        try {
            if (credentials != null) OracleUtilities.setupSecureOracleCloudProperties("SBUtilSecurePassw0rd!", credentials);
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
        if (connection == null) return;
        try { connection.close(); }
        catch (SQLException e) { logger.log(Level.FINE, "Unable to close monitoring connection", e); }
    }

    private void resetBaselines() {
        events.clear();
        eventClasses.clear();
        previousBackGroundTime = previousCPUTime = previousDBTime = previousDBTime2 = 0;
        trashPointer = 0;
    }

    protected void waitBeforeRetry(int failures) throws InterruptedException {
        Thread.sleep(RetryPolicy.delayMillis(failures));
    }

    private ResultSet executeQuery(PreparedStatement statement) throws SQLException {
        statement.setQueryTimeout(10);
        return statement.executeQuery();
    }

    public AnalysisThread() {

    }

    public void run() {
        Connection connection = null;
        int counter = 0;
        int failures = 0;
        try {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    connection = getAndValidateConnection(connection);
                    if (Thread.currentThread().isInterrupted()) break;
                    if (counter % 10 == 0) findCPUCount(connection);
                    pollWaitEventClasses(connection);
                    pollWaitEvents(connection);
                    failures = 0;
                    Thread.sleep(preference.getRefreshRate());
                    counter++;
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    if (Thread.currentThread().isInterrupted()) break;
                    connected = false;
                    errorMessage = e.getMessage();
                    inError = true;
                    closeConnection(connection);
                    connection = null;
                    if (!RetryPolicy.isRetryable(e)) {
                        logger.log(Level.SEVERE, "Monitoring stopped after a non-retryable failure", e);
                        break;
                    }
                    if (failures == 0) logger.log(Level.WARNING, "Database unavailable; monitoring will retry", e);
                    failures++;
                    resetBaselines();
                    counter = 0;
                    waitBeforeRetry(failures);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            connected = false;
            closeConnection(connection);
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
        return lastEventClasses;
    }

    public List<WaitEvent> getWaitEvents() {
        return lastEvents;
    }

    public String getErrorMessage() { return errorMessage;}

    public boolean isInError() {return inError;}


    public void pollWaitEvents(Connection connection) throws SQLException {
        String eventsSQLStatement = null;
        if (databaseVersion >= 11) {
            if (currentMonitorType == Preference.EventTypes.BothForegroundAndBackground) {
                eventsSQLStatement = "SELECT v$system_event.event, v$system_event.total_waits, v$system_event.time_waited, v$system_event.wait_class\n" +
                        "FROM v$system_event\n" +
                        "where wait_class != 'Idle'\n";
            } else {
                eventsSQLStatement = "SELECT v$system_event.event, v$system_event.total_waits_fg, v$system_event.time_waited_fg, v$system_event.wait_class\n" +
                        "FROM v$system_event\n" +
                        "where wait_class != 'Idle'\n";
            }
        } else if (databaseVersion <= 10) {
            eventsSQLStatement = "SELECT v$system_event.event, v$system_event.total_waits, v$system_event.time_waited, v$system_event.wait_class\n" +
                    "FROM v$system_event\n" +
                    "where wait_class != 'Idle'\n";
        }

        try (PreparedStatement psEvents = connection.prepareStatement(eventsSQLStatement);
             PreparedStatement psSystemTime2 = connection.prepareStatement("select value/10000 from V$sys_time_model where stat_name = 'DB CPU'")) {
            Map<String, WaitEvent> currentEvents = new HashMap<>(250);
            long deltaDBTime = 0;

            try (ResultSet rs = executeQuery(psEvents)) {
                while (rs.next()) {
                    WaitEvent lastWaitEvent;
                    lastWaitEvent = new WaitEvent(rs.getString(1), rs.getLong(2) / (preference.getRefreshRate() / 1000), rs.getLong(3) / (preference.getRefreshRate() / 1000), rs.getString(4));
                    currentEvents.put(lastWaitEvent.getEvent(), lastWaitEvent);
                    WaitEvent waitEvent = events.get(lastWaitEvent.getEvent());
                    if (waitEvent != null) {
                        waitEvent.setDelta(lastWaitEvent.getPreviousTotalWaits(), lastWaitEvent.getPreviousTimeWaited());
                    }
                }
            }
            try (ResultSet rs = executeQuery(psSystemTime2)) {
                if (rs.next()) {
                    deltaDBTime = rs.getLong(1) - previousDBTime2;
                    previousDBTime2 = rs.getLong(1);
                }

                if (trashPointer <= TRASHCOUNT) {
                    deltaDBTime = 0;
                }
            }
            List<WaitEvent> sortedList = Collections.list(Collections.enumeration(events.values()));
            Collections.sort(sortedList, Collections.reverseOrder(new WaitEventComparator()));


            List<WaitEvent> sortedEvents = new ArrayList<WaitEvent>();
            int i = 0;
            for (WaitEvent we : sortedList) {
                if (i >= 9)
                    break;
                sortedEvents.add(we);
                i++;
            }

            // scan list to add total Time Waited
//            long totalTimeWaited = 0;
//            for (WaitEvent we : sortedEvents) {
//                totalTimeWaited += we.getTimeWaited();
//            }
//            totalTimeWaited += deltaDBTime;

            long CPUTime = Math.abs(deltaDBTime) / (preference.getRefreshRate() / 1000);
            // scan list to update their percentage of wait.
            WaitEvent cpuTime = new WaitEvent("CPU Time", 0, 0, "CPU");
            cpuTime.setDelta(1, CPUTime);
            sortedEvents.add(cpuTime);

            int percTotal = 0;
            for (WaitEvent we : sortedEvents) {
                percTotal += we.getTimeWaited();
            }
            for (WaitEvent we : sortedEvents) {
                we.setPercentageCallTime(Utilities.round(((double) we.getTimeWaited() / ((double) percTotal)) * 100d, 2));
            }


            Collections.sort(sortedEvents, Collections.reverseOrder(new WaitEventComparator()));
            events = currentEvents;
            trashPointer++;
            //print(sortedEvents);
            lastEvents = sortedEvents;
        } catch (SQLException sqle) {
            logger.log(Level.FINEST, "Unexpected exception thrown in pollWaitEvents(). Closing resource and rethrowing exception", sqle);
            throw sqle;
        }
    }

    public Connection connect(String username, String password, String connectString) throws Exception {
        return MonitorConnections.connect(username, password, connectString);
    }


    public void pollWaitEventClasses(Connection connection) throws SQLException {

        String eventsSQLStatement = null;
        if (databaseVersion >= 11) {
            if (currentMonitorType == Preference.EventTypes.BothForegroundAndBackground) {
                eventsSQLStatement = "SELECT v$system_event.wait_class, sum(v$system_event.total_waits), sum(v$system_event.time_waited)\n" +
                        "FROM v$system_event\n" +
                        "where wait_class != 'Idle'\n" +
                        "group by v$system_event.wait_class";
            } else {
                eventsSQLStatement = "SELECT v$system_event.wait_class, sum(v$system_event.total_waits_fg), sum(v$system_event.time_waited_fg)\n" +
                        "FROM v$system_event\n" +
                        "where wait_class != 'Idle'\n" +
                        "group by v$system_event.wait_class";
            }
        } else if (databaseVersion <= 10) {
            eventsSQLStatement = "SELECT v$system_event.wait_class, sum(v$system_event.total_waits), sum(v$system_event.time_waited)\n" +
                    "FROM v$system_event\n" +
                    "where wait_class != 'Idle'\n" +
                    "group by v$system_event.wait_class";
        }
        try (PreparedStatement psEventClasses = connection.prepareStatement(eventsSQLStatement);
             PreparedStatement psSystemTime = connection.prepareStatement("select value/10000, stat_name from V$sys_time_model where stat_name in ('DB CPU', 'DB time', 'background cpu time')")) {

            Map<String, WaitEvent> currentEventClasses = new HashMap<String, WaitEvent>(12);
            try (ResultSet rs = executeQuery(psEventClasses)) {
                while (rs.next()) {
                    WaitEvent lastWaitEvent = null;
                    lastWaitEvent = new WaitEvent(rs.getString(1), rs.getLong(2) / (preference.getRefreshRate() / 1000), (rs.getLong(3) / (preference.getRefreshRate() / 1000)));
                    currentEventClasses.put(lastWaitEvent.getEvent(), lastWaitEvent);
                    WaitEvent waitEvent = eventClasses.get(lastWaitEvent.getEvent());
                    if (waitEvent != null) {
                        waitEvent.setDelta(lastWaitEvent.getPreviousTotalWaits(), lastWaitEvent.getPreviousTimeWaited());
                    }
                }
            }
            long deltaDBTime = 0;
            long deltaCPUTime = 0;
            long deltaBGTime = 0;
            try (ResultSet rs = executeQuery(psSystemTime)) {
                while (rs.next()) {
                    if (rs.getString(2).equals("DB time")) {
                        deltaDBTime = rs.getLong(1) - previousDBTime;
                        previousDBTime = rs.getLong(1);
                    } else if (rs.getString(2).equals("DB CPU")) {
                        deltaCPUTime = rs.getLong(1) - previousCPUTime;
                        previousCPUTime = rs.getLong(1);
                    } else if (rs.getString(2).equals("background cpu time")) {
                        deltaBGTime = rs.getLong(1) - previousBackGroundTime;
                        previousBackGroundTime = rs.getLong(1);
                    }

                }
                if (trashPointer <= TRASHCOUNT) {
                    deltaDBTime = 0;
                    deltaCPUTime = 0;
                }
            }
            List<WaitEvent> sortedList = Collections.list(Collections.enumeration(eventClasses.values()));
            Collections.sort(sortedList, Collections.reverseOrder(new WaitEventComparator()));


            HashMap sortedEventClasses = new HashMap();
            int i = 0;
            for (WaitEvent we : sortedList) {
                if (i >= 12)
                    break;
                sortedEventClasses.put(we.getEvent(), we);
                i++;
            }

            // scan list to add total Time Waited
            long totalTimeWaited = 0;
            for (WaitEvent we : sortedList) {
                totalTimeWaited += we.getTimeWaited();
            }

            long CPUTime = Math.abs(deltaCPUTime) / (preference.getRefreshRate() / 1000);

            totalTimeWaited += CPUTime;

            for (WaitEvent we : sortedList) {
                we.setPercentageCallTime(Utilities.round(((double) we.getTimeWaited() / (double) totalTimeWaited), 2));
            }
            WaitEvent cpuTime = new WaitEvent("CPU Time", 0, 0);
            cpuTime.setDelta(1, CPUTime);
            cpuTime.setPercentageCallTime(Utilities.round(((double) cpuTime.getTimeWaited() / (double) totalTimeWaited), 2));

            sortedEventClasses.put(cpuTime.getEvent(), cpuTime);

            eventClasses = currentEventClasses;
            //logger.fine( "Collected system event statistics");
            trashPointer++;
            //print(sortedEventClasses);
            lastEventClasses = sortedEventClasses;
        } catch (SQLException sqle) {
            logger.log(Level.FINEST, "Unexpected exception thrown in pollWaitEvents(). Closing resource and rethrowing exception", sqle);
            throw sqle;
        }
    }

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
