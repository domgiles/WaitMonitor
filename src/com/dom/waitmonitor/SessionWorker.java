package com.dom.waitmonitor;

import com.dom.waitmonitor.ash.AshAccess;
import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.*;
import java.nio.file.Paths;
import java.sql.*;
import java.util.*;
import java.util.logging.*;

/** Owns a separate JDBC connection. Overview monitoring never depends on this worker. */
final class SessionWorker implements Runnable {
    final MonitoredDatabase database;
    final AshConsent consent;
    final boolean newlyConfirmed;
    private String confirmedIdentity;
    volatile boolean selected;
    volatile List<SessionActivity> rows=List.of();
    volatile String status="Select Sessions to load recent activity";
    volatile Runnable changed=()->{};
    private final java.util.concurrent.Semaphore again=new java.util.concurrent.Semaphore(0);
    private volatile boolean stopped;
    SessionWorker(MonitoredDatabase database,AshConsent consent,boolean newlyConfirmed) {
        this.database=database; this.consent=consent; this.newlyConfirmed=newlyConfirmed;
    }
    private final java.util.concurrent.ArrayBlockingQueue<DetailRequest> requests=new java.util.concurrent.ArrayBlockingQueue<>(1);
    private volatile boolean detailsAvailable;
    private static final class DetailRequest {
        final SessionActivity sample;
        final java.util.function.BiConsumer<SessionDetails,Exception> completion;
        DetailRequest(SessionActivity sample,java.util.function.BiConsumer<SessionDetails,Exception> completion) {
            this.sample=sample; this.completion=completion;
        }
        void execute(Connection connection) {
            try { completion.accept(SessionDetails.read(connection,sample),null); }
            catch(Exception failure) { completion.accept(null,failure); }
        }
    }
    synchronized boolean requestDetails(SessionActivity sample,java.util.function.BiConsumer<SessionDetails,Exception> completion) {
        return detailsAvailable && requests.offer(new DetailRequest(sample,completion));
    }
    private synchronized void stopDetails(Exception failure) {
        detailsAvailable=false;
        DetailRequest pending;
        while((pending=requests.poll())!=null) pending.completion.accept(null,failure);
    }
    static String identity(Connection connection) throws SQLException {
        try(Statement statement=connection.createStatement()) {
            statement.setQueryTimeout(10);
            try(ResultSet rs=statement.executeQuery("SELECT dbid, SYS_CONTEXT('USERENV','CON_NAME'), SYS_CONTEXT('USERENV','INSTANCE_NAME') FROM v$database")) {
                if(!rs.next()) throw new SQLException("Database identity unavailable");
                return rs.getString(1)+"/"+rs.getString(2)+"/"+rs.getString(3);
            }
        }
    }
    void authorize(Connection connection) throws Exception {
        boolean xml=AshAccess.forMonitor(database).isPresent();
        if(!xml && !newlyConfirmed && (database.getActiveSessionHistory()!=null || consent==null || !consent.hasCandidate(database)))
            throw new ConfigurationException("ASH is disabled for this monitor. Explicit Diagnostics Pack acknowledgement is required.");
        String identity=identity(connection);
        if(newlyConfirmed && confirmedIdentity!=null && !confirmedIdentity.equals(identity))
            throw new ConfigurationException("Database identity changed after ASH acknowledgement. Restart and acknowledge the new database.");
        if(!xml && !newlyConfirmed && !consent.permits(database,identity))
            throw new ConfigurationException("ASH consent does not match this database. Use --enable-ash to acknowledge it again.");
        try(Statement statement=connection.createStatement()) {
            statement.setQueryTimeout(10);
            try(ResultSet rs=statement.executeQuery("SELECT value FROM v$parameter WHERE name='control_management_pack_access'")) {
                if(!rs.next() || !rs.getString(1).toUpperCase(Locale.ROOT).contains("DIAGNOSTIC"))
                    throw new ConfigurationException("ASH unavailable: CONTROL_MANAGEMENT_PACK_ACCESS does not enable Diagnostics Pack.");
            }
        }
        if(newlyConfirmed && confirmedIdentity==null) {
            consent.remember(database,identity);
            confirmedIdentity=identity;
        }
    }
    /** Whether it has given up on the database, and waits to be told to try again. */
    boolean stopped() { return stopped; }
    synchronized void retry() {
        if(!stopped) return;
        status="Connecting"; stopped=false; again.release(); changed.run();
    }
    @Override public void run() {
        RetryPolicy.Tries tries=new RetryPolicy.Tries();
        try {
        while(!Thread.currentThread().isInterrupted()) {
            try {
                // CLI consent is persisted promptly, even while the overview is selected.
                if(!selected && !newlyConfirmed) { Thread.sleep(250); continue; }
                try(WalletCredentials wallet=database.getCredentialsLocation()==null ? null : WalletCredentials.open(Paths.get(database.getCredentialsLocation()));
                    Connection connection=MonitorConnections.connect(database.getUsername(),WaitMonitorFactory.decryptPassword(database.getPassword()),
                        "jdbc:oracle:thin:@"+database.getConnectString(),wallet)) {
                    authorize(connection);
                    detailsAvailable=true;
                    long nextPoll=0;
                    while(!Thread.currentThread().isInterrupted()) {
                        DetailRequest request=requests.poll();
                        if(request!=null) request.execute(connection);
                        if(selected && System.nanoTime()>=nextPoll) {
                            rows=SessionActivity.read(connection); tries.worked();
                            status="Updated "+java.time.LocalTime.now().withNano(0)+" | last 60 seconds | top 20 | local instance | active samples";
                            changed.run();
                            nextPoll=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
                        }
                        Thread.sleep(250);
                    }
                }
            } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
            catch(Exception e) {
                if(ConnectionCleanup.isExpectedInterruption(e)) return;
                stopDetails(e);
                rows=List.of(); status=ErrorReporter.describe(e); changed.run();
                ErrorReporter.report(Logger.getLogger(SessionWorker.class.getName()),Level.WARNING,"Session activity unavailable",e);
                try {
                    if(tries.again(e)) Thread.sleep(RetryPolicy.DELAY_MILLIS);
                    else { stopped=true; changed.run(); again.acquire(); tries=new RetryPolicy.Tries(); }
                }
                catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
        }
        } finally { stopDetails(new ConfigurationException("Session monitoring has stopped. Close this window and reconnect to try again.")); }
    }
}
