package com.dom.waitmonitor;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.logging.*;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;

class ErrorReporterTest {
    @TempDir Path temporary;
    @AfterEach void resetDebug() { ErrorReporter.setDebug(false); }

    @Test void normalLoggingOmitsThrowableAndRawDiagnosticDetails() {
        Logger logger=Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        List<LogRecord> records=new ArrayList<>();
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        });
        SQLException failure=new SQLException("dummy-secret-in-driver-diagnostic","28000",1017);
        ErrorReporter.setDebug(false);
        ErrorReporter.report(logger,Level.SEVERE,"Monitoring stopped",failure);
        assertEquals(1,records.size());
        assertNull(records.get(0).getThrown());
        assertTrue(records.get(0).getMessage().contains("authentication"));
        assertFalse(records.get(0).getMessage().contains("dummy-secret"));
        ErrorReporter.setDebug(true);
        ErrorReporter.report(logger,Level.SEVERE,"Monitoring stopped",failure);
        assertSame(failure,records.get(1).getThrown());
    }

    @Test void commonFailuresGiveActionableMessages() {
        assertTrue(ErrorReporter.describe(new SQLException("hidden",null,1031)).contains("privileges"));
        assertTrue(ErrorReporter.describe(new javax.xml.bind.JAXBException("hidden")).contains("XML"));
        assertTrue(ErrorReporter.describe(new java.io.IOException("hidden")).contains("permissions"));
        assertFalse(ErrorReporter.describe(new RuntimeException("hidden")).contains("hidden"));
    }

    @ParameterizedTest @ValueSource(booleans={false,true})
    void missingConfigExitsWithActionableMessageAndTracesOnlyWhenDebug(boolean debug) throws Exception {
        Path log=temporary.resolve("startup.log");
        List<String> command=new ArrayList<>(Arrays.asList(Paths.get(System.getProperty("java.home"),"bin","java").toString(),
                "-Djava.awt.headless=true","-cp",System.getProperty("java.class.path"),WaitMonitorMain.class.getName(),"-c","missing.xml"));
        if(debug) command.add("-debug");
        Process process=new ProcessBuilder(command).directory(temporary.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(process.waitFor(10,TimeUnit.SECONDS));
            assertNotEquals(0,process.exitValue());
        } finally { process.destroyForcibly(); }
        String output=new String(Files.readAllBytes(log),StandardCharsets.UTF_8);
        assertTrue(output.contains("Cannot read configuration file: missing.xml"),output);
        assertTrue(output.contains("Use -c <filename>"),output);
        assertEquals(debug,output.contains("at com.dom.waitmonitor."),output);
        assertFalse(output.contains("HeadlessException"),output);
    }
}
