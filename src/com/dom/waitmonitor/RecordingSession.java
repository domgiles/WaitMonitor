package com.dom.waitmonitor;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Serializes recording writes with start/stop and owns the active writer. */
final class RecordingSession implements AutoCloseable {
    private PrintWriter writer;
    private boolean closed;

    synchronized void start(Path file) throws IOException {
        if (closed) throw new IllegalStateException("Recording session is closed");
        if (writer != null) throw new IllegalStateException("Recording is already active");
        start(Files.newBufferedWriter(file, StandardCharsets.UTF_8));
    }

    // Ownership transfers on success. Also allows writer failures to be tested without a disk.
    synchronized void start(Writer output) {
        if (closed) throw new IllegalStateException("Recording session is closed");
        if (writer != null) throw new IllegalStateException("Recording is already active");
        writer = new PrintWriter(output);
    }

    synchronized void write(Consumer<PrintWriter> action) throws IOException {
        if (writer == null) return;
        action.accept(writer);
        if (writer.checkError()) {
            stop();
            throw new IOException("Unable to write recording data");
        }
    }

    synchronized void stop() throws IOException {
        PrintWriter previous = writer;
        writer = null;
        if (previous != null) {
            previous.close();
            if(previous.checkError()) throw new IOException("Unable to finish recording file");
        }
    }

    @Override public synchronized void close() throws IOException {
        closed = true;
        stop();
    }
}
