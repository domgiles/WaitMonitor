package com.dom.waitmonitor.dbmonitor;

import java.sql.*;
import java.util.concurrent.ThreadLocalRandom;

/** Retry only failures that JDBC identifies as recoverable or transient. */
public final class RetryPolicy {
    private RetryPolicy() { }

    public static boolean isRetryable(Exception failure) {
        if (!(failure instanceof SQLException)) return false;
        SQLException sql = (SQLException) failure;
        for (SQLException current = sql; current != null; current = current.getNextException()) {
            int code = current.getErrorCode();
            String state = current.getSQLState();
            if (code == 1017 || code == 28000 || code == 28001 || code == 1031 || code == 942
                    || code == 12154 || code == 17067 || code == 28759 || code == 29024 || (state != null && (state.startsWith("28") || state.startsWith("42")))) return false;
        }
        for (SQLException current = sql; current != null; current = current.getNextException()) {
            String state = current.getSQLState();
            if (current instanceof SQLRecoverableException || current instanceof SQLTransientException
                    || (state != null && state.startsWith("08"))) return true;
        }
        return false;
    }

    public static long delayMillis(int failures) {
        long cap = Math.min(30000L, 1000L << Math.min(5, Math.max(0, failures - 1)));
        return ThreadLocalRandom.current().nextLong(cap / 2, cap + 1);
    }
}
