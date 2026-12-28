package com.dom.waitmonitor;

import com.dom.waitmonitor.concurrent.WorkerGroup;
import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.*;
import dev.tamboui.buffer.Buffer;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.tui.*;
import dev.tamboui.tui.event.*;
import java.time.Duration;
import java.util.*;
import java.nio.file.Paths;

/** One terminal thread renders snapshots; JDBC and recording stay on their owning workers. */
final class TerminalDashboard {
    private final List<MonitorSource> sources=new ArrayList<>();
    private final List<SessionWorker> sessions=new ArrayList<>();
    private final WorkerGroup workers=new WorkerGroup();
    private final Preference preferences=new Preference(2,true,Preference.EventTypes.ForegroundOnly);
    private final TermColors colours=TermColors.detect();
    private final Style green=Style.EMPTY.fg(dev.tamboui.style.Color.rgb(45,247,14));
    private final Style muted=Style.EMPTY.fg(dev.tamboui.style.Color.rgb(145,145,145));
    private final String title;
    private final boolean ascii;
    private int current;
    private boolean paused,sessionView,help,legend;
    private Buffer frozen;
    private String selectedSession;
    private SessionDetails details;
    private boolean loadingDetails,currentSql;
    private int scroll,horizontal,detailRequest;
    private String highlightedSql;
    private List<SqlHighlight.Token> highlightedTokens=List.of();
    private final java.util.concurrent.ConcurrentLinkedQueue<Runnable> updates=new java.util.concurrent.ConcurrentLinkedQueue<>();
    private volatile String notice="";
    private volatile boolean recording,recordingPending;
    private final RecordingWorker recorder;
    interface SourceFactory { MonitorSource create(MonitoredDatabase database,Preference preferences) throws Exception; }
    TerminalDashboard(WaitMonitor configuration,AshConsent consent,MonitoredDatabase confirmed,String initial,boolean ascii) throws Exception {
        this(configuration,consent,confirmed,initial,ascii,MonitorSource::new);
    }
    TerminalDashboard(WaitMonitor configuration,AshConsent consent,MonitoredDatabase confirmed,String initial,boolean ascii,SourceFactory factory) throws Exception {
        this.title=configuration.getTitle(); this.ascii=ascii;
        MonitoredDatabase initialDatabase=initial==null ? configuration.getMonitoredDatabase().get(0) : AshConsent.target(configuration,initial);
        for(MonitoredDatabase db:configuration.getMonitoredDatabase()) {
            MonitorSource source=factory.create(db,preferences); sources.add(source);
            workers.add("waitmonitor-terminal-poll-"+sources.size(),source);
            boolean allowed=com.dom.waitmonitor.ash.AshAccess.forMonitor(db).isPresent() || db==confirmed
                || (consent!=null && db.getActiveSessionHistory()==null && consent.hasCandidate(db));
            SessionWorker session=allowed ? new SessionWorker(db,consent,db==confirmed) : null;
            sessions.add(session); if(session!=null) workers.add("waitmonitor-terminal-ash-"+sources.size(),session);
            if(db==initialDatabase) current=sources.size()-1;
        }
        recorder=new RecordingWorker(Paths.get("."),preferences::getRefreshRate,writer->{
            for(MonitorSource source:sources) source.record(writer);
        },new RecordingWorker.Listener() {
            public void started(java.nio.file.Path path) { recording=true; recordingPending=false; notice="Recording: "+path.getFileName(); }
            public void stopped() { recording=false; recordingPending=false; notice="Recording stopped"; }
            public void failed(Exception error) { recording=false; recordingPending=false; notice=ErrorReporter.describe(error); }
        });
        workers.add("waitmonitor-terminal-recording",recorder);
    }
    void run() throws Exception {
        try(TerminalState state=TerminalState.capture();TerminalLogging log=new TerminalLogging()) {
            try(TuiRunner tui=TuiRunner.create(TuiConfig.builder().tickRate(Duration.ofMillis(250)).build())) {
                Thread hook=new Thread(()->{ recorder.close(); workers.close(); tui.close(); state.close(); },"waitmonitor-terminal-shutdown");
                Runtime.getRuntime().addShutdownHook(hook);
                try {
                    notice="Log: "+log.path;
                    workers.start();
                    tui.setWindowTitle(TerminalText.safe(title));
                    tui.run(this::handle,frame->render(frame.buffer(),new Rect(0,0,frame.width(),frame.height())));
                } finally {
                    recorder.close(); workers.close();
                    try { Runtime.getRuntime().removeShutdownHook(hook); }
                    catch(IllegalStateException shuttingDown) { /* JVM shutdown already owns the hook. */ }
                }
            }
        } finally { recorder.close(); workers.close(); }
    }

    boolean handle(Event event,TuiRunner runner) {
        if(event instanceof TickEvent) {
            for(MonitorSource source:sources) source.history();
            Runnable update; while((update=updates.poll())!=null) update.run();
            return !paused;
        }
        if(!(event instanceof KeyEvent key)) return true;
        if(key.isCtrlC() || key.isCharIgnoreCase('q')) { runner.quit(); return false; }
        if(key.isKey(KeyCode.ESCAPE)) {
            if(details!=null || loadingDetails || help || legend) { detailRequest++; details=null; loadingDetails=false; help=false; legend=false; scroll=0; }
            else runner.quit();
            return true;
        }
        if(key.isChar('?')) { help=!help; return true; }
        if(key.isCharIgnoreCase('l')) { legend=!legend; return true; }
        if(key.isCharIgnoreCase('p') || key.isChar(' ')) { paused=!paused; if(!paused) frozen=null; return true; }
        if(paused) return true;
        if(key.isChar(']') || key.isChar('[')) {
            current=Math.floorMod(current+(key.isChar(']')?1:-1),sources.size());
            detailRequest++; details=null; loadingDetails=false; scroll=0; selectedSession=null; selectAsh(); return true;
        }
        if(key.isKey(KeyCode.TAB) && details==null && !loadingDetails) { sessionView=!sessionView; selectAsh(); scroll=0; return true; }
        if(key.isCharIgnoreCase('t')) { sources.get(current).retry(); if(sessions.get(current)!=null) sessions.get(current).retry(); return true; }
        if(key.isCharIgnoreCase('r')) {
            if(recordingPending) return true;
            recordingPending=true;
            try {
                if(recording) recorder.stopRecording();
                else recorder.startRecording("waits"+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("ddMMMyyyyHHmmss",java.util.Locale.ENGLISH)));
            } catch(IllegalStateException failure) { recordingPending=false; notice=ErrorReporter.describe(failure); }
            return true;
        }
        if(details!=null) {
            if(key.isKey(KeyCode.TAB)) { currentSql=!currentSql; scroll=0; horizontal=0; }
            if(key.isDown() || key.isPageDown()) scroll+=key.isPageDown()?10:1;
            if(key.isUp() || key.isPageUp()) scroll=Math.max(0,scroll-(key.isPageUp()?10:1));
            if(key.isRight()) horizontal+=8;
            if(key.isLeft()) horizontal=Math.max(0,horizontal-8);
            return true;
        }
        if(details==null && !loadingDetails) {
            if(key.isChar('+') || key.isChar('-')) {
                int seconds=preferences.getRefreshRate()/1000;
                preferences.setRefreshRate(Math.max(1,Math.min(10,seconds+(key.isChar('+')?1:-1))));
                notice="Refresh interval: "+preferences.getRefreshRate()/1000+"s";
            }
            if(key.isCharIgnoreCase('f')) preferences.setMonitoredEvents(preferences.getMonitoredEvents()==Preference.EventTypes.ForegroundOnly
                ? Preference.EventTypes.BothForegroundAndBackground : Preference.EventTypes.ForegroundOnly);
        }
        SessionWorker session=sessions.get(current);
        if(sessionView && session!=null) {
            List<SessionActivity> rows=session.rows;
            int index=selectedIndex(rows);
            if(key.isDown() || key.isUp() || key.isPageDown() || key.isPageUp()) {
                int delta=key.isDown()?1:key.isUp()?-1:key.isPageDown()?10:-10;
                if(!rows.isEmpty()) selectedSession=rows.get(Math.max(0,Math.min(rows.size()-1,index+delta))).session;
            }
            if(key.isKey(KeyCode.ENTER) && !rows.isEmpty() && !loadingDetails) {
                SessionActivity sample=rows.get(index); selectedSession=sample.session; loadingDetails=true;
                final int databaseIndex=current,request=++detailRequest;
                if(!session.requestDetails(sample,(value,error)->updates.offer(()->{
                    if(databaseIndex!=current || request!=detailRequest || !loadingDetails) return;
                    loadingDetails=false;
                    if(error!=null) notice=ErrorReporter.describe(error); else { details=value; currentSql=false; scroll=0; }
                }))) { loadingDetails=false; notice="Session details are unavailable; try again shortly."; }
            }
        }
        return true;
    }
    private void selectAsh() { for(int i=0;i<sessions.size();i++) if(sessions.get(i)!=null) sessions.get(i).selected=i==current && sessionView; }
    private int selectedIndex(List<SessionActivity> rows) {
        for(int i=0;i<rows.size();i++) if(rows.get(i).session.equals(selectedSession)) return i;
        return 0;
    }
    private void text(Buffer buffer,int x,int y,int width,String value,Style style) {
        if(y>=0 && y<buffer.height() && x>=0 && x<buffer.width()) buffer.setString(x,y,TerminalText.fit(value,Math.min(width,buffer.width()-x)),style);
    }
    void render(Buffer buffer,Rect area) {
        if(paused && frozen!=null) {
            for(int y=0;y<Math.min(buffer.height(),frozen.height());y++)
                for(int x=0;x<Math.min(buffer.width(),frozen.width());x++) buffer.set(x,y,frozen.get(x,y));
            text(buffer,0,0,area.width(),"PAUSED DISPLAY - p resume | q quit",green); return;
        }
        int width=area.width(),height=area.height();
        buffer.setStyle(area,Style.EMPTY.bg(dev.tamboui.style.Color.BLACK));
        if(width<40 || height<10) { text(buffer,0,0,width,"Terminal too small; resize (q quits)",green); return; }
        MonitorSource source=sources.get(current);
        text(buffer,0,0,width,title+" | "+source.database.getDisplayName()+" ("+(current+1)+"/"+sources.size()+") | "+(sessionView?"Sessions":"Overview"),green.bold());
        String status=source.monitor.isConnected()?"Connected":source.stopped()?"Stopped, press t to try again: "+source.monitor.getErrorMessage()
            :source.monitor.isInError()?"Trying again ("+source.monitor.getNextTry()+" of "+com.dom.waitmonitor.dbmonitor.RetryPolicy.ATTEMPTS+"): "+source.monitor.getErrorMessage():"Connecting...";
        if(sessionView && sessions.get(current)!=null && sessions.get(current).stopped() && !source.stopped()) status+=" | Sessions stopped, press t to try again";
        if(source.monitor.getSnapshot().getTimestampMillis()>0) status+=" | sample age "+Math.max(0,(System.currentTimeMillis()-source.monitor.getSnapshot().getTimestampMillis())/1000)+"s";
        text(buffer,0,1,width,status+" | "+preferences.getRefreshRate()/1000+"s | "+(preferences.getMonitoredEvents()==Preference.EventTypes.ForegroundOnly?"Foreground":"Combined")+" | "+(recording?"RECORDING":"Recording off"),muted);
        if(legend) {
            int y=3;
            for(String metric:WaitClassPalette.METRICS) {
                if(y>=height-2) break;
                java.awt.Color colour=WaitClassPalette.COLOURS.get(metric.equals("CPU Time")?"CPU":metric);
                text(buffer,1,y++,width-2,"### "+metric,Style.EMPTY.fg(colours.of(colour)));
            }
        }
        else if(help) renderHelp(buffer,width,height);
        else if(details!=null) renderDetails(buffer,width,height);
        else if(loadingDetails) text(buffer,1,4,width-2,"Loading session details...",green);
        else if(sessionView) renderSessions(buffer,width,height);
        else renderOverview(buffer,width,height,source);
        text(buffer,0,height-2,width,notice,muted);
        text(buffer,0,height-1,width,"Tab view | [ previous DB | ] next DB | r record | p pause | l legend | ? help | q quit",green);
        if(paused) { text(buffer,0,0,width,"PAUSED DISPLAY - p resume | q quit",green); frozen=buffer.copy(); }
    }
    private void renderHelp(Buffer buffer,int width,int height) {
        String[] lines={"Overview: CPU and wait-class history, top wait events.","Sessions: active samples over the last 60 seconds; local instance.","Up/Down or PgUp/PgDn selects a session; Enter opens details.","Details: Tab switches sampled/current SQL; Up/Down scrolls; Esc returns.","Pause freezes display only; database polling and recording continue.","ASH polls only for the selected Sessions view, after consent.","All configured databases continue overview monitoring.","Chart colours follow the desktop colour key. --ascii uses simple blocks.","+/- changes refresh interval (1-10s); f toggles foreground/combined.","t tries again with a database that has stopped after three tries."};
        for(int i=0;i<lines.length && i<height-5;i++) text(buffer,1,i+3,width-2,lines[i],green);
    }
    private void renderOverview(Buffer buffer,int width,int height,MonitorSource source) {
        boolean wide=width>=110;
        int chartWidth=wide?width/2:width;
        int chartHeight=wide?height-7:Math.max(3,(height-8)/2);
        List<SampleSnapshot> history=source.history();
        text(buffer,0,3,chartWidth,"CPU / wait classes | cores: "+source.monitor.getSnapshot().getCpuCount(),green.bold());
        double max=Math.max(1,source.monitor.getSnapshot().getCpuCount()*100.0);
        for(SampleSnapshot sample:history) max=Math.max(max,Arrays.stream(MonitorSource.values(sample.getClasses())).mapToLong(Long::longValue).sum());
        if(!history.isEmpty()) {
            PixelCanvas canvas=new PixelCanvas(Math.max(1,chartWidth-2),Math.max(1,chartHeight-1));
            for(int x=0;x<canvas.width;x++) {
                int index=history.size()-canvas.width+x;
                if(index<0) continue;
                SampleSnapshot sample=history.get(index); if(index>=history.size()) continue;
                Long[] values=MonitorSource.values(sample.getClasses()); long sum=0;
                for(int i=0;i<values.length;i++) {
                    int bottom=(int)Math.round(sum*canvas.height/max); sum+=values[i];
                    int top=(int)Math.round(sum*canvas.height/max);
                    String metric=WaitClassPalette.METRICS.get(i);
                    dev.tamboui.style.Color colour=colours.of(WaitClassPalette.COLOURS.get(metric.equals("CPU Time")?"CPU":metric));
                    for(int y=bottom;y<top && y<canvas.height;y++) canvas.set(x,canvas.height-y-1,colour);
                }
            }
            if(!ascii) canvas.render(1,4,buffer);
            else for(int x=0;x<canvas.width;x++) for(int y=0;y<canvas.height/2;y++) {
                dev.tamboui.style.Color colour=canvas.get(x,2*y); if(colour==null) colour=canvas.get(x,2*y+1);
                if(colour!=null) buffer.setString(x+1,y+4,"#",Style.EMPTY.fg(colour));
            }
        }
        int coreY=4+Math.max(1,chartHeight-1)-1-(int)Math.round(source.monitor.getSnapshot().getCpuCount()*100.0*Math.max(1,chartHeight-1)/max);
        if(coreY>=4 && coreY<4+chartHeight-1 && source.monitor.getSnapshot().getCpuCount()>0)
            for(int x=1;x<chartWidth-1;x+=2) text(buffer,x,coreY,1,"-",muted);
        if(!history.isEmpty()) {
            long first=history.get(0).getTimestampMillis(),last=history.get(history.size()-1).getTimestampMillis();
            java.time.format.DateTimeFormatter format=java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss").withZone(java.time.ZoneId.systemDefault());
            text(buffer,0,4+chartHeight-1,chartWidth,format.format(java.time.Instant.ofEpochMilli(first))+" - "+format.format(java.time.Instant.ofEpochMilli(last))+" | max "+String.format(java.util.Locale.ROOT,"%.1f",max/100)+" sessions",muted);
        }
        int tableX=wide?chartWidth+1:0,tableY=wide?3:chartHeight+5;
        text(buffer,tableX,tableY,width-tableX,"Top wait events                  %     Time    Waits",green.bold());
        int row=tableY+1;
        for(WaitEvent event:source.monitor.getSnapshot().getEvents()) {
            if(row>=height-2) break;
            text(buffer,tableX,row++,width-tableX,String.format(java.util.Locale.ROOT,"%-28.28s %5.1f %8d %8d",TerminalText.safe(event.getEvent()),event.getPercentageCallTime(),event.getTimeWaited(),event.getTotalWaits()),green);
        }
    }
    private void renderSessions(Buffer buffer,int width,int height) {
        SessionWorker worker=sessions.get(current);
        if(worker==null) { text(buffer,0,3,width,"Sessions disabled. Enable ASH with explicit Diagnostics Pack acknowledgement.",green); return; }
        text(buffer,0,2,width,worker.status,muted);
        List<SessionActivity> rows=worker.rows; int selected=selectedIndex(rows),visible=Math.max(1,height-6),first=Math.max(0,selected-visible+1);
        text(buffer,0,3,width,width>=100?"Session : serial / container     User    Samples   SQL ID           Activity":"Session : serial / container User Samples     Activity",green.bold());
        for(int i=first;i<Math.min(rows.size(),first+visible);i++) {
            SessionActivity row=rows.get(i); int y=4+i-first;
            String columns=width>=100 ? String.format("%s %-27s %-7s %5d %-13s",i==selected?">":" ",row.session,row.user,row.samples,SessionDetails.display(row.sqlId))
                : String.format("%s %-25.25s %-6.6s %5d",i==selected?">":" ",row.session,row.user,row.samples);
            text(buffer,0,y,width>=100?69:Math.min(width-8,44),columns,green);
            int x=width>=100?70:Math.min(width-8,45),barWidth=width-x-1; long cumulative=0; int previous=0;
            for(Map.Entry<String,Long> entry:row.activity.entrySet()) {
                cumulative+=entry.getValue(); int end=row.samples==0?0:(int)Math.round(barWidth*(double)cumulative/row.samples);
                Style style=Style.EMPTY.fg(colours.of(WaitClassPalette.COLOURS.getOrDefault(entry.getKey(),WaitClassPalette.COLOURS.get("Other"))));
                for(int position=previous;position<end;position++) buffer.setString(x+position,y,ascii?"#":"\u2588",style);
                previous=end;
            }
        }
    }
    private void renderDetails(Buffer buffer,int width,int height) {
        List<String> lines=new ArrayList<>();
        details.fields.forEach((name,value)->lines.add(name+": "+value));
        lines.add("--- "+(currentSql?"Current SQL":"Sampled SQL")+" (Tab switches; Esc returns) ---");
        String sql=currentSql?details.currentSql:details.sampledSql;
        String[] sqlLines=sql.split("\\R",-1);
        if(!Objects.equals(sql,highlightedSql)) { highlightedSql=sql; highlightedTokens=SqlHighlight.tokens(sql); }
        int metadata=lines.size();
        lines.addAll(Arrays.asList(sqlLines));
        scroll=Math.min(scroll,Math.max(0,lines.size()-Math.max(1,height-5)));
        int offset=0;
        for(int i=0;i<lines.size();i++) {
            String line=lines.get(i);
            if(i>=scroll && i-scroll<height-5) {
                int skip=i>=metadata?dev.tamboui.text.CharWidth.substringByWidth(line,horizontal).length():0;
                int y=3+i-scroll;
                text(buffer,0,y,width,line.substring(skip),green);
                if(i>=metadata) for(SqlHighlight.Token token:highlightedTokens) {
                    int start=Math.max(skip,token.start()-offset),end=Math.min(line.length(),token.end()-offset);
                    int column=dev.tamboui.text.CharWidth.of(TerminalText.safe(line.substring(skip,Math.min(line.length(),Math.max(skip,start)))));
                    if(end>start && column<width)
                        text(buffer,column,y,width-column,line.substring(start,end),Style.EMPTY.fg(colours.of(SqlHighlight.colour(token.kind()))));
                }
            }
            if(i>=metadata) offset+=line.length()+1;
        }
    }
}
