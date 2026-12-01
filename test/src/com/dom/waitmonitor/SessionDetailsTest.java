package com.dom.waitmonitor;

import java.io.StringReader;
import java.sql.*;
import java.util.*;
import javax.swing.*;
import javax.swing.text.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.dom.waitmonitor.SessionActivityTest.proxy;

class SessionDetailsTest {
    Connection connection(boolean live,List<String> queries,List<Object> bindings) {
        return proxy(Connection.class,(o,m,a)->{
            if(m.getName().equals("getMetaData")) return proxy(DatabaseMetaData.class,(x,n,b)->n.getName().equals("getDatabaseMajorVersion")?26:null);
            if(m.getName().equals("prepareStatement")) {
                String sql=(String)a[0]; queries.add(sql);
                return proxy(PreparedStatement.class,(s,n,b)->{
                    if(n.getName().startsWith("set") && !n.getName().equals("setQueryTimeout")) bindings.add(b[1]);
                    if(n.getName().equals("setQueryTimeout")) assertEquals(10,b[0]);
                    if(n.getName().equals("executeQuery")) {
                        if(sql.contains("v$session")) return live ? SessionActivityTest.result(new Object[]{"MONITOR","ACTIVE","app","action","db file sequential read","WAITING","current"}) : SessionActivityTest.result();
                        int[] count={0};
                        return proxy(ResultSet.class,(r,k,c)->{
                            if(k.getName().equals("next")) return count[0]++==0;
                            if(k.getName().equals("getCharacterStream")) return new StringReader("select 'example' from dual");
                            return null;
                        });
                    }
                    return null;
                });
            }
            return null;
        });
    }
    @Test void bindsSessionIdentityAndSeparatesSampledFromCurrentSql() throws Exception {
        List<String> queries=new ArrayList<>(); List<Object> bindings=new ArrayList<>();
        SessionDetails result=SessionDetails.read(connection(true,queries,bindings),new SessionActivity("42:123 / 3","#10","sampled",Map.of("CPU",1L)));
        assertEquals(List.of(42L,123L,3,"sampled",3,"current",3),bindings);
        assertTrue(queries.get(0).contains("sid=? AND serial#=? AND con_id=?"));
        assertEquals("current",result.currentSqlId); assertTrue(result.information.contains("MONITOR"));
        assertEquals("select 'example' from dual",result.sampledSql);
        assertTrue(queries.stream().noneMatch(sql->sql.contains("active_session_history") || sql.contains("dba_hist")));
    }
    @Test void endedSessionStillShowsSampledSqlAndNullIdNeedsNoQuery() throws Exception {
        List<String> queries=new ArrayList<>();
        SessionDetails result=SessionDetails.read(connection(false,queries,new ArrayList<>()),new SessionActivity("42:123 / 3","#10","sampled",Map.of("CPU",1L)));
        assertTrue(result.information.contains("ended")); assertEquals(2,queries.size());
        assertEquals("No SQL ID was captured.",SessionDetails.text(null,null,3,true));
    }
    @Test void capsLargeSqlAndPreservesSmallSqlVerbatim() throws Exception {
        assertEquals("select 1",SessionDetails.boundedText(new StringReader("select 1")));
        String result=SessionDetails.boundedText(new StringReader("x".repeat(262145)));
        assertTrue(result.startsWith("x".repeat(262144))); assertTrue(result.endsWith("-- Display truncated at 262144 characters."));
    }
    @Test void readOnlySqlUsesFixedFontAndDifferentStylesForKeywordsLiteralsAndComments() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            JTextPane pane=(JTextPane)SessionDetailsDialog.sqlPane("select 'from' -- select\nfrom dual").getViewport().getView();
            assertFalse(pane.isEditable()); assertEquals(11,pane.getFont().getSize());
            assertEquals(java.awt.Font.MONOSPACED,pane.getFont().getFamily());
            StyledDocument document=pane.getStyledDocument();
            Object keyword=document.getCharacterElement(0).getAttributes().getAttribute(StyleConstants.Foreground);
            Object literal=document.getCharacterElement(8).getAttributes().getAttribute(StyleConstants.Foreground);
            Object comment=document.getCharacterElement(17).getAttributes().getAttribute(StyleConstants.Foreground);
            assertNotEquals(keyword,literal); assertNotEquals(keyword,comment);
        });
    }
}
