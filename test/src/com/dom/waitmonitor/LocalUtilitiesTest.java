package com.dom.waitmonitor;

import com.dom.util.KeyValuePair;
import com.dom.util.OracleUtilities;
import com.dom.util.graphs.ValueComparator;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalUtilitiesTest {
    @Test void equallyActiveSeriesRemainDistinctAndComparatorObeysContract() {
        ValueComparator comparator=new ValueComparator();
        KeyValuePair<String,Long> first=new KeyValuePair<>("A",5L),second=new KeyValuePair<>("B",5L);
        assertEquals(0,comparator.compare(first,first));
        assertEquals(-comparator.compare(second,first),comparator.compare(first,second));
        TreeMap<KeyValuePair<String,Long>,String> values=new TreeMap<>(comparator);
        values.put(first,"A"); values.put(second,"B"); values.put(new KeyValuePair<>("CPU",10L),"CPU");
        assertEquals(3,values.size()); assertEquals("CPU",values.firstEntry().getValue());
    }
    @Test void localOracleHelpersRetainPlatformMappingsAndVersionDetection() throws Exception {
        assertEquals(OracleUtilities.OraclePlatform.ATP,OracleUtilities.OraclePlatform.parseString("OLTP"));
        assertEquals(OracleUtilities.OraclePlatform.ATP,OracleUtilities.OraclePlatform.parseString("ATP"));
        assertEquals(OracleUtilities.OraclePlatform.ADW,OracleUtilities.OraclePlatform.parseString("DWCS"));
        assertEquals(OracleUtilities.OraclePlatform.ON_PREMISES,OracleUtilities.OraclePlatform.parseString(null));
        assertEquals(OracleUtilities.OraclePlatform.ON_PREMISES,OracleUtilities.OraclePlatform.parseString("unknown"));
        java.sql.Connection connection=SessionActivityTest.proxy(java.sql.Connection.class,(o,m,a)->
            m.getName().equals("getMetaData") ? SessionActivityTest.proxy(java.sql.DatabaseMetaData.class,(d,n,b)->26) : null);
        assertEquals(26,OracleUtilities.getOracleVersion(connection));
    }
}
