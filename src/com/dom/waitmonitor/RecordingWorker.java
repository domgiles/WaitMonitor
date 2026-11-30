package com.dom.waitmonitor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.*;

/** One owner for recording I/O. UI requests only enqueue bounded commands. */
final class RecordingWorker implements Runnable, AutoCloseable {
    interface Listener {
        void started(Path file);
        void stopped();
        void failed(Exception error);
    }
    interface WriterFactory { Writer open(Path file) throws IOException; }
    private final BlockingQueue<String> commands=new ArrayBlockingQueue<>(8);
    private final RecordingSession session=new RecordingSession();
    private final Path directory;
    private final IntSupplier interval;
    private final Consumer<PrintWriter> samples;
    private final Listener listener;
    private final WriterFactory writers;
    private volatile boolean closed;
    private Path active;

    RecordingWorker(Path directory,IntSupplier interval,Consumer<PrintWriter> samples,Listener listener) {
        this(directory,interval,samples,listener,file->Files.newBufferedWriter(file,StandardCharsets.UTF_8));
    }
    RecordingWorker(Path directory,IntSupplier interval,Consumer<PrintWriter> samples,Listener listener,WriterFactory writers) {
        this.directory=directory; this.interval=interval; this.samples=samples; this.listener=listener; this.writers=writers;
    }
    synchronized void startRecording(String prefix) {
        if(prefix==null || !prefix.matches("[A-Za-z0-9_-]{3,}")) throw new IllegalArgumentException("Invalid recording filename prefix");
        submit(prefix);
    }
    synchronized void stopRecording() { submit(""); }
    private void submit(String command) {
        if(closed) throw new IllegalStateException("Recording worker is closed");
        if(!commands.offer(command)) throw new IllegalStateException("Recording is busy; try again shortly");
    }
    @Override public void run() {
        try {
            while(!closed && !Thread.currentThread().isInterrupted()) {
                String command=commands.poll(Math.max(1,interval.getAsInt()),TimeUnit.MILLISECONDS);
                if(closed) break;
                try {
                    if(command!=null) {
                        if(command.isEmpty()) {
                            session.stop(); active=null; listener.stopped();
                        } else {
                            if(active!=null) throw new IllegalStateException("Recording is already active");
                            Path created=Files.createTempFile(directory,command+"-",".csv");
                            try {
                                session.start(writers.open(created));
                                session.write(RecordingCsv::writeHeader);
                                active=created;
                            } catch(Exception e) {
                                try { session.stop(); } catch(IOException cleanup) { e.addSuppressed(cleanup); }
                                try { Files.deleteIfExists(created); } catch(IOException cleanup) { e.addSuppressed(cleanup); }
                                throw e;
                            }
                            listener.started(active);
                        }
                    } else if(active!=null) session.write(samples);
                } catch(Exception e) {
                    active=null;
                    try { session.stop(); } catch(IOException cleanup) { e.addSuppressed(cleanup); }
                    listener.failed(e);
                }
            }
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            closed=true;
            try { session.close(); } catch(IOException e) { listener.failed(e); }
        }
    }
    @Override public synchronized void close() {
        closed=true;
        commands.clear();
        commands.offer(""); // Wake an idle worker without doing file I/O on the caller's thread.
    }
}
