package com.dom.util;

import java.sql.*;
import java.util.logging.*;

/** Oracle metadata helpers used by WaitMonitor, extracted from SwingBench. */
public final class OracleUtilities {
    private OracleUtilities() { }
    private static final Logger logger=Logger.getLogger(OracleUtilities.class.getName());
    public static int getOracleVersion(Connection connection) throws SQLException {
        return connection.getMetaData().getDatabaseMajorVersion();
    }

    public static OraclePlatform getPlatform(Connection connection) {
        try (PreparedStatement ps = connection.prepareStatement("SELECT SYS_CONTEXT ('USERENV', 'CLOUD_SERVICE') FROM DUAL");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return OraclePlatform.parseString(rs.getString(1));
        } catch (Exception ex) {
            logger.log(Level.FINEST, "Got exception when parsing platfrom", ex);
            return OraclePlatform.ON_PREMISES;
        }
    }

    public enum OraclePlatform {
        ON_PREMISES,
        PAAS,
        ATP,
        ADW;

        public static OraclePlatform parseString(String s) {
            if (s != null) {
                switch (s) {
                    case "OLTP":
                    case "ATP":
                        return ATP;
                    case "DWCS":
                        return ADW;
                    case "PAAS":
                        return PAAS;
                    default:
                        return ON_PREMISES;
                }
            } else {
                return ON_PREMISES;
            }
        }
    }

}
