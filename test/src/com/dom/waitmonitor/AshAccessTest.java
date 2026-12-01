package com.dom.waitmonitor;

import com.dom.waitmonitor.ash.AshAccess;
import com.dom.waitmonitor.jaxb.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class AshAccessTest {
    @TempDir Path temporary;
    MonitoredDatabase database() {
        MonitoredDatabase database=new MonitoredDatabase();
        database.setDisplayName("Test DB"); database.setUsername("monitor");
        database.setPassword("dummy"); database.setConnectString("//unused/service");
        return database;
    }
    @Test void oldConfigurationsAndDisabledSettingsNeverGrantAshAccess() {
        MonitoredDatabase database=database();
        assertFalse(AshAccess.forMonitor(database).isPresent());
        ActiveSessionHistoryType settings=new ActiveSessionHistoryType();
        database.setActiveSessionHistory(settings);
        assertFalse(AshAccess.forMonitor(database).isPresent());
        settings.setDiagnosticsPackAcknowledged(true);
        assertFalse(AshAccess.forMonitor(database).isPresent());
    }
    @Test void enablingWithoutAcknowledgementFailsBeforeStartup() {
        MonitoredDatabase database=database();
        ActiveSessionHistoryType settings=new ActiveSessionHistoryType();
        settings.setEnabled(true); database.setActiveSessionHistory(settings);
        WaitMonitor configuration=new WaitMonitor(); configuration.getMonitoredDatabase().add(database);
        assertThrows(IllegalArgumentException.class,()->WaitMonitorFactory.validateConfiguration(configuration));
        settings.setDiagnosticsPackAcknowledged(true);
        assertEquals("Test DB",AshAccess.forMonitor(database).get().getMonitorName());
    }
    @Test void acknowledgementIsPerMonitorAndSurvivesXmlRoundTrip() throws Exception {
        MonitoredDatabase first=database(),second=database(); second.setDisplayName("Other DB");
        ActiveSessionHistoryType settings=new ActiveSessionHistoryType();
        settings.setEnabled(true); settings.setDiagnosticsPackAcknowledged(true); first.setActiveSessionHistory(settings);
        WaitMonitor configuration=new WaitMonitor();
        configuration.getMonitoredDatabase().add(first); configuration.getMonitoredDatabase().add(second);
        Path file=temporary.resolve("config.xml");
        WaitMonitorFactory.saveCPUMonitorFactory(configuration,file.toFile());
        WaitMonitor reloaded=new WaitMonitorFactory().getCPUMonitorFactory(file.toFile());
        assertTrue(AshAccess.forMonitor(reloaded.getMonitoredDatabase().get(0)).isPresent());
        assertFalse(AshAccess.forMonitor(reloaded.getMonitoredDatabase().get(1)).isPresent());
    }
    @Test void unacknowledgedXmlCannotBeRewrittenOrEnableQueries() throws Exception {
        String xml="<WaitMonitor xmlns='http://www.dominicgiles.com/waitmonitor'><MonitoredDatabase>"
            +"<DisplayName>DB</DisplayName><Username>monitor</Username><Password>dummy</Password>"
            +"<ConnectString>//unused/service</ConnectString><ActiveSessionHistory enabled='true'/></MonitoredDatabase></WaitMonitor>";
        Path file=temporary.resolve("config.xml"); Files.write(file,xml.getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class,()->new WaitMonitorFactory().getCPUMonitorFactory(file.toFile()));
        assertEquals(xml,new String(Files.readAllBytes(file),StandardCharsets.UTF_8));
    }
}
