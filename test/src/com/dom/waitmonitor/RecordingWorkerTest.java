package com.dom.waitmonitor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.swing.SwingUtilities;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class RecordingWorkerTest {
    @TempDir Path directory;
    static class Events implements RecordingWorker.Listener {
        final BlockingQueue<Path> starts=new LinkedBlockingQueue<>();
        final BlockingQueue<Boolean> stops=new LinkedBlockingQueue<>();
        final BlockingQueue<Exception> failures=new LinkedBlockingQueue<>();
        public void started(Path file) { starts.add(file); }
        public void stopped() { stops.add(true); }
        public void failed(Exception error) { failures.add(error); }
    }
    Thread start(RecordingWorker worker) {
        Thread thread=new Thread(worker,"test-recording-owner");
        thread.setDaemon(true); thread.start(); return thread;
    }
    void close(RecordingWorker worker,Thread thread) throws Exception {
        worker.close(); thread.interrupt(); thread.join(2000);
        assertFalse(thread.isAlive());
    }
    @Test void identicalPrefixesCreateDifferentFilesAndNeverOverwriteEarlierRecording() throws Exception {
        Events events=new Events();
        RecordingWorker worker=new RecordingWorker(directory,()->1000,w->w.println("sample"),events);
        Thread thread=start(worker);
        try {
            worker.startRecording("waits-fixed");
            Path first=events.starts.poll(2,TimeUnit.SECONDS);
            assertNotNull(first);
            worker.stopRecording();
            assertNotNull(events.stops.poll(2,TimeUnit.SECONDS));
            byte[] saved=Files.readAllBytes(first);
            worker.startRecording("waits-fixed");
            Path second=events.starts.poll(2,TimeUnit.SECONDS);
            assertNotNull(second);
            assertNotEquals(first,second);
            worker.stopRecording();
            assertNotNull(events.stops.poll(2,TimeUnit.SECONDS));
            assertArrayEquals(saved,Files.readAllBytes(first));
            assertTrue(new String(saved,StandardCharsets.UTF_8).startsWith("Name,Time,"));
            assertTrue(events.failures.isEmpty());
        } finally { close(worker,thread); }
    }
    @Test void blockedFileOpeningDoesNotBlockSwingAndShutdownClosesTheWriter() throws Exception {
        Events events=new Events();
        CountDownLatch opening=new CountDownLatch(1), release=new CountDownLatch(1), closed=new CountDownLatch(1);
        AtomicBoolean ioOnSwing=new AtomicBoolean();
        RecordingWorker worker=new RecordingWorker(directory,()->1000,w->{},events,file->{
            ioOnSwing.set(SwingUtilities.isEventDispatchThread());
            opening.countDown();
            try {
                if(!release.await(2,TimeUnit.SECONDS)) throw new IOException("Test did not release open");
            } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
            return new StringWriter() { @Override public void close() { closed.countDown(); } };
        });
        Thread thread=start(worker);
        try {
            SwingUtilities.invokeAndWait(()->worker.startRecording("waits-fixed"));
            assertTrue(opening.await(2,TimeUnit.SECONDS));
            AtomicBoolean responsive=new AtomicBoolean();
            SwingUtilities.invokeAndWait(()->responsive.set(true));
            assertTrue(responsive.get());
            assertFalse(ioOnSwing.get());
            release.countDown();
            assertNotNull(events.starts.poll(2,TimeUnit.SECONDS));
        } finally { release.countDown(); close(worker,thread); }
        assertEquals(0,closed.getCount());
    }
    @Test void failedSampleStopsWritingAndReportsFailureOnce() throws Exception {
        Events events=new Events();
        AtomicInteger writes=new AtomicInteger();
        RecordingWorker worker=new RecordingWorker(directory,()->5,w->w.print("sample"),events,file->new Writer() {
            public void write(char[] buffer,int offset,int length) throws IOException {
                if(writes.incrementAndGet()>1) throw new IOException("synthetic disk failure");
            }
            public void flush() { }
            public void close() { }
        });
        Thread thread=start(worker);
        try {
            worker.startRecording("waits-fixed");
            assertNotNull(events.starts.poll(2,TimeUnit.SECONDS));
            assertNotNull(events.failures.poll(2,TimeUnit.SECONDS));
            worker.stopRecording();
            assertNotNull(events.stops.poll(2,TimeUnit.SECONDS));
            assertEquals(2,writes.get());
            assertTrue(events.failures.isEmpty());
        } finally { close(worker,thread); }
    }
    @Test void failedHeaderRemovesNewFileAndClosedWorkerRejectsRequests() throws Exception {
        Events events=new Events();
        RecordingWorker worker=new RecordingWorker(directory,()->100,w->{},events,file->{throw new IOException("synthetic open failure");});
        Thread thread=start(worker);
        try {
            worker.startRecording("waits-fixed");
            assertNotNull(events.failures.poll(2,TimeUnit.SECONDS));
            assertTrue(events.starts.isEmpty());
            try(java.util.stream.Stream<Path> files=Files.list(directory)) { assertEquals(0,files.count()); }
        } finally { close(worker,thread); }
        assertThrows(IllegalStateException.class,()->worker.startRecording("waits-fixed"));
    }
}
