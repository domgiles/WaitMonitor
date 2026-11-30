package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.WaitEvent;
import com.dom.waitmonitor.dbmonitor.WaitEventComparator;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.WaitMonitor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import static org.junit.jupiter.api.Assertions.*;

class CoreRegressionTest {
    @TempDir Path temporary;

    @Test void cumulativeSamplesProduceIntervalDeltas() {
        WaitEvent event = new WaitEvent("read", 100, 200, "User I/O");
        event.setDelta(107, 245);
        assertEquals(7, event.getTotalWaits());
        assertEquals(45, event.getTimeWaited());
        assertEquals("User I/O", event.getEventClass());
    }

    @Test void largeCountersRemainLongValues() {
        WaitEvent event = new WaitEvent("read", 0, 0);
        event.setDelta(4_000_000_000L, 8_000_000_000L);
        assertEquals(4_000_000_000L, event.getTotalWaits());
        assertEquals(8_000_000_000L, event.getTimeWaited());
    }

    @Test void unchangedCountersProduceZeroActivity() {
        WaitEvent event = new WaitEvent("read", 100, 200);
        event.setDelta(100, 200);
        assertEquals(0, event.getTimeWaited());
        assertEquals(0, event.getTotalWaits());
    }

    @Test void eventsRankByWaitTimeRatherThanWaitCount() {
        WaitEvent fast = new WaitEvent("fast", 0, 0);
        fast.setDelta(1000, 2);
        WaitEvent slow = new WaitEvent("slow", 0, 0);
        slow.setDelta(1, 900);
        List<WaitEvent> events = new ArrayList<>(Arrays.asList(fast, slow));
        events.sort(Collections.reverseOrder(new WaitEventComparator()));
        assertSame(slow, events.get(0));
        assertEquals(0, new WaitEventComparator().compare(slow, slow));
    }

    @Test void preferencesExposeMillisecondsAndNotifyAfterUpdates() {
        Preference preferences = new Preference(2, true, Preference.EventTypes.ForegroundOnly);
        List<Integer> observed = new ArrayList<>();
        preferences.addPreferenceListener(() -> observed.add(preferences.getRefreshRate()));
        preferences.setRefreshRate(7);
        preferences.setMonitoredEvents(Preference.EventTypes.BothForegroundAndBackground);
        preferences.setDynamicallyReset(false);
        assertEquals(Arrays.asList(7000, 7000, 7000), observed);
        assertFalse(preferences.isDynamicallyReset());
        assertEquals(Preference.EventTypes.BothForegroundAndBackground, preferences.getMonitoredEvents());
    }

    @Test void commandLineDefaultsToDatabasesXml() throws Exception {
        assertEquals("databases.xml", WaitMonitorMain.parseCommandLine(new String[0])
                .get(WaitMonitorMain.CommandLineOptions.CONFIGFILE));
    }

    @Test void commandLinePreservesConnectionAndCredentialArguments() throws Exception {
        Map<WaitMonitorMain.CommandLineOptions, Object> values = WaitMonitorMain.parseCommandLine(
                new String[]{"-c", "other.xml", "-u", "monitor", "-p", "dummy", "-cs", "//host/service", "-d", "Test DB", "-cf", "wallet.zip"});
        assertEquals("other.xml", values.get(WaitMonitorMain.CommandLineOptions.CONFIGFILE));
        assertEquals("monitor", values.get(WaitMonitorMain.CommandLineOptions.USERNAME));
        assertEquals("dummy", values.get(WaitMonitorMain.CommandLineOptions.PASSWORD));
        assertEquals("//host/service", values.get(WaitMonitorMain.CommandLineOptions.CONNECTSTRING));
        assertEquals("Test DB", values.get(WaitMonitorMain.CommandLineOptions.DISPLAYNAME));
        assertEquals("wallet.zip", values.get(WaitMonitorMain.CommandLineOptions.CREDENTIALS_FILE));
    }

    @Test void unknownCommandLineOptionIsRejected() {
        assertRejectedArguments("Unrecognized option", "--not-an-option");
    }

    @Test void missingCommandLineValueIsRejected() {
        assertRejectedArguments("Missing argument", "-u");
    }

    private void assertRejectedArguments(String expectedDiagnostic, String... arguments) {
        // These tests run sequentially. Restore stdout even if an assertion fails.
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try (PrintStream output = new PrintStream(captured)) {
            System.setOut(output);
            assertThrows(RuntimeException.class, () -> WaitMonitorMain.parseCommandLine(arguments));
        } finally {
            System.setOut(original);
        }
        String diagnostic = new String(captured.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(diagnostic.contains(expectedDiagnostic), diagnostic);
        assertTrue(diagnostic.contains("usage:"), diagnostic);
    }

    @Test void legacyCiphertextRemainsDecryptable() throws Exception {
        // Fixed fixture generated independently of this test, not from the production encrypt method.
        assertEquals("baseline-password", WaitMonitorFactory.decrypt("07/U56XFy8pb2Wq6VU/D7Bh4zQHyPJ2a"));
    }

    @Test void passwordConversionIsIdempotent() throws Exception {
        WaitMonitor configuration = new WaitMonitor();
        MonitoredDatabase database = new MonitoredDatabase();
        database.setPassword("dummy-test-password");
        configuration.getMonitoredDatabase().add(database);
        assertTrue(WaitMonitorFactory.encryptPasswords(configuration));
        String encrypted = database.getPassword();
        assertTrue(encrypted.startsWith("enc("));
        assertFalse(WaitMonitorFactory.encryptPasswords(configuration));
        assertEquals(encrypted, database.getPassword());
        assertEquals("dummy-test-password", WaitMonitorFactory.decrypt(encrypted.substring(4, encrypted.length() - 1)));
    }

    private Path xml(String contents) throws Exception {
        Path file = temporary.resolve("databases.xml");
        Files.write(file, contents.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    @Test void validXmlLoadsMultipleDatabasesAndMigratesPlaintext() throws Exception {
        Path file = xml("<WaitMonitor xmlns='http://www.dominicgiles.com/waitmonitor' Title='Regression'>"
                + database("one") + database("two") + "</WaitMonitor>");
        WaitMonitorFactory factory = new WaitMonitorFactory();
        WaitMonitor loaded = factory.getCPUMonitorFactory(file.toFile());
        assertEquals("Regression", loaded.getTitle());
        assertEquals(2, loaded.getMonitoredDatabase().size());
        assertEquals("//host/one", loaded.getMonitoredDatabase().get(0).getConnectString());
        assertEquals("wallet.zip", loaded.getMonitoredDatabase().get(0).getCredentialsLocation());
        assertEquals("Monitor one", loaded.getMonitoredDatabase().get(0).getDisplayName());
        assertFalse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("dummy-plain"));
        byte[] saved = Files.readAllBytes(file);
        WaitMonitor reloaded = factory.getCPUMonitorFactory(file.toFile());
        assertEquals(2, reloaded.getMonitoredDatabase().size());
        assertArrayEquals(saved, Files.readAllBytes(file), "Already encrypted files should not be rewritten");
    }

    private String database(String service) {
        return "<MonitoredDatabase><Username>monitor</Username><Password>dummy-plain</Password>"
                + "<DisplayName>Monitor " + service + "</DisplayName><ConnectString>//host/" + service
                + "</ConnectString><CredentialsLocation>wallet.zip</CredentialsLocation></MonitoredDatabase>";
    }

    @Test void wrongNamespaceIsRejectedWithoutChangingFile() throws Exception {
        Path file = xml("<WaitMonitor>" + database("one") + "</WaitMonitor>");
        byte[] before = Files.readAllBytes(file);
        assertThrows(Exception.class, () -> new WaitMonitorFactory().getCPUMonitorFactory(file.toFile()));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test void missingRequiredDatabaseFieldIsRejected() throws Exception {
        Path file = xml("<WaitMonitor xmlns='http://www.dominicgiles.com/waitmonitor'><MonitoredDatabase>"
                + "<DisplayName>Test DB</DisplayName><Username>monitor</Username><ConnectString>//host/service</ConnectString></MonitoredDatabase></WaitMonitor>");
        assertThrows(Exception.class, () -> new WaitMonitorFactory().getCPUMonitorFactory(file.toFile()));
    }
    @ParameterizedTest
    @ValueSource(strings = {"", "<DisplayName/>", "<DisplayName> </DisplayName>", "<DisplayName>\t\n </DisplayName>"})
    void missingOrBlankDisplayNameIsRejectedWithoutRewritingXml(String displayName) throws Exception {
        Path file = xml("<WaitMonitor xmlns='http://www.dominicgiles.com/waitmonitor'>"
                + database("one").replace("<DisplayName>Monitor one</DisplayName>", displayName) + "</WaitMonitor>");
        byte[] before = Files.readAllBytes(file);
        assertThrows(Exception.class, () -> new WaitMonitorFactory().getCPUMonitorFactory(file.toFile()));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test void programmaticConfigurationRequiresDisplayNamesBeforeStartup() {
        WaitMonitor configuration = new WaitMonitor();
        MonitoredDatabase database = new MonitoredDatabase();
        configuration.getMonitoredDatabase().add(database);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> WaitMonitorFactory.validateDisplayNames(configuration));
        assertTrue(error.getMessage().contains("DisplayName"));
        database.setDisplayName(" ");
        assertThrows(IllegalArgumentException.class, () -> WaitMonitorFactory.validateDisplayNames(configuration));
        database.setDisplayName("Production");
        assertDoesNotThrow(() -> WaitMonitorFactory.validateDisplayNames(configuration));
    }

}
