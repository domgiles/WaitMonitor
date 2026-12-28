package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.WaitEvent;
import java.awt.*;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.*;

/** One database's chart with its busiest wait events beside it: a card in the main window, a slim band in the small one. */
final class DatabaseStrip extends JPanel {
    private final DatabaseMonitor monitor;
    private final Ui.Text active=Ui.text("",2,Font.BOLD),unit=Ui.muted("active sessions",-1);
    private final Ui.Pill pill=new Ui.Pill(false);
    private final DatabaseDialog.Note problem=new DatabaseDialog.Note();
    private final Ui.Button again;
    private final JPanel trouble=Ui.clear(new BorderLayout(12,0));
    private final WaitHistoryChart chart;
    private final WaitEventsTable events;
    private final JPanel body;

    DatabaseStrip(DatabaseMonitor monitor,BooleanSupplier rescale,boolean slim,Runnable retry) {
        super(new BorderLayout()); this.monitor=monitor; setOpaque(false);
        chart=new WaitHistoryChart(monitor,rescale,slim ? 116 : 196);
        events=slim ? new WaitEventsTable(4,26,WaitEventsTable.Column.EVENT,WaitEventsTable.Column.SHARE)
            : new WaitEventsTable(5,30,WaitEventsTable.Column.EVENT,WaitEventsTable.Column.SHARE,WaitEventsTable.Column.TIME,WaitEventsTable.Column.WAITS);
        if(slim) { active.setFont(Ui.font(0,Font.BOLD)); unit.setText("active"); }
        JPanel right=Ui.row(6,active,unit,pill);
        JPanel heading=Ui.heading(Ui.text(monitor.name(),slim ? 0 : 1,Font.BOLD),slim ? null : Ui.muted(monitor.connectString(),-1),right);
        problem.setRows(1); problem.setBorder(Ui.pad(6,0,0,0));
        again=new Ui.Button("Try again",null,Ui.Kind.PLAIN,retry); trouble.setBorder(Ui.pad(4,0,0,0)); trouble.add(problem,BorderLayout.CENTER); trouble.add(Ui.row(0,again),BorderLayout.EAST);
        JPanel top=Ui.clear(new BorderLayout()); top.add(heading,BorderLayout.NORTH); top.add(trouble,BorderLayout.CENTER);
        JPanel holder;
        if(slim) {
            holder=new Ui.Surface(new BorderLayout(0,8),()->Theme.now().card(),"b"); holder.setBorder(Ui.pad(11,14,11,14));
            JPanel left=Ui.clear(new BorderLayout(0,8)); left.add(top,BorderLayout.NORTH); left.add(chart,BorderLayout.CENTER);
            body=Ui.clear(new Ui.Pair(.55,20,600)); body.add(left); body.add(events); holder.add(body);
        } else {
            holder=new Ui.Card(new BorderLayout(0,12)); body=Ui.clear(new Ui.Pair(.5,24,640)); body.add(chart); body.add(events);
            holder.add(top,BorderLayout.NORTH); holder.add(body,BorderLayout.CENTER);
        }
        add(holder); this.slim=slim; update();
    }
    private final boolean slim;

    void update() {
        boolean measured=monitor.measured(),failing=!monitor.message().isEmpty();
        active.setText(measured ? WaitHistoryChart.number(Math.round(monitor.activeSessions()*10)/10d) : ""); unit.setVisible(measured);
        pill.setVisible(!measured); Status.show(pill,monitor);
        problem.say(monitor.message(),true); trouble.setVisible(failing); again.setVisible(monitor.state()==DatabaseMonitor.State.STOPPED && monitor.canRetry());
        // Without any figures there's nothing to chart, so a database that won't connect takes only a line or two.
        boolean room=!failing || !monitor.points().isEmpty();
        chart.setVisible(room); events.setVisible(room); if(!slim) body.setVisible(room);
        List<WaitEvent> latest=monitor.connected() ? monitor.sample().getEvents() : List.of();
        events.show(latest); chart.repaint(); revalidate();
    }

    /** The words for a database's state, the same wherever it's shown. */
    static final class Status {
        private Status() { }
        static void show(Ui.Pill pill,DatabaseMonitor monitor) {
            switch(monitor.state()) {
                case CONNECTED -> pill.show(Ui.Tone.GOOD,"Connected");
                case CONNECTING -> pill.show(Ui.Tone.QUIET,"Connecting");
                case RETRYING -> pill.show(Ui.Tone.BAD,"No answer");
                case STOPPED -> pill.show(Ui.Tone.BAD,"Stopped");
            }
        }
        static String line(DatabaseMonitor monitor) {
            if(monitor.measured()) {
                int cores=monitor.sample().getCpuCount();
                return WaitHistoryChart.number(Math.round(monitor.activeSessions()*10)/10d)+" active"+(cores>0 ? " \u00b7 "+cores+(cores==1 ? " core" : " cores") : "");
            }
            return switch(monitor.state()) {
                case CONNECTED -> "Waiting for figures"; case CONNECTING -> "Connecting"; case RETRYING -> "Trying again ("+monitor.nextTry()+" of "+com.dom.waitmonitor.dbmonitor.RetryPolicy.ATTEMPTS+")";
                case STOPPED -> monitor.canRetry() ? "Not trying any more" : "Check its settings";
            };
        }
    }
}
