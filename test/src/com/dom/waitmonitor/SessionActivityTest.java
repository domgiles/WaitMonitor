package com.dom.waitmonitor;

import com.dom.waitmonitor.jaxb.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SessionActivityTest {
    @TempDir Path directory;
    MonitoredDatabase database() { return new AshAccessTest().database(); }
    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type,java.lang.reflect.InvocationHandler handler) {
        return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler);
    }
    static ResultSet result(Object[]... rows) {
        int[] index={-1};
        return proxy(ResultSet.class,(object,method,args)->{
            switch(method.getName()) {
                case "next": return ++index[0]<rows.length;
                case "getString": return Objects.toString(rows[index[0]][(Integer)args[0]-1],null);
                case "getInt": return ((Number)rows[index[0]][(Integer)args[0]-1]).intValue();
                case "getLong": return ((Number)rows[index[0]][(Integer)args[0]-1]).longValue();
                default: return null;
            }
        });
    }
    Connection authorizationConnection(String identity,String pack,List<String> queries) {
        return proxy(Connection.class,(object,method,args)->{
            if(method.getName().equals("createStatement")) return proxy(Statement.class,(s,m,a)->{
                if(m.getName().equals("executeQuery")) {
                    String sql=(String)a[0]; queries.add(sql);
                    if(sql.contains("v$database")) return result(new Object[]{identity,"PDB1","instance1"});
                    if(sql.contains("v$parameter")) return result(new Object[]{pack});
                    fail("Unexpected query: "+sql);
                }
                return null;
            });
            return null;
        });
    }
    @Test void consentPersistsPerEndpointAndExactDatabaseIdentityWithoutCredentials() throws Exception {
        Path file=directory.resolve("consent.properties"); AshConsent store=new AshConsent(file);
        MonitoredDatabase db=database(); store.remember(db,"123/PDB1/instance1");
        AshConsent reloaded=new AshConsent(file);
        assertTrue(reloaded.hasCandidate(db)); assertTrue(reloaded.permits(db,"123/PDB1/instance1"));
        assertFalse(reloaded.permits(db,"456/PDB1/instance1"));
        db.setConnectString("//different/service"); assertFalse(reloaded.hasCandidate(db));
        String text=Files.readString(file); assertFalse(text.contains("dummy")); assertFalse(text.contains("unused/service"));
    }
    @Test void commandLineTargetMustBeExactAndUnambiguous() throws Exception {
        WaitMonitor config=new WaitMonitor(); MonitoredDatabase db=database(); config.getMonitoredDatabase().add(db);
        assertSame(db,AshConsent.target(config,"Test DB"));
        assertThrows(ConfigurationException.class,()->AshConsent.target(config,"test db"));
        config.getMonitoredDatabase().add(database());
        assertThrows(ConfigurationException.class,()->AshConsent.target(config,"Test DB"));
        assertEquals("Test DB",WaitMonitorMain.parseCommandLine(new String[]{"--enable-ash","Test DB"}).get(WaitMonitorMain.CommandLineOptions.ENABLE_ASH));
    }
    @Test void noConsentOrChangedIdentityStopsBeforePackOrAshAccess() throws Exception {
        MonitoredDatabase db=database(); AshConsent store=new AshConsent(directory.resolve("consents"));
        store.remember(db,"old/PDB1/instance1");
        SessionWorker worker=new SessionWorker(db,store,false); List<String> queries=new ArrayList<>();
        assertThrows(ConfigurationException.class,()->worker.authorize(authorizationConnection("new","DIAGNOSTIC",queries)));
        assertEquals(1,queries.size()); assertTrue(queries.get(0).contains("v$database"));
    }
    @Test void absentConsentAndExplicitDisableDoNotExecuteAnySql() throws Exception {
        MonitoredDatabase db=database(); AshConsent store=new AshConsent(directory.resolve("consents"));
        List<String> queries=new ArrayList<>();
        SessionWorker worker=new SessionWorker(db,store,false);
        assertThrows(ConfigurationException.class,()->worker.authorize(authorizationConnection("123","DIAGNOSTIC",queries)));
        store.remember(db,"123/PDB1/instance1");
        db.setActiveSessionHistory(new ActiveSessionHistoryType());
        assertThrows(ConfigurationException.class,()->worker.authorize(authorizationConnection("123","DIAGNOSTIC",queries)));
        assertTrue(queries.isEmpty());
    }
    @Test void explicitConsentChecksPackSettingAndSavesOnlyAfterSuccessfulCheck() throws Exception {
        MonitoredDatabase db=database(); AshConsent store=new AshConsent(directory.resolve("consents"));
        SessionWorker worker=new SessionWorker(db,store,true); List<String> queries=new ArrayList<>();
        assertThrows(ConfigurationException.class,()->worker.authorize(authorizationConnection("123","NONE",queries)));
        assertFalse(store.hasCandidate(db));
        worker.authorize(authorizationConnection("123","DIAGNOSTIC+TUNING",queries));
        assertTrue(store.permits(db,"123/PDB1/instance1"));
        assertThrows(ConfigurationException.class,()->worker.authorize(authorizationConnection("changed","DIAGNOSTIC",queries)));
        assertTrue(queries.stream().noneMatch(sql->sql.contains("active_session_history")));
    }
    @Test void queryBindsWindowAndRetainsSerialAndContainerWithImmutableTotals() throws Exception {
        List<String> query=new ArrayList<>(); List<Integer> bound=new ArrayList<>();
        PreparedStatement statement=proxy(PreparedStatement.class,(o,m,a)->{
            if(m.getName().equals("setInt")) bound.add((Integer)a[1]);
            if(m.getName().equals("setQueryTimeout")) assertEquals(10,a[0]);
            if(m.getName().equals("executeQuery")) return result(
                new Object[]{10,100,3,42,"CPU",3L,"sql1"},new Object[]{10,100,3,42,"User I/O",1L,"sql1"},
                new Object[]{10,101,3,42,"CPU",1L,"sql2"});
            return null;
        });
        Connection connection=proxy(Connection.class,(o,m,a)->{
            if(m.getName().equals("getMetaData")) return proxy(DatabaseMetaData.class,(d,n,b)->n.getName().equals("getDatabaseMajorVersion")?19:null);
            if(m.getName().equals("prepareStatement")) { query.add((String)a[0]); return statement; }
            return null;
        });
        List<SessionActivity> rows=SessionActivity.read(connection);
        assertEquals(List.of(60),bound); assertEquals(2,rows.size()); assertEquals(4,rows.get(0).samples);
        assertEquals("10:100 / 3",rows.get(0).session); assertEquals("sql1",rows.get(0).sqlId);
        assertThrows(UnsupportedOperationException.class,()->rows.get(0).activity.put("CPU",0L));
        assertTrue(query.get(0).contains("ROWNUM<=20")); assertTrue(query.get(0).contains("session_state='ON CPU'"));
        assertFalse(query.get(0).contains("dba_hist"));
    }
    @Test void rendererUsesExistingColoursAndTooltipWithoutTextInsideBars() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            SessionView.ActivityRenderer renderer=new SessionView.ActivityRenderer();
            Map<String,Long> activity=new LinkedHashMap<>(); activity.put("CPU",3L); activity.put("User I/O",1L);
            renderer.getTableCellRendererComponent(new JTable(),new SessionActivity("1","42","sql",activity),false,false,0,0);
            renderer.setSize(104,20); BufferedImage image=new BufferedImage(104,20,BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics=image.createGraphics(); renderer.paint(graphics); graphics.dispose();
            assertEquals(WaitEventKeyFrame.barColours.get("CPU").getRGB(),image.getRGB(20,10));
            assertEquals(WaitEventKeyFrame.barColours.get("User I/O").getRGB(),image.getRGB(90,10));
            assertTrue(renderer.getToolTipText().contains("CPU: 3 samples (75%)"));
        });
    }
}
