package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class WalletCredentialsTest {
    @TempDir Path temporary;
    Path archive(String... names) throws Exception {
        Path file=Files.createTempFile(temporary,"wallet", ".zip");
        try(ZipOutputStream output=new ZipOutputStream(Files.newOutputStream(file))) {
            for(String name:names) { output.putNextEntry(new ZipEntry(name)); output.write("dummy-test-data".getBytes(java.nio.charset.StandardCharsets.UTF_8)); output.closeEntry(); }
        }
        return file;
    }
    @Test void independentWalletsNeverChangeGlobalConnectionPropertiesAndAreCleaned() throws Exception {
        Properties globals=(Properties)System.getProperties().clone();
        Path archive=archive("cwallet.sso","tnsnames.ora","ojdbc.properties");
        Path firstDirectory,secondDirectory;
        try(WalletCredentials first=WalletCredentials.open(archive,temporary);
            WalletCredentials second=WalletCredentials.open(archive,temporary)) {
            Properties firstProperties=MonitorConnections.dataSource("monitor","dummy","jdbc:oracle:thin:@alias",first).getConnectionProperties();
            Properties secondProperties=MonitorConnections.dataSource("monitor","dummy","jdbc:oracle:thin:@alias",second).getConnectionProperties();
            firstDirectory=Paths.get(firstProperties.getProperty("oracle.net.tns_admin"));
            secondDirectory=Paths.get(secondProperties.getProperty("oracle.net.tns_admin"));
            assertNotEquals(firstDirectory,secondDirectory);
            assertTrue(Files.isRegularFile(firstDirectory.resolve("cwallet.sso")));
            assertFalse(Files.exists(firstDirectory.resolve("ojdbc.properties")));
            assertEquals("true",firstProperties.getProperty("oracle.net.ssl_server_dn_match"));
            assertEquals(firstDirectory.toString(),firstProperties.getProperty("oracle.net.wallet_location"));
            for(String key:new String[]{"oracle.net.tns_admin","oracle.net.wallet_location","oracle.net.ssl_server_dn_match",
                    "javax.net.ssl.keyStore","javax.net.ssl.trustStore","javax.net.ssl.keyStorePassword","javax.net.ssl.trustStorePassword"})
                assertTrue(Objects.equals(globals.get(key),System.getProperty(key)),"Global property changed: " + key);
        }
        assertFalse(Files.exists(firstDirectory));
        assertFalse(Files.exists(secondDirectory));
    }
    @Test void traversalAndAbsoluteEntriesAreRejectedWithoutLeavingExtractionDirectories() throws Exception {
        for(String name:new String[]{"../escape","/escape","nested/../../escape","..\\escape","C:/escape"}) {
            Path file=archive("cwallet.sso","tnsnames.ora",name);
            assertThrows(IOException.class,()->WalletCredentials.open(file,temporary));
        }
        try(java.util.stream.Stream<Path> files=Files.list(temporary)) {
            assertFalse(files.anyMatch(Files::isDirectory));
        }
    }
    @Test void incompleteWalletsAreRejectedAndClosedWalletsCannotBeReused() throws Exception {
        Path incomplete=archive("tnsnames.ora");
        assertThrows(IOException.class,()->WalletCredentials.open(incomplete,temporary));
        WalletCredentials wallet=WalletCredentials.open(archive("cwallet.sso","tnsnames.ora"),temporary);
        wallet.close(); wallet.close();
        assertThrows(IllegalStateException.class,wallet::connectionProperties);
    }
    @Test void oversizedArchivesAreRejectedAndCleaned() throws Exception {
        Path file=temporary.resolve("large.zip");
        try(ZipOutputStream output=new ZipOutputStream(Files.newOutputStream(file))) {
            output.putNextEntry(new ZipEntry("cwallet.sso"));
            byte[] buffer=new byte[1024*1024];
            for(int i=0;i<9;i++) output.write(buffer);
        }
        assertThrows(IOException.class,()->WalletCredentials.open(file,temporary));
        try(java.util.stream.Stream<Path> files=Files.list(temporary)) { assertEquals(1,files.count()); }
    }
}
