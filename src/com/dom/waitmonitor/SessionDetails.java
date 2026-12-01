package com.dom.waitmonitor;

import java.io.*;
import java.sql.*;

/** On-demand local-instance lookups; identifiers are always bound, including serial/container. */
final class SessionDetails {
    final String information,sampledSql,currentSql,currentSqlId;
    final java.util.Map<String,String> fields;
    SessionDetails(String information,String sampledSql,String currentSql,String currentSqlId,java.util.Map<String,String> fields) {
        this.information=information; this.sampledSql=sampledSql; this.currentSql=currentSql; this.currentSqlId=currentSqlId;
        this.fields=java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(fields));
    }
    static SessionDetails read(Connection connection,SessionActivity sample) throws Exception {
        String[] parts=sample.session.split("[:/]");
        long sid=Long.parseLong(parts[0].trim()),serial=Long.parseLong(parts[1].trim());
        int container=Integer.parseInt(parts[2].trim());
        boolean containers=connection.getMetaData().getDatabaseMajorVersion()>=12;
        java.util.Map<String,String> fields=new java.util.LinkedHashMap<>();
        fields.put("Session",sample.session); fields.put("Sampled SQL ID",display(sample.sqlId));
        String currentId=null;
        String info="Session "+sample.session+"\nSampled SQL ID: "+display(sample.sqlId)+"\n";
        String sql="SELECT username,status,module,action,event,state,sql_id FROM v$session WHERE sid=? AND serial#=?"+(containers?" AND con_id=?":"");
        try(PreparedStatement statement=connection.prepareStatement(sql)) {
            statement.setQueryTimeout(10); statement.setLong(1,sid); statement.setLong(2,serial);
            if(containers) statement.setInt(3,container);
            try(ResultSet rows=statement.executeQuery()) {
                if(rows.next()) {
                    currentId=rows.getString(7);
                    fields.put("User",display(rows.getString(1))); fields.put("Status",display(rows.getString(2)));
                    fields.put("Module",display(rows.getString(3))); fields.put("Action",display(rows.getString(4)));
                    fields.put("Wait event",display(rows.getString(5))); fields.put("Wait state",display(rows.getString(6)));
                    fields.put("Current SQL ID",display(currentId));
                    info+="User: "+display(rows.getString(1))+"    Status: "+display(rows.getString(2))
                        +"\nModule: "+display(rows.getString(3))+"    Action: "+display(rows.getString(4))
                        +"\nWait event: "+display(rows.getString(5))+"    State: "+display(rows.getString(6))
                        +"\nCurrent SQL ID: "+display(currentId);
                } else {
                    info+="This session has ended or is no longer visible. Sampled details are retained.";
                    fields.put("Status","Session ended or no longer visible");
                }
            }
        }
        String sampled=text(connection,sample.sqlId,container,containers);
        String current=java.util.Objects.equals(currentId,sample.sqlId) ? sampled : text(connection,currentId,container,containers);
        return new SessionDetails(info,sampled,current,currentId,fields);
    }
    static String display(String value) { return value==null || value.isEmpty() ? "Not available" : value; }
    static String text(Connection connection,String id,int container,boolean containers) throws Exception {
        if(id==null || id.isBlank()) return "No SQL ID was captured.";
        String sql="SELECT sql_fulltext FROM (SELECT sql_fulltext FROM v$sql WHERE sql_id=?"
            +(containers?" AND con_id=?":"")+" ORDER BY last_active_time DESC NULLS LAST,child_number) WHERE ROWNUM=1";
        try(PreparedStatement statement=connection.prepareStatement(sql)) {
            statement.setQueryTimeout(10); statement.setString(1,id); if(containers) statement.setInt(2,container);
            try(ResultSet rows=statement.executeQuery()) {
                if(!rows.next()) return "SQL text is no longer in the shared pool or is not visible to this account.";
                try(Reader reader=rows.getCharacterStream(1)) {
                    if(reader==null) return "SQL text is unavailable.";
                    return boundedText(reader);
                }
            }
        }
    }
    static String boundedText(Reader reader) throws IOException {
        int limit=262144; StringBuilder text=new StringBuilder(); char[] buffer=new char[4096];
        while(text.length()<limit) {
            int count=reader.read(buffer,0,Math.min(buffer.length,limit-text.length()));
            if(count<0) return text.toString();
            text.append(buffer,0,count);
        }
        if(reader.read()!=-1) text.append("\n-- Display truncated at 262144 characters.");
        return text.toString();
    }
}
