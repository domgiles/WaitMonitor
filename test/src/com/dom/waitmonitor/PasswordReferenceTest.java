package com.dom.waitmonitor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class PasswordReferenceTest {
    @Test void externalSecretIsResolvedOnlyFromTheNamedVariable() {
        assertEquals("dummy-secret",PasswordReference.resolve("env(MONITOR_PASSWORD)",name->{
            assertEquals("MONITOR_PASSWORD",name); return "dummy-secret";
        }));
    }
    @Test void missingEmptyAndMalformedReferencesAreRejected() {
        assertThrows(IllegalArgumentException.class,()->PasswordReference.resolve("env(MISSING)",name->null));
        assertThrows(IllegalArgumentException.class,()->PasswordReference.resolve("env(EMPTY)",name->""));
        for(String reference:new String[]{"env()","env(NAME","env(NAME)extra","env(BAD NAME)","env(1NAME)"}) {
            assertThrows(IllegalArgumentException.class,()->PasswordReference.resolve(reference,name->{ fail("Malformed reference must not look up secrets"); return null; }));
        }
    }
    @TempDir Path temporary;

    @Test void loadingAndSavingXmlNeverReplacesEnvironmentReferenceWithSecret() throws Exception {
        Path file=temporary.resolve("config.xml");
        String xml="<WaitMonitor xmlns='http://www.dominicgiles.com/waitmonitor'><MonitoredDatabase>"
                +"<DisplayName>Test DB</DisplayName><Username>monitor</Username><ConnectString>//unused/service</ConnectString>"
                +"<Password>env(WAITMONITOR_TEST_PASSWORD)</Password></MonitoredDatabase></WaitMonitor>";
        Files.write(file,xml.getBytes(StandardCharsets.UTF_8));
        ProcessBuilder builder=new ProcessBuilder(Paths.get(System.getProperty("java.home"),"bin","java").toString(),
                "-cp",System.getProperty("java.class.path"),ReferenceProbe.class.getName(),file.toString());
        builder.environment().put("WAITMONITOR_TEST_PASSWORD","dummy-external-password");
        Path log=temporary.resolve("probe.log");
        builder.redirectErrorStream(true).redirectOutput(log.toFile());
        Process process=builder.start();
        try {
            assertTrue(process.waitFor(10,TimeUnit.SECONDS),"Credential probe timed out");
            assertEquals(0,process.exitValue(),new String(Files.readAllBytes(log),StandardCharsets.UTF_8));
        } finally { process.destroyForcibly(); }
        String saved=new String(Files.readAllBytes(file),StandardCharsets.UTF_8);
        assertTrue(saved.contains("env(WAITMONITOR_TEST_PASSWORD)"));
        assertFalse(saved.contains("dummy-external-password"));
    }

    public static class ReferenceProbe {
        public static void main(String[] args) throws Exception {
            java.io.File file=new java.io.File(args[0]);
            com.dom.waitmonitor.jaxb.WaitMonitor config=new WaitMonitorFactory().getCPUMonitorFactory(file);
            String reference=config.getMonitoredDatabase().get(0).getPassword();
            if(!"env(WAITMONITOR_TEST_PASSWORD)".equals(reference)) throw new AssertionError("Reference changed during loading");
            if(!"dummy-external-password".equals(WaitMonitorFactory.decryptPassword(reference))) throw new AssertionError("Secret resolution failed");
            WaitMonitorFactory.saveCPUMonitorFactory(config,file);
        }
    }

    @Test void legacyEncryptedPasswordsStillResolve() throws Exception {
        String encrypted="enc("+WaitMonitorFactory.encrypt("dummy-legacy")+")";
        assertEquals("dummy-legacy",WaitMonitorFactory.decryptPassword(encrypted));
    }
}
