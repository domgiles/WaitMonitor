package com.dom.waitmonitor.dbmonitor;

import oracle.jdbc.pool.OracleDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Properties;

/** Connection-local deadlines; never changes JDBC or JVM global timeout defaults. */
public final class MonitorConnections {
    private MonitorConnections() { }

    public static OracleDataSource dataSource(String username, String password, String url) throws SQLException {
        if (username == null || username.trim().isEmpty() || url == null || url.trim().isEmpty()) {
            throw new IllegalArgumentException("Database username and connect string are required");
        }
        OracleDataSource source = new OracleDataSource();
        Properties properties = new Properties();
        properties.setProperty("autoCommit", "false");
        properties.setProperty("oracle.jdbc.fanEnabled", "false");
        properties.setProperty("oracle.net.CONNECT_TIMEOUT", "10000");
        properties.setProperty("oracle.net.OUTBOUND_CONNECT_TIMEOUT", "15000");
        properties.setProperty("oracle.jdbc.ReadTimeout", "20000");
        String user = username.trim();
        String lower = user.toLowerCase(Locale.ROOT);
        if (lower.endsWith(" as sysdba") || lower.endsWith(" as sysoper")) {
            int separator = lower.lastIndexOf(" as ");
            properties.setProperty("internal_logon", lower.substring(separator + 4));
            user = user.substring(0, separator).trim();
        } else if (lower.equals("sys")) {
            properties.setProperty("internal_logon", "sysdba");
        }
        source.setUser(user);
        source.setPassword(password);
        source.setURL(url);
        source.setLoginTimeout(15);
        source.setConnectionProperties(properties);
        return source;
    }

    public static Connection connect(String user, String password, String url) throws SQLException {
        return connect(user,password,url,null);
    }

    public static OracleDataSource dataSource(String user, String password, String url, WalletCredentials wallet) throws SQLException {
        OracleDataSource source=dataSource(user,password,url);
        if(wallet!=null) {
            Properties properties=source.getConnectionProperties();
            properties.putAll(wallet.connectionProperties());
            source.setConnectionProperties(properties);
        }
        return source;
    }

    public static Connection connect(String user, String password, String url, WalletCredentials wallet) throws SQLException {
        return dataSource(user,password,url,wallet).getConnection();
    }
}
