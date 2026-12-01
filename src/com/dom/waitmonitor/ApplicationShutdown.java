package com.dom.waitmonitor;

import java.util.concurrent.atomic.AtomicBoolean;

/** Close resources before terminating the standalone application; never run on the EDT. */
final class ApplicationShutdown implements Runnable {
    private final AtomicBoolean started=new AtomicBoolean();
    private final Runnable cleanup,exit;
    ApplicationShutdown(Runnable cleanup,Runnable exit) { this.cleanup=cleanup; this.exit=exit; }
    @Override public void run() {
        if(!started.compareAndSet(false,true)) return;
        try { cleanup.run(); }
        finally { exit.run(); }
    }
}
