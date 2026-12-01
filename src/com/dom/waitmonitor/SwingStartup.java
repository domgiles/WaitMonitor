package com.dom.waitmonitor;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;

final class SwingStartup {
    interface Action { void run() throws Exception; }
    static void run(Action action) throws Exception {
        if(SwingUtilities.isEventDispatchThread()) { action.run(); return; }
        try {
            SwingUtilities.invokeAndWait(()-> {
                try { action.run(); }
                catch(Exception e) { throw new StartupFailure(e); }
            });
        } catch(InvocationTargetException e) {
            Throwable cause=e.getCause();
            if(cause instanceof StartupFailure) throw (Exception)cause.getCause();
            if(cause instanceof Error) throw (Error)cause;
            throw new IllegalStateException("Unable to initialize display",cause);
        }
    }
    private static final class StartupFailure extends RuntimeException {
        StartupFailure(Exception cause) { super(cause); }
    }
}
