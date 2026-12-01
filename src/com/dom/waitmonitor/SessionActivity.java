package com.dom.waitmonitor;

import java.sql.*;
import java.util.*;

/** Immutable rows: activity is the distribution of ASH samples, not elapsed wait time. */
final class SessionActivity {
    final String session,user,sqlId;
    final Map<String,Long> activity;
    final long samples;
    SessionActivity(String session,String user,String sqlId,Map<String,Long> activity) {
        this.session=session; this.user=user; this.sqlId=sqlId;
        this.activity=Collections.unmodifiableMap(new LinkedHashMap<>(activity));
        this.samples=activity.values().stream().mapToLong(Long::longValue).sum();
    }
    static List<SessionActivity> read(Connection connection) throws SQLException {
        // Bound the result in SQL to the twenty most active sessions; retain every class for those sessions.
        boolean containers=connection.getMetaData().getDatabaseMajorVersion()>=12;
        String con=containers ? "con_id" : "0";
        String sql="WITH raw_samples AS (SELECT session_id sid, session_serial# serialno, "+con+" container_id, user_id, sql_id, sample_time, "
            +"CASE WHEN session_state='ON CPU' THEN 'CPU' ELSE NVL(wait_class,'Other') END activity FROM v$active_session_history "
            +"WHERE sample_time >= SYSTIMESTAMP - NUMTODSINTERVAL(?, 'SECOND')), samples AS (SELECT raw_samples.*, FIRST_VALUE(sql_id) OVER (PARTITION BY sid,serialno,container_id ORDER BY sample_time DESC,sql_id NULLS LAST) last_sql FROM raw_samples), "
            +"ranked AS (SELECT sid,serialno,container_id,COUNT(*) total FROM samples GROUP BY sid,serialno,container_id), "
            +"top_sessions AS (SELECT * FROM (SELECT * FROM ranked ORDER BY total DESC,sid,serialno,container_id) WHERE ROWNUM<=20) "
            +"SELECT s.sid,s.serialno,s.container_id,MAX(s.user_id) user_id,s.activity,COUNT(*) samples, "
            +"MAX(s.last_sql) sql_id "
            +"FROM samples s JOIN top_sessions t ON s.sid=t.sid AND s.serialno=t.serialno AND s.container_id=t.container_id "
            +"GROUP BY s.sid,s.serialno,s.container_id,s.activity ORDER BY s.sid,s.serialno,s.container_id,s.activity";
        Map<String,Map<String,Long>> values=new LinkedHashMap<>();
        Map<String,String> users=new HashMap<>(),ids=new HashMap<>();
        try(PreparedStatement statement=connection.prepareStatement(sql)) {
            statement.setQueryTimeout(10); statement.setInt(1,60);
            try(ResultSet rows=statement.executeQuery()) {
                while(rows.next()) {
                    String key=rows.getLong(1)+":"+rows.getLong(2)+" / "+rows.getInt(3);
                    values.computeIfAbsent(key,k->new LinkedHashMap<>()).merge(rows.getString(5),rows.getLong(6),Long::sum);
                    users.put(key,"#"+rows.getLong(4));
                    ids.put(key,rows.getString(7));
                }
            }
        }
        List<SessionActivity> result=new ArrayList<>();
        values.forEach((key,value)->result.add(new SessionActivity(key,users.get(key),ids.get(key),value)));
        result.sort(Comparator.comparingLong((SessionActivity row)->row.samples).reversed().thenComparing(row->row.session));
        return List.copyOf(result);
    }
}
