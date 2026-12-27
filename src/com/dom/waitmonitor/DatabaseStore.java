package com.dom.waitmonitor;

import com.dom.waitmonitor.jaxb.*;
import java.nio.file.*;
import java.util.*;

/**
 * Adds, changes and removes entries in databases.xml. Each change is made to the file as it is now, not to the
 * copy read at startup, so entries edited by hand while the application runs are kept.
 */
final class DatabaseStore {
    private interface Change { void apply(List<MonitoredDatabase> entries) throws Exception; }
    private final Path file;
    private final String title;

    /** @param file null when the database came from the command line, so changes last only for this run */
    DatabaseStore(Path file,String title) { this.file=file; this.title=title; }
    Path file() { return file; }

    /** Checks one entry on its own and scrambles a plain password, as reading the file does. */
    static void prepare(MonitoredDatabase entry) throws Exception {
        WaitMonitor single=new WaitMonitor();
        single.getMonitoredDatabase().add(entry);
        WaitMonitorFactory.validateConfiguration(single);
        WaitMonitorFactory.encryptPasswords(single);
    }
    synchronized void add(MonitoredDatabase entry) throws Exception {
        prepare(entry);
        change(entries->{ requireFreeName(entries,entry.getDisplayName(),-1); entries.add(entry); });
    }
    synchronized void replace(MonitoredDatabase previous,MonitoredDatabase entry) throws Exception {
        prepare(entry);
        change(entries->{
            int index=find(entries,previous);
            requireFreeName(entries,entry.getDisplayName(),index);
            if(index<0) entries.add(entry); else entries.set(index,entry);
        });
    }
    synchronized void remove(MonitoredDatabase entry) throws Exception {
        change(entries->{ int index=find(entries,entry); if(index>=0) entries.remove(index); });
    }
    private void change(Change change) throws Exception {
        if(file==null) return;
        WaitMonitor configuration;
        if(Files.exists(file)) configuration=ConfigurationXml.read(file);
        else { configuration=new WaitMonitor(); configuration.setTitle(title); }
        change.apply(configuration.getMonitoredDatabase());
        ConfigurationXml.save(configuration,file);
    }
    private static int find(List<MonitoredDatabase> entries,MonitoredDatabase wanted) {
        for(int i=0;i<entries.size();i++) {
            MonitoredDatabase entry=entries.get(i);
            if(Objects.equals(entry.getDisplayName(),wanted.getDisplayName()) && Objects.equals(entry.getConnectString(),wanted.getConnectString())
                && Objects.equals(entry.getUsername(),wanted.getUsername())) return i;
        }
        return -1;
    }
    private static void requireFreeName(List<MonitoredDatabase> entries,String name,int except) throws ConfigurationException {
        for(int i=0;i<entries.size();i++) if(i!=except && name.equals(entries.get(i).getDisplayName()))
            throw new ConfigurationException("The configuration file already has a database called "+name+". Choose another name.");
    }
}
