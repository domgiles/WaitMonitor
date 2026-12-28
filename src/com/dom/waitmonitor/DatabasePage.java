package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.WaitEvent;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.*;

/** Everything about one database: its figures, chart and wait events, and its sessions when they're turned on. */
final class DatabasePage extends JPanel {
    private final DatabaseMonitor monitor;
    private final Ui.Tab overviewTab=new Ui.Tab("Overview"),sessionsTab=new Ui.Tab("Sessions");
    private final CardLayout cards=new CardLayout();
    private final JPanel views=Ui.clear(cards);
    private final Ui.Figure active=new Ui.Figure("Active sessions","Sessions working or waiting, on average, since the last refresh"),
        cpu=new Ui.Figure("On CPU","The share of active time spent on CPU"),
        waiting=new Ui.Figure("Waiting","The share of active time spent waiting"),
        busiest=new Ui.Figure("Busiest wait class","The wait class taking the most time, and its share"),
        waits=new Ui.Figure("Waits","Waits counted since the last refresh");
    private final Ui.Legend legend=new Ui.Legend(true);
    private final DatabaseDialog.Note problem=new DatabaseDialog.Note();
    private final Ui.Card problemCard=new Ui.Card(new BorderLayout(12,0));
    private final Ui.Button again;
    private final WaitHistoryChart chart;
    private final WaitEventsTable events=new WaitEventsTable(10,26,WaitEventsTable.Column.values());
    private final SessionView sessions;
    private boolean showing;

    DatabasePage(DatabaseMonitor monitor,BooleanSupplier rescale,Runnable edit,Runnable remove,Runnable retry) {
        super(new BorderLayout()); this.monitor=monitor; setOpaque(false);
        ButtonGroup group=new ButtonGroup(); group.add(overviewTab); group.add(sessionsTab); overviewTab.setSelected(true);
        overviewTab.addActionListener(event->turn()); sessionsTab.addActionListener(event->turn());
        Ui.Surface tabs=new Ui.Surface(new BorderLayout(),()->Theme.now().ground(),"b"); tabs.setBorder(Ui.pad(0,12,1,12));
        tabs.add(Ui.row(4,overviewTab,sessionsTab),BorderLayout.WEST);
        tabs.add(Ui.row(2,new Ui.Button("Edit\u2026",new Ui.Glyph(Ui.Shape16.EDIT),Ui.Kind.TOOL,edit),
            new Ui.Button("Remove\u2026",new Ui.Glyph(Ui.Shape16.REMOVE),Ui.Kind.REMOVE,remove)),BorderLayout.EAST);
        add(tabs,BorderLayout.NORTH);

        Ui.Surface figures=new Ui.Surface(new GridLayout(1,0,12,0),()->Theme.now().panel(),"b"); figures.setBorder(Ui.pad(11,26,12,26));
        for(Ui.Figure figure:List.of(active,cpu,waiting,busiest,waits)) figures.add(figure);
        chart=new WaitHistoryChart(monitor,rescale,230);
        Ui.Card history=new Ui.Card(new BorderLayout(0,14));
        JPanel title=Ui.clear(new BorderLayout(16,0)); title.add(Ui.heading(Ui.text("Database time",1,Font.BOLD),Ui.muted("active sessions by wait class",-1),null),BorderLayout.WEST);
        title.add(legend,BorderLayout.CENTER); history.add(title,BorderLayout.NORTH);
        history.add(chart,BorderLayout.CENTER);
        Ui.Card top=new Ui.Card(new BorderLayout(0,8));
        top.add(Ui.heading(Ui.text("Top wait events",1,Font.BOLD),Ui.muted("since the last refresh",-1),null),BorderLayout.NORTH);
        top.add(events,BorderLayout.CENTER);
        problem.setRows(1); again=new Ui.Button("Try again",null,Ui.Kind.PLAIN,retry); problem.setBorder(Ui.pad(6,0,0,0)); problemCard.add(problem,BorderLayout.CENTER); problemCard.add(Ui.row(0,again),BorderLayout.EAST);
        JPanel body=new Body(); body.setBorder(Ui.pad(16,16,16,16));
        body.add(problemCard,BorderLayout.NORTH); body.add(history,BorderLayout.CENTER); body.add(top,BorderLayout.SOUTH);
        JPanel overview=Ui.clear(new BorderLayout()); overview.add(figures,BorderLayout.NORTH); overview.add(Ui.scroll(body,()->Theme.now().ground()),BorderLayout.CENTER);

        JPanel activity=Ui.clear(new BorderLayout()); activity.setBorder(Ui.pad(16,16,16,16));
        sessions=monitor.sessions==null ? null : new SessionView(monitor.sessions,retry);
        if(sessions!=null) activity.add(sessions,BorderLayout.CENTER); else activity.add(turnedOff(edit),BorderLayout.NORTH);
        views.add(overview,"overview"); views.add(activity,"sessions"); add(views,BorderLayout.CENTER);
        update();
    }
    /** Fills the space there is, with the chart giving way first, and scrolls once the chart can't get any shorter. */
    private static final class Body extends JPanel implements Scrollable {
        Body() { super(new BorderLayout(0,14)); setOpaque(false); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle visible,int orientation,int direction) { return 18; }
        public int getScrollableBlockIncrement(Rectangle visible,int orientation,int direction) { return visible.height; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return getParent().getHeight()>=getPreferredSize().height-110; }
    }
    private static JComponent turnedOff(Runnable edit) {
        Ui.Card card=new Ui.Card(new BorderLayout(0,10));
        card.add(Ui.text("Sessions are turned off for this database",1,Font.BOLD),BorderLayout.NORTH);
        DatabaseDialog.Note why=new DatabaseDialog.Note();
        why.say("They come from Active Session History, part of the Oracle Diagnostics Pack, so they\u2019re shown only once you\u2019ve confirmed that this database is licensed for it.",false);
        card.add(why,BorderLayout.CENTER);
        card.add(Ui.row(0,new Ui.Button("Edit database\u2026",null,Ui.Kind.PLAIN,edit)),BorderLayout.SOUTH);
        return card;
    }
    private void turn() { cards.show(views,sessionsTab.isSelected() ? "sessions" : "overview"); watch(); }
    /** Whether this page is on screen; its sessions are only read while it is, with their tab open. */
    void showing(boolean showing) { this.showing=showing; watch(); }
    private void watch() { if(sessions!=null) sessions.watching(showing && sessionsTab.isSelected()); }
    void openSessions() { sessionsTab.setSelected(true); turn(); }

    void update() {
        problemCard.setVisible(!monitor.message().isEmpty()); problem.say(monitor.message(),true); again.setVisible(monitor.state()==DatabaseMonitor.State.STOPPED && monitor.canRetry());
        Map<String,WaitEvent> classes=monitor.measured() ? monitor.sample().getClasses() : Map.of();
        double total=0; long count=0; WaitEvent most=null,onCpu=classes.get("CPU Time");
        for(WaitEvent event:classes.values()) {
            total+=event.getTimeWaited(); count+=event.getTotalWaits();
            if(event!=onCpu && event.getTimeWaited()>0 && (most==null || event.getTimeWaited()>most.getTimeWaited())) most=event;
        }
        int cores=monitor.sample().getCpuCount();
        if(classes.isEmpty()) for(Ui.Figure figure:List.of(active,cpu,waiting,busiest,waits)) figure.show("\u2013","");
        else {
            long share=total==0 || onCpu==null ? 0 : Math.round(onCpu.getTimeWaited()*100d/total);
            active.show(WaitHistoryChart.number(Math.round(monitor.activeSessions()*10)/10d),cores>0 ? "of "+cores+(cores==1 ? " core" : " cores") : "");
            cpu.show(total==0 ? "\u2013" : share+"%",""); waiting.show(total==0 ? "\u2013" : 100-share+"%","");
            busiest.show(most==null ? "None" : most.getEventClass(),most==null ? "" : Math.round(most.getTimeWaited()*100d/total)+"%");
            waits.show(String.format("%,d",count),"");
        }
        legend.show(classes(List.of(monitor)));
        events.show(monitor.connected() ? monitor.sample().getEvents() : List.of()); chart.repaint();
    }
    /** The wait classes anywhere on these databases' charts. */
    static Set<String> classes(Collection<DatabaseMonitor> monitors) {
        Set<String> classes=new HashSet<>();
        for(DatabaseMonitor monitor:monitors) for(DatabaseMonitor.Point point:monitor.points())
            for(int i=0;i<point.sessions().length;i++) if(point.sessions()[i]>0) classes.add(Theme.waitClass(WaitClassPalette.METRICS.get(i)));
        return classes;
    }
}
