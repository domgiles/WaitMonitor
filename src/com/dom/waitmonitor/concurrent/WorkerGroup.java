package com.dom.waitmonitor.concurrent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Owns a fixed set of long-running tasks. Registration never starts work. */
public final class WorkerGroup implements AutoCloseable {
    private static final Logger logger = Logger.getLogger(WorkerGroup.class.getName());
    private final List<Runnable> tasks = new ArrayList<>();
    private ExecutorService executor;
    private boolean started;
    private boolean stopped;
    private long stopTimeNanos;
    private boolean timeoutReported;

    public synchronized void add(String name, Runnable task) {
        if (started || stopped) throw new IllegalStateException("Worker registration is closed");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(task, "task");
        tasks.add(() -> {
            Thread.currentThread().setName(name);
            try {
                task.run();
            } catch (RuntimeException e) {
                com.dom.waitmonitor.ErrorReporter.report(logger, Level.SEVERE, "Background task stopped: " + name, e);
            }
        });
    }

    public synchronized void start() {
        if (started || stopped) throw new IllegalStateException("Workers cannot be restarted");
        started = true;
        if (tasks.isEmpty()) return;
        AtomicInteger sequence = new AtomicInteger();
        executor = Executors.newFixedThreadPool(tasks.size(), runnable -> {
            Thread thread = new Thread(runnable, "waitmonitor-worker-" + sequence.incrementAndGet());
            // A driver that ignores interruption must not keep the desktop JVM alive forever.
            // Cancellation is best effort until JDBC deadlines are configured as well.
            thread.setDaemon(true);
            return thread;
        });
        try {
            for (Runnable task : tasks) executor.execute(task);
        } catch (RuntimeException e) {
            requestStop();
            throw e;
        }
    }

    /** Signals every worker before any wait, including workers sleeping between retries. */
    public synchronized void requestStop() {
        if (!stopped) stopTimeNanos = System.nanoTime();
        stopped = true;
        if (executor != null) executor.shutdownNow();
    }

    public boolean awaitStopped(long timeout, TimeUnit unit) throws InterruptedException {
        if (timeout < 0) throw new IllegalArgumentException("Negative timeout");
        Objects.requireNonNull(unit, "unit");
        ExecutorService current;
        synchronized (this) { current = executor; }
        return current == null || current.awaitTermination(timeout, unit);
    }

    /** Call off the Swing event thread. The whole group shares one five-second deadline. */
    @Override public void close() {
        requestStop();
        try {
            long remaining;
            synchronized (this) {
                remaining = Math.max(0, TimeUnit.SECONDS.toNanos(5) - (System.nanoTime() - stopTimeNanos));
            }
            if (!awaitStopped(remaining, TimeUnit.NANOSECONDS)) {
                synchronized (this) {
                    if (!timeoutReported) {
                        timeoutReported = true;
                        logger.warning("Background workers did not stop within five seconds");
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
