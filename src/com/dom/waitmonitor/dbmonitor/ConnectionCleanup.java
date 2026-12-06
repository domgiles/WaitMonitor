package com.dom.waitmonitor.dbmonitor;

import com.dom.waitmonitor.ErrorReporter;
import java.sql.*;
import java.util.logging.*;

/** Cancellation during JDBC logoff is expected; unrelated close errors remain diagnostic. */
public final class ConnectionCleanup {
    private ConnectionCleanup() { }
    public static boolean isExpectedInterruption(Throwable failure) {
        if(!Thread.currentThread().isInterrupted()) return false;
        for(int depth=0;failure!=null && depth<16;depth++,failure=failure.getCause()) {
            if(failure instanceof SQLException && ((SQLException)failure).getErrorCode()==18730) return true;
            if(failure instanceof java.nio.channels.ClosedByInterruptException || failure instanceof InterruptedException) return true;
            if(failure instanceof java.io.InterruptedIOException && !(failure instanceof java.net.SocketTimeoutException)) return true;
        }
        return false;
    }
    public static void close(Connection connection,Logger logger) {
        if(connection==null) return;
        try { connection.close(); }
        catch(SQLException failure) {
            if(isExpectedInterruption(failure)) logger.fine("Monitoring connection close interrupted during shutdown");
            else ErrorReporter.report(logger,Level.FINE,"Unable to close monitoring connection",failure);
        }
    }
}
