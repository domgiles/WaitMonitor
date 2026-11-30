package com.dom.waitmonitor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class RecordingSessionTest {
    @TempDir Path temporary;

    @Test void closeFlushesRecordingAndPreventsRestart() throws Exception {
        Path file = temporary.resolve("record.csv");
        RecordingSession session = new RecordingSession();
        session.start(file);
        session.write(writer -> writer.println("sample,42"));
        session.close();
        session.close();
        session.write(writer -> fail("Closed recording must not accept more data"));
        assertEquals("sample,42" + System.lineSeparator(), new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        assertThrows(IllegalStateException.class, () -> session.start(file));
    }

    @Test void stoppingRecordingAllowsAnotherFile() throws Exception {
        try (RecordingSession session = new RecordingSession()) {
            StringWriter first = new StringWriter(), second = new StringWriter();
            session.start(first);
            session.write(writer -> writer.print("one"));
            session.stop();
            session.start(second);
            session.write(writer -> writer.print("two"));
            session.stop();
            assertEquals("one", first.toString());
            assertEquals("two", second.toString());
        }
    }

    @Test void failedWritesAreReportedAndWriterIsClosed() throws Exception {
        AtomicInteger closes = new AtomicInteger();
        Writer failed = new Writer() {
            @Override public void write(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("synthetic disk failure");
            }
            @Override public void flush() { }
            @Override public void close() { closes.incrementAndGet(); }
        };
        try (RecordingSession session = new RecordingSession()) {
            session.start(failed);
            assertThrows(IOException.class, () -> session.write(writer -> writer.print("sample")));
            session.write(writer -> fail("Failed recording must be stopped"));
        }
        assertEquals(1, closes.get());
    }

    @Test void closeFailuresAreReportedRatherThanSilentlyIgnored() throws Exception {
        RecordingSession session=new RecordingSession();
        session.start(new StringWriter() {
            @Override public void close() throws IOException { throw new IOException("synthetic close failure"); }
        });
        assertThrows(IOException.class,session::stop);
        session.close();
    }

    @Test void stoppingWaitsForAnInProgressWriteWithoutClosingUnderIt() throws Exception {
        CountDownLatch writing = new CountDownLatch(1), release = new CountDownLatch(1);
        StringWriter output = new StringWriter();
        RecordingSession session = new RecordingSession();
        session.start(output);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> write = pool.submit(() -> {
                try {
                    session.write(writer -> {
                        writing.countDown();
                        try {
                            if (!release.await(2, TimeUnit.SECONDS)) throw new AssertionError("Write was not released");
                        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
                        writer.print("complete");
                    });
                } catch (IOException e) { throw new AssertionError(e); }
            });
            assertTrue(writing.await(2, TimeUnit.SECONDS));
            Future<?> close = pool.submit((Callable<Void>) () -> { session.close(); return null; });
            release.countDown();
            write.get(2, TimeUnit.SECONDS);
            close.get(2, TimeUnit.SECONDS);
            assertEquals("complete", output.toString());
        } finally {
            release.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
            session.close();
        }
    }
}
