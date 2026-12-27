package com.dom.waitmonitor;

import java.nio.file.*;
import java.util.*;

/** Choices remembered between runs, kept beside the ASH acknowledgements and free of credentials. */
final class AppSettings {
    private final Path file;
    private final Properties values=new Properties();
    AppSettings(Path file) {
        this.file=file;
        if(Files.exists(file)) try(java.io.InputStream in=Files.newInputStream(file)) { values.load(in); }
        catch(java.io.IOException | IllegalArgumentException e) { values.clear(); } // An unreadable file means the defaults, never a failed start.
    }
    Theme.Appearance appearance() {
        try { return Theme.Appearance.valueOf(values.getProperty("appearance","SYSTEM")); }
        catch(IllegalArgumentException e) { return Theme.Appearance.SYSTEM; }
    }
    void setAppearance(Theme.Appearance appearance) throws Exception {
        values.setProperty("appearance",appearance.name());
        Files.createDirectories(file.toAbsolutePath().getParent());
        AtomicConfigurationFile.write(file,out->values.store(out,"Database Time Monitor preferences"));
    }
}
