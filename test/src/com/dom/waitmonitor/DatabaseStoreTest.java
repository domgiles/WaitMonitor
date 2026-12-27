package com.dom.waitmonitor;

import com.dom.waitmonitor.jaxb.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseStoreTest {
    @TempDir Path directory;
    private static MonitoredDatabase entry(String name,String password) {
        MonitoredDatabase entry=new MonitoredDatabase();
        entry.setDisplayName(name); entry.setUsername("monitor"); entry.setPassword(password); entry.setConnectString("//"+name+"/service"); return entry;
    }
    private static List<String> names(Path file) throws Exception { return ConfigurationXml.read(file).getMonitoredDatabase().stream().map(MonitoredDatabase::getDisplayName).toList(); }

    @Test void theFirstDatabaseCreatesTheFileWithoutAPlainPassword() throws Exception {
        Path file=directory.resolve("databases.xml");
        new DatabaseStore(file,"My databases").add(entry("One","dummy-secret"));
        assertEquals(List.of("One"),names(file)); assertEquals("My databases",ConfigurationXml.read(file).getTitle());
        assertFalse(Files.readString(file).contains("dummy-secret"));
        assertEquals("dummy-secret",WaitMonitorFactory.decryptPassword(ConfigurationXml.read(file).getMonitoredDatabase().get(0).getPassword()));
    }
    @Test void aDatabaseAddedToTheFileByHandSurvivesLaterChanges() throws Exception {
        Path file=directory.resolve("databases.xml"); DatabaseStore store=new DatabaseStore(file,"T");
        MonitoredDatabase one=entry("One","p"); store.add(one);
        WaitMonitor byHand=ConfigurationXml.read(file); byHand.getMonitoredDatabase().add(entry("By hand","enc(x)")); ConfigurationXml.save(byHand,file);
        store.add(entry("Two","p")); store.remove(one);
        assertEquals(List.of("By hand","Two"),names(file));
    }
    @Test void theLastDatabaseCanBeRemovedAndTheFileReadAgain() throws Exception {
        Path file=directory.resolve("databases.xml"); DatabaseStore store=new DatabaseStore(file,"T"); MonitoredDatabase one=entry("One","p");
        store.add(one); store.remove(one);
        assertEquals(List.of(),names(file));
        assertTrue(WaitMonitorMain.desktopConfiguration(file.toFile(),true).getMonitoredDatabase().isEmpty());
        assertThrows(IllegalArgumentException.class,()->new WaitMonitorFactory().getCPUMonitorFactory(file.toFile()),"Terminal mode still needs a database");
    }
    @Test void replacingKeepsItsPlaceAndNamesStayUnique() throws Exception {
        Path file=directory.resolve("databases.xml"); DatabaseStore store=new DatabaseStore(file,"T");
        MonitoredDatabase one=entry("One","p"); store.add(one); store.add(entry("Two","p"));
        store.replace(one,entry("Renamed","p")); assertEquals(List.of("Renamed","Two"),names(file));
        String before=Files.readString(file);
        assertThrows(ConfigurationException.class,()->store.add(entry("Two","p")));
        assertThrows(ConfigurationException.class,()->store.replace(entry("Renamed","p"),entry("Two","p")));
        assertEquals(before,Files.readString(file));
    }
    @Test void environmentReferencesAreKeptAndMissingOnesRefused() throws Exception {
        Path file=directory.resolve("databases.xml"); DatabaseStore store=new DatabaseStore(file,"T");
        assertThrows(IllegalArgumentException.class,()->store.add(entry("One","env(WAITMONITOR_NO_SUCH_VARIABLE)"))); assertFalse(Files.exists(file));
        store.add(entry("Path","env(PATH)")); assertEquals("env(PATH)",ConfigurationXml.read(file).getMonitoredDatabase().get(0).getPassword());
    }
    @Test void commandLineDatabasesAreNeverWritten() throws Exception {
        MonitoredDatabase one=entry("One","p"); DatabaseStore store=new DatabaseStore(null,"T");
        store.add(one); store.remove(one);
        try(var files=Files.list(directory)) { assertEquals(0,files.count()); }
    }
    @Test void onlyTheDefaultFileMayBeMissing() throws Exception {
        java.io.File missing=directory.resolve("missing.xml").toFile();
        assertTrue(WaitMonitorMain.desktopConfiguration(missing,false).getMonitoredDatabase().isEmpty());
        assertThrows(ConfigurationException.class,()->WaitMonitorMain.desktopConfiguration(missing,true));
    }
}
