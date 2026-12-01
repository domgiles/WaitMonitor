package com.dom.waitmonitor;

import java.sql.*;
import java.util.logging.*;
import javax.xml.bind.JAXBException;
import org.xml.sax.SAXException;

/** Normal messages are actionable and omit raw driver diagnostics; debug retains the cause. */
public final class ErrorReporter {
    private static volatile boolean debug;
    private ErrorReporter() { }
    public static void setDebug(boolean enabled) { debug=enabled; }
    public static void report(Logger logger, Level level, String context, Throwable failure) {
        if(debug) logger.log(level.intValue()<Level.INFO.intValue() ? Level.INFO : level,context + ": " + describe(failure),failure);
        else logger.log(level,context + ": " + describe(failure));
    }
    public static void startup(Throwable failure) {
        System.err.println(describe(failure));
        if(debug) failure.printStackTrace(System.err);
        else if(!describe(failure).contains("Use -debug")) System.err.println("Use -debug for diagnostic details.");
    }
    public static String describe(Throwable failure) {
        Throwable current=failure;
        for(int depth=0; depth<16 && current!=null; depth++,current=current.getCause()) {
            if(current instanceof com.dom.waitmonitor.ash.AshAccess.AcknowledgementRequired) return current.getMessage();
            if(current instanceof ConfigurationException) return current.getMessage();
            if(current instanceof SQLException) {
                SQLException sql=(SQLException)current;
                for(SQLException entry=sql;entry!=null;entry=entry.getNextException()) {
                    int code=entry.getErrorCode();
                    if(code==1017 || code==28000 || code==28001 || (entry.getSQLState()!=null && entry.getSQLState().startsWith("28")))
                        return "Database authentication failed. Check the username, password and account status.";
                    if(code==1031 || code==942) return "The database account cannot access the required monitoring views. Check its privileges.";
                }
                return "The database operation could not complete. Check the connection settings and database availability.";
            }
            if(current instanceof JAXBException || current instanceof SAXException)
                return "Configuration XML is invalid. Check the XML syntax and required database fields, including DisplayName.";
        }
        if(failure instanceof IllegalArgumentException && failure.getCause() instanceof org.apache.commons.cli.ParseException)
            return "Invalid command-line arguments. Use -h to see the available options.";
        if(failure instanceof IllegalArgumentException) return "Invalid configuration. Check required fields and password references.";
        if(failure instanceof java.io.IOException) return "File access failed. Check the file location and read/write permissions.";
        return "The operation could not complete. Use -debug for diagnostic details.";
    }
}
