package com.dom.waitmonitor;

import com.dom.waitmonitor.jaxb.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ConfigurationSafetyTest {
    @TempDir Path temporary;
    private WaitMonitor configuration() {
        WaitMonitor config=new WaitMonitor();
        MonitoredDatabase database=new MonitoredDatabase();
        database.setDisplayName("Production \u03a9");
        database.setUsername("monitor");
        database.setPassword("dummy-password");
        database.setConnectString("//unused/service");
        config.getMonitoredDatabase().add(database);
        return config;
    }
    @Test void missingFileIsAnExplicitError() {
        IOException error=assertThrows(IOException.class,()->new WaitMonitorFactory().getCPUMonitorFactory(temporary.resolve("missing.xml").toFile()));
        assertTrue(error.getMessage().contains("missing"));
    }
    @Test void externalEntityAndDoctypeAreRejectedWithoutChangingConfiguration() throws Exception {
        Path secret=temporary.resolve("external.txt");
        Files.write(secret,"dummy-secret".getBytes(StandardCharsets.UTF_8));
        Path file=temporary.resolve("config.xml");
        String xml="<!DOCTYPE WaitMonitor [<!ENTITY external SYSTEM '"+secret.toUri()+"'>]>"
                +"<WaitMonitor xmlns='http://www.dominicgiles.com/waitmonitor'><MonitoredDatabase>"
                +"<DisplayName>&external;</DisplayName><Username>monitor</Username><Password>dummy</Password>"
                +"<ConnectString>//unused/service</ConnectString></MonitoredDatabase></WaitMonitor>";
        Files.write(file,xml.getBytes(StandardCharsets.UTF_8));
        byte[] original=Files.readAllBytes(file);
        assertThrows(Exception.class,()->new WaitMonitorFactory().getCPUMonitorFactory(file.toFile()));
        assertArrayEquals(original,Files.readAllBytes(file));
    }
    @Test void failedStagedWritePreservesOriginalAndRemovesTemporaryFile() throws Exception {
        Path file=temporary.resolve("config.xml");
        Files.write(file,"original".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class,()->AtomicConfigurationFile.write(file,output->{
            output.write("partial".getBytes(StandardCharsets.UTF_8));
            throw new IOException("synthetic disk failure");
        }));
        assertEquals("original",new String(Files.readAllBytes(file),StandardCharsets.UTF_8));
        try(java.util.stream.Stream<Path> files=Files.list(temporary)) { assertEquals(1,files.count()); }
    }
    @Test void invalidConfigurationCannotOverwriteExistingFile() throws Exception {
        Path file=temporary.resolve("config.xml");
        Files.write(file,"original".getBytes(StandardCharsets.UTF_8));
        WaitMonitor invalid=configuration();
        invalid.getMonitoredDatabase().get(0).setUsername("");
        assertThrows(IllegalArgumentException.class,()->WaitMonitorFactory.saveCPUMonitorFactory(invalid,file.toFile()));
        assertEquals("original",new String(Files.readAllBytes(file),StandardCharsets.UTF_8));
    }
    @Test void utf8RoundTripPreservesNamesAndFilePermissions() throws Exception {
        Path file=temporary.resolve("config.xml");
        Files.write(file,new byte[0]);
        Set<java.nio.file.attribute.PosixFilePermission> permissions=null;
        if(Files.getFileAttributeView(file,PosixFileAttributeView.class)!=null) {
            permissions=java.nio.file.attribute.PosixFilePermissions.fromString("rw-------");
            Files.setPosixFilePermissions(file,permissions);
        }
        WaitMonitorFactory.saveCPUMonitorFactory(configuration(),file.toFile());
        WaitMonitor loaded=new WaitMonitorFactory().getCPUMonitorFactory(file.toFile());
        assertEquals("Production \u03a9",loaded.getMonitoredDatabase().get(0).getDisplayName());
        if(permissions!=null) assertEquals(permissions,Files.getPosixFilePermissions(file));
    }
    @Test void malformedEncryptedPasswordsFailBeforeAnyRewrite() {
        for(String password:Arrays.asList("enc(","enc()","enc(not-base64)","enc(AAAA)")) {
            WaitMonitor config=configuration();
            config.getMonitoredDatabase().get(0).setPassword(password);
            IllegalArgumentException error=assertThrows(IllegalArgumentException.class,()->WaitMonitorFactory.validateConfiguration(config));
            assertFalse(error.getMessage().contains(password));
        }
    }
    @Test void emptyAndIncompleteConfigurationsAreRejected() {
        assertThrows(IllegalArgumentException.class,()->WaitMonitorFactory.validateConfiguration(new WaitMonitor()));
        WaitMonitor config=configuration();
        config.getMonitoredDatabase().get(0).setPassword(null);
        assertThrows(IllegalArgumentException.class,()->WaitMonitorFactory.validateConfiguration(config));
    }
}
