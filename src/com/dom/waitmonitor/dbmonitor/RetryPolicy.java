package com.dom.waitmonitor.dbmonitor;

import java.sql.*;

/**
 * Three tries, five seconds apart, and then it is up to the user. Failures that would only repeat aren't retried
 * at all: a wrong password in particular, as trying it again can lock the account.
 */
public final class RetryPolicy {
    public static final int ATTEMPTS = 3;
    public static final long DELAY_MILLIS = 5000;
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
        return true;
    }

    /** Counts the tries at one database. A connection that was working and drops gets the full number again. */
    public static final class Tries {
        private boolean working;
        private int failed;
        /** The connection has returned figures. */
        public void worked() { working = true; failed = 0; }
        /** Whether to try again after this failure. */
        public boolean again(Exception failure) {
            if (working) working = false; else failed++;
            return isRetryable(failure) && failed < ATTEMPTS;
        }
        /** The number of the next try, from 1. */
        public int next() { return failed + 1; }
    }
}
