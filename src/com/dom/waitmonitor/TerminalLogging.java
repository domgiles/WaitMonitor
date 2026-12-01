package com.dom.waitmonitor;

import java.nio.file.*;
import java.util.logging.*;

/** Keep diagnostics out of the alternate screen and restore logging on exit. */
final class TerminalLogging implements AutoCloseable {
    final Path path;
    private final Logger root=Logger.getLogger("");
    private final Handler[] previous;
    private final FileHandler handler;
    TerminalLogging() throws Exception {
        path=Files.createTempFile("waitmonitor-terminal-",".log");
        handler=new FileHandler(path.toString(),true);
        handler.setFormatter(new SimpleFormatter());
        previous=root.getHandlers();
        for(Handler old:previous) root.removeHandler(old);
        root.addHandler(handler);
    }
    @Override public void close() {
        root.removeHandler(handler); handler.close();
        for(Handler old:previous) root.addHandler(old);
    }
}
