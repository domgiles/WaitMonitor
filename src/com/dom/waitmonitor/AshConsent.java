package com.dom.waitmonitor;

import com.dom.waitmonitor.jaxb.*;
import java.nio.file.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Local acknowledgements are scoped to an endpoint and the identity actually connected to. */
final class AshConsent {
    private final Path file;
    private final Properties entries = new Properties();
    AshConsent(Path file) throws Exception {
        this.file=file;
        if(Files.exists(file)) try(java.io.InputStream in=Files.newInputStream(file)) { entries.load(in); }
    }
    static String endpoint(MonitoredDatabase db) {
        try {
            String value=db.getDisplayName()+"\n"+db.getConnectString()+"\n"+Objects.toString(db.getCredentialsLocation(),"");
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    synchronized boolean hasCandidate(MonitoredDatabase db) { return entries.containsKey(endpoint(db)); }
    synchronized boolean permits(MonitoredDatabase db,String identity) { return identity.equals(entries.getProperty(endpoint(db))); }
    synchronized void remember(MonitoredDatabase db,String identity) throws Exception {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Properties updated=new Properties(); updated.putAll(entries); updated.setProperty(endpoint(db),identity);
        AtomicConfigurationFile.write(file,out->updated.store(out,"Oracle Diagnostics Pack acknowledgement; no credentials"));
        entries.clear(); entries.putAll(updated);
    }
    static MonitoredDatabase target(WaitMonitor configuration,String name) throws ConfigurationException {
        List<MonitoredDatabase> matches=new ArrayList<>();
        for(MonitoredDatabase db:configuration.getMonitoredDatabase()) if(name.equals(db.getDisplayName())) matches.add(db);
        if(matches.size()!=1) throw new ConfigurationException("--enable-ash requires one unique, exact DisplayName: "+name);
        return matches.get(0);
    }
}
