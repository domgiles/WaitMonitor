package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.AnalysisThread;
import com.dom.waitmonitor.dbmonitor.WaitEvent;
import org.junit.jupiter.api.Test;
import java.lang.reflect.*;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Calls polling methods synchronously; never constructs a live monitoring worker. */
class SamplingRegressionTest {
    private AnalysisThread monitor(int seconds, int version, Preference.EventTypes mode) throws Exception {
        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong();
        AnalysisThread monitor = new AnalysisThread(() -> clock.getAndAdd(seconds * 1_000_000_000L));
        field(monitor, "preference", new Preference(seconds, true, mode));
        field(monitor, "databaseVersion", version);
        field(monitor, "currentMonitorType", mode);
        return monitor;
    }

    private void field(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test void consecutiveSamplesCalculateWaitRatesAndCpuPercentages() throws Exception {
        AnalysisThread monitor = monitor(2, 19, Preference.EventTypes.ForegroundOnly);
        monitor.pollWaitEvents(new Jdbc(new Object[][]{{"read",100L,200L,"User I/O"}}, new Object[][]{{1000L}}).connection());
        Jdbc second = new Jdbc(new Object[][]{{"read",120L,260L,"User I/O"}}, new Object[][]{{1020L}});
        monitor.pollWaitEvents(second.connection());
        WaitEvent read = event(monitor.getWaitEvents(), "read");
        assertEquals(10, read.getTotalWaits());
        assertEquals(30, read.getTimeWaited());
        assertEquals(75.0, read.getPercentageCallTime());
        assertEquals(10, event(monitor.getWaitEvents(), "CPU Time").getTimeWaited());
        assertEquals(25.0, event(monitor.getWaitEvents(), "CPU Time").getPercentageCallTime());
        assertTrue(second.sql.get(0).contains("total_waits_fg"));
        assertEquals(2, second.closedStatements);
        assertEquals(2, second.closedResults);
    }

    @Test void topTableContainsNineLargestWaitsAndCpu() throws Exception {
        AnalysisThread monitor = monitor(1, 19, Preference.EventTypes.ForegroundOnly);
        Object[][] first = new Object[12][4], second = new Object[12][4];
        for (int i=0; i<12; i++) {
            first[i] = new Object[]{"event"+i, 100L, 100L, "Other"};
            second[i] = new Object[]{"event"+i, 110L, 100L+(i+1)*10, "Other"};
        }
        monitor.pollWaitEvents(new Jdbc(first, new Object[][]{{100L}}).connection());
        monitor.pollWaitEvents(new Jdbc(second, new Object[][]{{105L}}).connection());
        assertEquals(10, monitor.getWaitEvents().size());
        assertEquals("event11", monitor.getWaitEvents().get(0).getEvent());
        assertFalse(monitor.getWaitEvents().stream().anyMatch(e -> e.getEvent().equals("event2")));
        assertNotNull(event(monitor.getWaitEvents(), "CPU Time"));
        assertEquals(100.0, monitor.getWaitEvents().stream().mapToDouble(WaitEvent::getPercentageCallTime).sum(), 0.1);
    }

    @Test void combinedModeUsesCombinedCounters() throws Exception {
        AnalysisThread monitor = monitor(1, 19, Preference.EventTypes.BothForegroundAndBackground);
        Jdbc jdbc = new Jdbc(new Object[][]{{"read", 1L, 1L, "User I/O"}}, new Object[][]{{1L}});
        monitor.pollWaitEvents(jdbc.connection());
        assertTrue(jdbc.sql.get(0).contains("total_waits"));
        assertFalse(jdbc.sql.get(0).contains("total_waits_fg"));
    }

    @Test void oracleTenUsesCombinedCountersEvenForForegroundPreference() throws Exception {
        AnalysisThread monitor = monitor(1, 10, Preference.EventTypes.ForegroundOnly);
        Jdbc jdbc = new Jdbc(new Object[][]{{"read",1L,1L,"User I/O"}},new Object[][]{{1L}});
        monitor.pollWaitEvents(jdbc.connection());
        assertFalse(jdbc.sql.get(0).contains("total_waits_fg"));
    }

    @Test void classSamplingAggregatesWaitTimeAndCpu() throws Exception {
        AnalysisThread monitor = monitor(2,19,Preference.EventTypes.ForegroundOnly);
        monitor.pollWaitEventClasses(new Jdbc(new Object[][]{{"read",100L,200L,"User I/O"}},
                new Object[][]{{1000L,"DB CPU"},{2000L,"DB time"},{500L,"background cpu time"}}).connection());
        monitor.pollWaitEventClasses(new Jdbc(new Object[][]{{"read",120L,260L,"User I/O"}},
                new Object[][]{{1020L,"DB CPU"},{2080L,"DB time"},{510L,"background cpu time"}}).connection());
        assertEquals(30,monitor.getWaitEventClasses().get("User I/O").getTimeWaited());
        assertEquals(10,monitor.getWaitEventClasses().get("CPU Time").getTimeWaited());
    }

    @Test void queryFailurePropagatesAndClosesStatements() throws Exception {
        AnalysisThread monitor = monitor(1,19,Preference.EventTypes.ForegroundOnly);
        Jdbc jdbc = new Jdbc(new Object[0][],new Object[0][]);
        jdbc.failure = new SQLException("synthetic query failure", "08006");
        assertSame(jdbc.failure,assertThrows(SQLException.class, () -> monitor.pollWaitEvents(jdbc.connection())));
        assertEquals(2,jdbc.closedStatements);
        assertTrue(monitor.getWaitEvents().isEmpty());
    }

    @Test void combinedModeIncludesBackgroundCpuAndModeChangesResetBaselines() throws Exception {
        AnalysisThread monitor=monitor(1,19,Preference.EventTypes.BothForegroundAndBackground);
        monitor.pollWaitEvents(new Jdbc(new Object[][]{{"read",100L,100L,"User I/O"}},new Object[][]{{1000L,"DB CPU"},{500L,"background cpu time"}}).connection());
        monitor.pollWaitEvents(new Jdbc(new Object[][]{{"read",110L,110L,"User I/O"}},new Object[][]{{1020L,"DB CPU"},{510L,"background cpu time"}}).connection());
        assertEquals(30,monitor.getWaitEventClasses().get("CPU Time").getTimeWaited());
        field(monitor,"preference",new Preference(1,true,Preference.EventTypes.ForegroundOnly));
        Jdbc next=new Jdbc(new Object[][]{{"read",1000L,1000L,"User I/O"}},new Object[][]{{2000L}});
        monitor.pollWaitEvents(next.connection());
        assertTrue(next.sql.get(0).contains("total_waits_fg"));
        assertEquals(0,monitor.getWaitEventClasses().get("User I/O").getTimeWaited());
    }

    @Test void changingRefreshDoesNotRescaleTheCumulativeBaseline() throws Exception {
        AnalysisThread monitor=monitor(2,19,Preference.EventTypes.ForegroundOnly);
        monitor.pollWaitEvents(new Jdbc(new Object[][]{{"read",100L,200L,"User I/O"}},new Object[][]{{1000L}}).connection());
        field(monitor,"preference",new Preference(10,true,Preference.EventTypes.ForegroundOnly));
        monitor.pollWaitEvents(new Jdbc(new Object[][]{{"read",120L,260L,"User I/O"}},new Object[][]{{1020L}}).connection());
        assertEquals(30,monitor.getWaitEventClasses().get("User I/O").getTimeWaited());
    }

    @Test void secondQueryFailureDoesNotPublishHalfASample() throws Exception {
        AnalysisThread monitor=monitor(1,19,Preference.EventTypes.ForegroundOnly);
        monitor.pollWaitEvents(new Jdbc(new Object[][]{{"read",100L,200L,"User I/O"}},new Object[][]{{1000L}}).connection());
        com.dom.waitmonitor.dbmonitor.SampleSnapshot before=monitor.getSnapshot();
        Jdbc failed=new Jdbc(new Object[][]{{"read",120L,260L,"User I/O"}},new Object[][]{{1020L}});
        failed.failure=new SQLException("CPU query failed");
        failed.failAtQuery=2;
        assertThrows(SQLException.class,()->monitor.pollWaitEvents(failed.connection()));
        assertSame(before,monitor.getSnapshot());
        assertEquals(2,failed.closedStatements);
    }

    private WaitEvent event(List<WaitEvent> events, String name) {
        return events.stream().filter(e -> e.getEvent().equals(name)).findFirst().orElseThrow(AssertionError::new);
    }

    /** Strict JDBC double: unexpected calls fail rather than silently returning default values. */
    private static class Jdbc {
        final Object[][] waits, cpu;
        final List<String> sql = new ArrayList<>();
        int closedStatements, closedResults;
        SQLException failure;
        int failAtQuery=1, queryCount;
        Jdbc(Object[][] waits,Object[][] cpu) {
            this.waits=waits;
            this.cpu=new Object[cpu.length][];
            for(int i=0;i<cpu.length;i++) this.cpu[i]=new Object[]{((Number)cpu[i][0]).longValue()*10000, cpu[i].length>1?cpu[i][1]:"DB CPU"};
        }
        Connection connection() {
            return proxy(Connection.class,(p,m,args) -> {
                if (m.getName().equals("prepareStatement")) {
                    String query=(String)args[0]; sql.add(query);
                    return statement(query.contains("V$sys_time_model") ? cpu : waits);
                }
                throw new AssertionError("Unexpected Connection call: "+m.getName());
            });
        }
        PreparedStatement statement(Object[][] rows) {
            return proxy(PreparedStatement.class,(p,m,args) -> {
                switch(m.getName()) {
                    case "setQueryTimeout": assertEquals(10, args[0]); return null;
                    case "executeQuery": if(++queryCount==failAtQuery && failure!=null) throw failure; return result(rows);
                    case "close": closedStatements++; return null;
                    default: throw new AssertionError("Unexpected statement call: "+m.getName());
                }
            });
        }
        ResultSet result(Object[][] rows) {
            int[] cursor={-1};
            return proxy(ResultSet.class,(p,m,args) -> {
                switch(m.getName()) {
                    case "next": return ++cursor[0]<rows.length;
                    case "getString": return (String)rows[cursor[0]][(Integer)args[0]-1];
                    case "getLong": return ((Number)rows[cursor[0]][(Integer)args[0]-1]).longValue();
                    case "close": closedResults++; return null;
                    default: throw new AssertionError("Unexpected ResultSet call: "+m.getName());
                }
            });
        }
        static <T> T proxy(Class<T> type,InvocationHandler handler) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler));
        }
    }
}
