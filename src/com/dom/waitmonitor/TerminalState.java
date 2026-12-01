package com.dom.waitmonitor;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Preserve complete POSIX state, including flags not represented by the terminal backend. */
final class TerminalState implements AutoCloseable {
    private final String state;
    private final AtomicBoolean restored=new AtomicBoolean();
    private TerminalState(String state) { this.state=state; }
    static TerminalState capture() throws Exception {
        if(System.getProperty("os.name","").startsWith("Windows")) return new TerminalState(null);
        Process process=new ProcessBuilder("stty","-g").redirectInput(ProcessBuilder.Redirect.INHERIT)
            .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        if(!process.waitFor(3,TimeUnit.SECONDS)) {
            process.destroyForcibly(); throw new ConfigurationException("Unable to save terminal settings: stty timed out.");
        }
        String state=new String(process.getInputStream().readNBytes(4096),StandardCharsets.US_ASCII).trim();
        if(process.exitValue()!=0 || state.isEmpty()) throw new ConfigurationException("Unable to save terminal settings. Run from an interactive terminal with stty available.");
        return new TerminalState(state);
    }
    @Override public void close() {
        if(state==null || !restored.compareAndSet(false,true)) return;
        try {
            Process process=new ProcessBuilder("stty",state).redirectInput(ProcessBuilder.Redirect.INHERIT)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!process.waitFor(3,TimeUnit.SECONDS)) { process.destroyForcibly(); throw new java.io.IOException("stty restore timed out"); }
            if(process.exitValue()!=0) throw new java.io.IOException("stty restore failed");
        } catch(Exception failure) {
            if(failure instanceof InterruptedException) Thread.currentThread().interrupt();
            System.err.println("Unable to restore terminal settings; run 'stty sane' if input behaves incorrectly.");
        }
    }
}
