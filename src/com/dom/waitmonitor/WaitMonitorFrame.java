package com.dom.waitmonitor;

import com.dom.waitmonitor.concurrent.WorkerGroup;
import com.dom.waitmonitor.jaxb.*;
import java.awt.*;
import java.awt.event.*;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.*;
import javax.swing.*;

/**
 * The main window: a header, the databases down the left, and either all of them or one of them on the right.
 * The same window shrinks to a small one for a corner of the screen.
 */
public final class WaitMonitorFrame extends JFrame {
    enum Corner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT;
        /** The corner named on the command line, such as bottom-right. */
        static Corner named(String name) throws ConfigurationException {
            for(Corner corner:values()) if(corner.name().equals(name.trim().toUpperCase(Locale.ROOT).replace('-','_'))) return corner;
            throw new ConfigurationException("Unknown corner '"+name+"'. Use top-left, top-right, bottom-left or bottom-right.");
        }
    }
    private static final Logger logger=Logger.getLogger(WaitMonitorFrame.class.getName());
    private static final Dimension FULL=new Dimension(1240,840);

    private final Preference preferences=new Preference(2,true,Preference.EventTypes.ForegroundOnly);
    private final DatabaseStore store;
    private final AppSettings settings;
    private final DatabaseMonitor.Factory factory;
    private final WorkerGroup workers=new WorkerGroup();
    private final RecordingWorker recording;
    private final List<DatabaseMonitor> monitors=new CopyOnWriteArrayList<>();
    /** Removed from the display, but still closing their connections. */
    private final List<DatabaseMonitor> leaving=new CopyOnWriteArrayList<>();
    private final Map<DatabaseMonitor,DatabasePage> pages=new HashMap<>();
    private final Map<DatabaseMonitor,DatabaseStrip> cards=new HashMap<>(),bands=new HashMap<>();
    private final Map<DatabaseMonitor,Entry> entries=new HashMap<>();
    private final javax.swing.Timer timer;
    private Theme.Appearance appearance;
    private boolean systemDark,started;
    private Runnable exitAfterShutdown=()->{};
    private volatile boolean shutdownRequested;

    private DatabaseMonitor selected;
    private boolean small;
    private Corner corner=Corner.BOTTOM_RIGHT;
    private Rectangle fullBounds;
    private Path recordingFile;
    private long recordingSince;

    private final JPanel full=Ui.clear(new BorderLayout()),smallView=Ui.clear(new BorderLayout());
    private final Header header=new Header(),smallHeader=new Header(true);
    private final Ui.Column databases=new Ui.Column(4),strips=new Ui.Column(14),slim=new Ui.Column(0);
    private final Ui.Text count=Ui.muted("",-1),updated=Ui.muted("",-1),aside=Ui.muted("",-1);
    private final Ui.Legend legend=new Ui.Legend(true),smallLegend=new Ui.Legend(false);
    private final Ui.Surface key=new Ui.Surface(new BorderLayout(20,0),()->Theme.now().panel(),"b");
    private final JPanel stage=Ui.clear(new BorderLayout()),everything=Ui.clear(new BorderLayout()),empty=empty(),smallEmpty=empty();
    private final Entry allDatabases=new Entry(null);

    WaitMonitorFrame(WaitMonitor configuration,DatabaseStore store,AppSettings settings,boolean systemDark,AshConsent consent,MonitoredDatabase confirmed) {
        this(configuration,store,settings,systemDark,(DatabaseMonitor.Factory)null,consent,confirmed);
    }
    WaitMonitorFrame(WaitMonitor configuration,DatabaseStore store,AppSettings settings,boolean systemDark,DatabaseMonitor.Factory factory) {
        this(configuration,store,settings,systemDark,Objects.requireNonNull(factory),null,null);
    }
    private WaitMonitorFrame(WaitMonitor configuration,DatabaseStore store,AppSettings settings,boolean systemDark,DatabaseMonitor.Factory factory,
                             AshConsent consent,MonitoredDatabase confirmed) {
        this.store=store; this.settings=settings; this.systemDark=systemDark; this.appearance=settings.appearance();
        this.factory=factory!=null ? factory : database->create(database,consent,confirmed);
        setTitle(configuration.getTitle()); setIconImages(Ui.Mark.images());
        buildFull(); buildSmall();
        Ui.Surface content=new Ui.Surface(new BorderLayout(),()->Theme.now().ground(),""); setContentPane(content); content.add(full);
        content.setFocusable(true); // Opens without a button already picked out.
        for(MonitoredDatabase database:configuration.getMonitoredDatabase()) add(this.factory.create(database));
        arrange(); select(null); // Also when there are none, to invite the first.
        recording=new RecordingWorker(Path.of("."),preferences::getRefreshRate,this::writeRecordingSamples,new RecordingListener());
        workers.add("waitmonitor-recording",recording);
        timer=new javax.swing.Timer(500,event->refresh());
        addWindowListener(new WindowAdapter() { @Override public void windowActivated(WindowEvent event) { followSystem(); } });
        addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent event) { header.fit(getWidth()); smallHeader.fit(getWidth()); } });
        setSize(FULL); setMinimumSize(new Dimension(900,560)); Theme.decorate(this);
    }

    /** A monitor for one database. A configuration that can't work is shown with its reason, and doesn't affect the others. */
    private DatabaseMonitor create(MonitoredDatabase database,AshConsent consent,MonitoredDatabase confirmed) {
        try {
            MonitorSource source=new MonitorSource(database,preferences);
            boolean remembered=consent!=null && database.getActiveSessionHistory()==null && consent.hasCandidate(database);
            boolean ash=com.dom.waitmonitor.ash.AshAccess.forMonitor(database).isPresent() || database==confirmed || remembered;
            return new DatabaseMonitor(database,source,ash ? new SessionWorker(database,consent,database==confirmed) : null);
        } catch(Exception e) {
            ErrorReporter.report(logger,Level.SEVERE,"Unable to initialize database monitor",e);
            return DatabaseMonitor.failed(database,ErrorReporter.describe(e));
        }
    }

    // -- Lifecycle ------------------------------------------------------------

    /** Only the standalone entry point owns JVM termination; embedded frames still just dispose. */
    void exitApplicationOnClose() { exitAfterShutdown=()->System.exit(0); }
    void startMonitoring() {
        started=true; workers.start();
        for(DatabaseMonitor monitor:monitors) monitor.start();
        timer.start(); refresh();
    }
    /** Also used by the JVM shutdown hook. Do not call on the Swing event thread. */
    void shutdownMonitoring() {
        recording.close(); requestStop();
        for(DatabaseMonitor monitor:monitors) monitor.close();
        for(DatabaseMonitor monitor:leaving) monitor.close();
        workers.close();
    }
    /** Every worker is told to stop before any is waited for. */
    private void requestStop() { for(DatabaseMonitor monitor:monitors) monitor.requestStop(); workers.requestStop(); }
    /** Stop first, then wait away from the Swing event thread. Also handles programmatic disposal. */
    @Override public void dispose() {
        synchronized(this) {
            if(!shutdownRequested) {
                shutdownRequested=true; timer.stop(); requestStop();
                Thread shutdown=new Thread(new ApplicationShutdown(this::shutdownMonitoring,exitAfterShutdown),"waitmonitor-shutdown");
                shutdown.setDaemon(false); shutdown.start();
            }
        }
        for(Window window:getOwnedWindows()) window.dispose();
        super.dispose();
    }

    // -- Databases ------------------------------------------------------------

    List<DatabaseMonitor> monitors() { return List.copyOf(monitors); }
    private void add(DatabaseMonitor monitor) { insert(monitor,monitors.size()); }
    private void insert(DatabaseMonitor monitor,int index) {
        monitors.add(index,monitor);
        entries.put(monitor,new Entry(monitor));
        pages.put(monitor,new DatabasePage(monitor,preferences::isDynamicallyReset,()->edit(monitor),()->askToRemove(monitor),()->retry(monitor)));
        cards.put(monitor,new DatabaseStrip(monitor,preferences::isDynamicallyReset,false,()->retry(monitor)));
        bands.put(monitor,new DatabaseStrip(monitor,preferences::isDynamicallyReset,true,()->retry(monitor)));
        if(started && !shutdownRequested) monitor.start();
        arrange();
    }
    /** Takes a database off the display. Its workers stop at once; its connections close in the background. */
    private int drop(DatabaseMonitor monitor) {
        int index=monitors.indexOf(monitor);
        if(index<0) return monitors.size();
        pages.get(monitor).showing(false);
        leaving.add(monitor); monitors.remove(monitor); monitor.requestStop();
        for(Map<DatabaseMonitor,?> parts:List.of(entries,pages,cards,bands)) parts.remove(monitor);
        new Thread(()->{ monitor.close(); leaving.remove(monitor); },"waitmonitor-remove").start();
        return index;
    }
    void addDatabase(MonitoredDatabase database) {
        if(shutdownRequested) return;
        DatabaseMonitor monitor=factory.create(database); add(monitor); select(monitor); refresh();
    }
    void replaceDatabase(DatabaseMonitor previous,MonitoredDatabase database) {
        if(shutdownRequested) return;
        int index=drop(previous); DatabaseMonitor monitor=factory.create(database); insert(monitor,index); select(monitor); refresh();
    }
    void removeDatabase(DatabaseMonitor monitor) {
        drop(monitor); arrange(); if(selected==monitor) select(null); refresh();
    }
    private boolean taken(String name) { return monitors.stream().anyMatch(monitor->name.equals(monitor.name())); }
    private void askToAdd() {
        new DatabaseDialog(this,null,store.file(),this::taken,store::add,this::addDatabase).setVisible(true);
    }
    private void edit(DatabaseMonitor monitor) {
        new DatabaseDialog(this,monitor.database,store.file(),this::taken,entry->store.replace(monitor.database,entry),entry->replaceDatabase(monitor,entry)).setVisible(true);
    }
    private void askToRemove(DatabaseMonitor monitor) {
        String where=store.file()==null ? "" : " and from "+store.file().getFileName();
        Object[] choices={"Remove","Cancel"};
        int choice=JOptionPane.showOptionDialog(this,"Remove "+monitor.name()+" from the display"+where+"?\nThe database itself isn\u2019t affected.",
            "Remove a database",JOptionPane.YES_NO_OPTION,JOptionPane.PLAIN_MESSAGE,null,choices,choices[1]);
        if(choice!=0) return;
        new SwingWorker<Void,Void>() {
            @Override protected Void doInBackground() throws Exception { store.remove(monitor.database); return null; }
            @Override protected void done() {
                try { get(); removeDatabase(monitor); }
                catch(InterruptedException e) { Thread.currentThread().interrupt(); }
                catch(java.util.concurrent.ExecutionException e) {
                    ErrorReporter.report(logger,Level.SEVERE,"Unable to remove the database",e.getCause());
                    JOptionPane.showMessageDialog(WaitMonitorFrame.this,monitor.name()+" wasn\u2019t removed.\n"+ErrorReporter.describe(e.getCause()),"Remove a database",JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    // -- What's on show -------------------------------------------------------

    private void buildFull() {
        Ui.Surface side=new Ui.Surface(new BorderLayout(),()->Theme.now().panel(),"r"); side.setPreferredSize(new Dimension(264,100)); side.setBorder(Ui.pad(0,0,0,1));
        JPanel title=Ui.heading(Ui.text("Databases",1,Font.BOLD),null,count); title.setBorder(Ui.pad(16,24,10,24)); side.add(title,BorderLayout.NORTH);
        databases.setBorder(Ui.pad(0,12,12,13)); side.add(Ui.scroll(databases,()->Theme.now().panel()),BorderLayout.CENTER);
        JPanel foot=Ui.clear(new BorderLayout()); foot.setBorder(Ui.pad(8,14,10,14));
        foot.add(new Ui.Button("Add database\u2026",new Ui.Glyph(Ui.Shape16.PLUS),Ui.Kind.LINK,this::askToAdd),BorderLayout.WEST);
        Ui.Surface rule=new Ui.Surface(new BorderLayout(),()->Theme.now().panel(),"t"); rule.add(foot); side.add(rule,BorderLayout.SOUTH);

        key.setBorder(Ui.pad(13,18,14,18));
        key.add(Ui.text("Active sessions by wait class",0,Font.BOLD),BorderLayout.WEST);
        key.add(legend,BorderLayout.CENTER);
        strips.setBorder(Ui.pad(16,16,16,16));
        everything.add(key,BorderLayout.NORTH); everything.add(Ui.scroll(strips,()->Theme.now().ground()),BorderLayout.CENTER);

        Ui.Surface status=new Ui.Surface(new BorderLayout(16,0),()->Theme.now().panel(),"t"); status.setBorder(Ui.pad(7,18,7,18));
        status.add(updated,BorderLayout.CENTER); status.add(aside,BorderLayout.EAST);
        full.add(header,BorderLayout.NORTH); full.add(side,BorderLayout.WEST); full.add(stage,BorderLayout.CENTER); full.add(status,BorderLayout.SOUTH);
    }
    private void buildSmall() {
        JPanel key=Ui.clear(new BorderLayout()); key.setBorder(Ui.pad(9,14,9,14)); key.add(smallLegend);
        smallView.add(smallHeader,BorderLayout.NORTH); smallView.add(Ui.scroll(slim,()->Theme.now().ground()),BorderLayout.CENTER); smallView.add(key,BorderLayout.SOUTH);
    }
    private JPanel empty() {
        Ui.Card card=new Ui.Card(new BorderLayout(0,8));
        card.add(Ui.text("No databases yet",3,Font.BOLD),BorderLayout.NORTH);
        card.add(Ui.muted("Add one to see where its time goes.",0),BorderLayout.CENTER);
        card.add(Ui.row(0,new Ui.Button("Add database\u2026",null,Ui.Kind.PRIMARY,this::askToAdd)),BorderLayout.SOUTH);
        return card;
    }
    /** Lays the databases out again after one comes or goes. */
    private void arrange() {
        databases.removeAll(); strips.removeAll(); slim.removeAll();
        databases.add(allDatabases);
        for(DatabaseMonitor monitor:monitors) { databases.add(entries.get(monitor)); strips.add(cards.get(monitor)); slim.add(bands.get(monitor)); }
        if(monitors.isEmpty()) { strips.add(empty); slim.add(smallEmpty); }
        key.setVisible(!monitors.isEmpty()); showClasses();
        if(monitors.isEmpty()) updated.setText("");
        for(JComponent changed:List.of(databases,strips,slim)) { changed.revalidate(); changed.repaint(); }
    }
    /** Shows one database, or all of them for null. */
    void select(DatabaseMonitor monitor) {
        selected=monitor; stage.removeAll(); stage.add(monitor==null ? everything : pages.get(monitor));
        allDatabases.setSelected(monitor==null); entries.forEach((each,entry)->entry.setSelected(each==monitor));
        stage.revalidate(); stage.repaint(); watch(); describe();
    }
    DatabasePage page(DatabaseMonitor monitor) { return pages.get(monitor); }
    private void watch() { pages.forEach((monitor,page)->page.showing(!small && monitor==selected)); }

    private void update(DatabaseMonitor monitor) { entries.get(monitor).update(); pages.get(monitor).update(); cards.get(monitor).update(); bands.get(monitor).update(); }
    /** Tries a database that had been given up on. */
    void retry(DatabaseMonitor monitor) { if(!shutdownRequested && monitors.contains(monitor)) { monitor.retry(); update(monitor); describe(); } }
    /** Takes in new samples and redraws what changed. */
    void refresh() {
        boolean any=false;
        for(DatabaseMonitor monitor:monitors) if(monitor.refresh(preferences.getRefreshRate())) {
            any=true; update(monitor);
        }
        if(any) {
            showClasses();
            if(monitors.stream().anyMatch(DatabaseMonitor::connected)) updated.setText("Updated "+LocalTime.now().withNano(0).format(DateTimeFormatter.ISO_LOCAL_TIME));
        }
        describe();
    }
    private void showClasses() { Set<String> classes=DatabasePage.classes(monitors); legend.show(classes); smallLegend.show(classes); }
    private void describe() {
        long connected=monitors.stream().filter(DatabaseMonitor::connected).count(); int total=monitors.size();
        boolean connecting=monitors.stream().anyMatch(monitor->monitor.state()==DatabaseMonitor.State.CONNECTING);
        count.setText(total==0 ? "" : total+" \u00b7 "+connected+" connected"); allDatabases.setVisible(total>0);
        Ui.Tone tone=connected>0 ? Ui.Tone.GOOD : connecting || total==0 ? Ui.Tone.QUIET : Ui.Tone.BAD;
        String status=total==0 ? "Not monitoring" : connected>0 ? "Monitoring \u00b7 "+connected+" of "+total : connecting ? "Connecting" : "No answer";
        header.status.show(tone,status); smallHeader.status.show(tone,total==0 ? "None" : connected+" of "+total);
        String file=store.file()==null ? "From the command line" : store.file().getFileName().toString();
        String databases=total+(total==1 ? " database" : " databases");
        int cores=selected==null ? 0 : selected.sample().getCpuCount();
        if(selected==null) header.name("All databases",file+" \u00b7 "+databases);
        else header.name(selected.name(),selected.connectString()+(cores>0 ? " \u00b7 "+cores+(cores==1 ? " CPU core" : " CPU cores") : ""));
        int seconds=preferences.getRefreshRate()/1000;
        String recorded=recordingFile==null ? null : recordingFile.getFileName()+" \u00b7 "+elapsed(System.currentTimeMillis()-recordingSince);
        aside.setText((recorded!=null ? "Recording to "+recorded : preferences.getMonitoredEvents()==Preference.EventTypes.ForegroundOnly ? "Foreground sessions only" : "Foreground and background sessions")
            +" \u00b7 every "+(seconds==1 ? "second" : seconds+" seconds"));
        aside.setToolTipText(recordingFile==null ? null : recordingFile.toAbsolutePath().normalize().toString());
        smallHeader.name("Database Time Monitor",recorded!=null ? recorded : databases);
    }
    static String elapsed(long millis) { long s=Math.max(0,millis)/1000; return String.format("%d:%02d:%02d",s/3600,s/60%60,s%60); }

    // -- The small window -----------------------------------------------------

    void setCorner(Corner corner) { this.corner=corner; }
    boolean isSmall() { return small; }
    /** Shrinks into a corner of the screen the window is on, or goes back to the size and place it had. */
    void setSmall(boolean small) {
        if(small==this.small) return;
        if(small && getExtendedState()!=NORMAL) setExtendedState(NORMAL);
        if(small) fullBounds=isShowing() ? getBounds() : null;
        this.small=small;
        getContentPane().removeAll(); getContentPane().add(small ? smallView : full);
        setMinimumSize(small ? new Dimension(420,200) : new Dimension(900,560));
        if(small) toCorner();
        else if(fullBounds!=null) setBounds(fullBounds);
        else { setSize(FULL); centre(); }
        revalidate(); repaint(); watch(); describe();
    }
    static Rectangle usable(GraphicsConfiguration screen) {
        Rectangle area=new Rectangle(screen.getBounds()); Insets edges=Toolkit.getDefaultToolkit().getScreenInsets(screen);
        area.x+=edges.left; area.y+=edges.top; area.width-=edges.left+edges.right; area.height-=edges.top+edges.bottom; return area;
    }
    /** Tall enough for three databases; the rest scroll. */
    private void toCorner() {
        Rectangle area=usable(getGraphicsConfiguration()); Insets edges=getInsets();
        int rows=0; for(int i=0;i<Math.min(3,slim.getComponentCount());i++) rows+=slim.getComponent(i).getPreferredSize().height;
        int height=edges.top+edges.bottom+smallHeader.getPreferredSize().height+Math.max(110,rows)+38;
        setBounds(place(area,new Dimension(760,height),corner));
    }
    static Rectangle place(Rectangle area,Dimension wanted,Corner corner) {
        int gap=12,width=Math.min(wanted.width,area.width-2*gap),height=Math.min(wanted.height,area.height-2*gap);
        boolean left=corner==Corner.TOP_LEFT || corner==Corner.BOTTOM_LEFT,top=corner==Corner.TOP_LEFT || corner==Corner.TOP_RIGHT;
        return new Rectangle(left ? area.x+gap : area.x+area.width-gap-width,top ? area.y+gap : area.y+area.height-gap-height,width,height);
    }
    private void centre() {
        Rectangle area=usable(getGraphicsConfiguration()); int width=Math.min(getWidth(),area.width),height=Math.min(getHeight(),area.height);
        setBounds(area.x+(area.width-width)/2,area.y+(area.height-height)/2,width,height);
    }
    /** Opens the window, full size in the middle of the screen or small in its corner. */
    void open() {
        addNotify(); // The title bar's height is known from here on.
        if(small) toCorner(); else centre();
        setVisible(true); getContentPane().requestFocusInWindow();
    }

    // -- Appearance and preferences -------------------------------------------

    void setAppearance(Theme.Appearance appearance) {
        this.appearance=appearance; restyle(systemDark); followSystem();
        try { settings.setAppearance(appearance); }
        catch(Exception e) { ErrorReporter.report(logger,Level.WARNING,"The appearance won\u2019t be remembered",e); }
    }
    /** Applies the look everywhere, including the views that aren't in the window at the moment. */
    private void restyle(boolean dark) {
        Theme.apply(appearance,dark); header.look(); smallHeader.look();
        List<JComponent> views=new ArrayList<>(List.of(full,smallView,everything)); views.addAll(pages.values());
        for(JComponent view:views) if(SwingUtilities.getWindowAncestor(view)==null) SwingUtilities.updateComponentTreeUI(view);
    }
    /** Looks again at the system's setting when the window comes to the front. */
    private void followSystem() {
        if(appearance!=Theme.Appearance.SYSTEM) return;
        new SwingWorker<Boolean,Void>() {
            @Override protected Boolean doInBackground() { return Theme.systemIsDark(); }
            @Override protected void done() {
                try {
                    boolean dark=get();
                    if(dark==systemDark) return;
                    systemDark=dark;
                    if(appearance==Theme.Appearance.SYSTEM && !shutdownRequested) restyle(dark);
                } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
                catch(java.util.concurrent.ExecutionException e) { ErrorReporter.report(logger,Level.FINE,"Unable to read the system appearance",e.getCause()); }
            }
        }.execute();
    }
    private void showPreferences() { new PreferencesFrame(this,preferences,appearance,this::setAppearance).setVisible(true); describe(); }

    // -- Recording ------------------------------------------------------------

    private void writeRecordingSamples(PrintWriter writer) { for(DatabaseMonitor monitor:monitors) if(monitor.source!=null) monitor.source.record(writer); }
    private void record() {
        header.record.setEnabled(false); smallHeader.record.setEnabled(false);
        try {
            if(recordingFile==null) recording.startRecording("waits"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("ddMMMyyyyHHmmss",Locale.ENGLISH)));
            else recording.stopRecording();
        } catch(IllegalArgumentException | IllegalStateException error) {
            recordingState(recordingFile); ErrorReporter.report(logger,Level.SEVERE,"Unable to change recording state",error);
        }
    }
    private void recordingState(Path file) {
        if(file!=null && recordingFile==null) recordingSince=System.currentTimeMillis();
        recordingFile=file; header.recording(file!=null); smallHeader.recording(file!=null); describe();
    }
    private final class RecordingListener implements RecordingWorker.Listener {
        private void later(Runnable action) { SwingUtilities.invokeLater(()->{ if(!shutdownRequested) action.run(); }); }
        @Override public void started(Path file) { later(()->recordingState(file)); }
        @Override public void stopped() { later(()->recordingState(null)); }
        @Override public void failed(Exception error) {
            ErrorReporter.report(logger,Level.SEVERE,"Recording stopped",error);
            later(()->{ recordingState(null); JOptionPane.showMessageDialog(WaitMonitorFrame.this,ErrorReporter.describe(error),"Recording stopped",JOptionPane.ERROR_MESSAGE); });
        }
    }

    // -- Parts ----------------------------------------------------------------

    /** The bar across the top: the product, what's on show, how it's going, and the actions. */
    private final class Header extends Ui.Surface {
        private final boolean slim;
        private final Ui.Text title,subtitle;
        final Ui.Pill status;
        private final Ui.Button options,look,size;
        final Ui.Button record;
        private boolean narrow;
        Header() { this(false); }
        Header(boolean slim) {
            super(new BorderLayout(slim ? 12 : 16,0),()->Theme.now().panel(),"b"); this.slim=slim; setBorder(slim ? Ui.pad(8,14,9,14) : Ui.pad(12,18,13,18));
            title=Ui.text("",slim ? 0 : 1,Font.BOLD); subtitle=Ui.muted("",slim ? -2 : -1); status=new Ui.Pill(!slim);
            JPanel names=Ui.clear(new GridLayout(2,1,0,1)); names.add(title); names.add(subtitle);
            JLabel mark=new JLabel(new Ui.Mark(slim ? 26 : 28));
            add(slim ? mark : Ui.row(14,mark,Ui.text("Database Time Monitor",4,Font.BOLD),Ui.separator()),BorderLayout.WEST);
            add(names,BorderLayout.CENTER);
            options=new Ui.Button("",new Ui.Glyph(Ui.Shape16.SLIDERS),Ui.Kind.TOOL,WaitMonitorFrame.this::showPreferences);
            look=new Ui.Button("",null,Ui.Kind.TOOL,()->setAppearance(Theme.now().dark() ? Theme.Appearance.WHITE : Theme.Appearance.BLACK));
            size=new Ui.Button("",new Ui.Glyph(slim ? Ui.Shape16.GROW : Ui.Shape16.SHRINK),Ui.Kind.TOOL,()->setSmall(!small));
            record=new Ui.Button("",null,Ui.Kind.PRIMARY,WaitMonitorFrame.this::record);
            JPanel actions=Ui.row(slim ? 0 : 4,options,look,size);
            add(slim ? Ui.row(10,status,actions,record) : Ui.row(14,status,Ui.separator(),actions,record),BorderLayout.EAST);
            recording(false); label();
        }
        void name(String title,String subtitle) { this.title.setText(title); this.subtitle.setText(subtitle); this.subtitle.setToolTipText(subtitle); }
        void look() { label(); }
        /** Drops the words from the tools when there isn't room for them. */
        void fit(int width) { boolean tight=width<(slim ? 620 : 1180); if(tight!=narrow) { narrow=tight; label(); recording(recordingFile!=null); } }
        private void label() {
            boolean words=!slim && !narrow,dark=Theme.now().dark();
            look.setIcon(new Ui.Glyph(dark ? Ui.Shape16.SUN : Ui.Shape16.MOON));
            name(options,words,"Preferences","Preferences");
            name(look,words,dark ? "White" : "Black",dark ? "Switch to white" : "Switch to black");
            name(size,words,"Small window",slim ? "Back to the full window" : "Shrink into a corner of the screen");
        }
        private void name(Ui.Button button,boolean words,String text,String tip) { button.setText(words ? text : ""); button.setToolTipText(tip); button.getAccessibleContext().setAccessibleName(tip); }
        void recording(boolean on) {
            record.setKind(on ? Ui.Kind.DANGER : Ui.Kind.PRIMARY); record.setIcon(new Ui.Glyph(on ? Ui.Shape16.STOP : Ui.Shape16.RECORD));
            record.setText(slim && narrow ? "" : on ? "Stop recording" : "Record"); record.setEnabled(true);
            record.setToolTipText(on ? "Finish the recording and close its file" : "Record every database\u2019s figures to a CSV file");
            record.getAccessibleContext().setAccessibleName(on ? "Stop recording" : "Record");
        }
    }

    /** A line in the list of databases: a button, so it works from the keyboard too. */
    private final class Entry extends JToggleButton {
        private final DatabaseMonitor monitor;
        private final Ui.Pill pill=new Ui.Pill(false);
        private final Ui.Text line=Ui.muted("",-1);
        Entry(DatabaseMonitor monitor) {
            this.monitor=monitor; setLayout(new GridLayout(monitor==null ? 2 : 3,1,0,2)); setBorder(Ui.pad(9,12,9,10));
            Ui.Text name=Ui.text(monitor==null ? "All databases" : monitor.name(),0,Font.BOLD);
            add(monitor==null ? name : Ui.heading(name,null,Ui.row(0,pill)));
            if(monitor!=null) {
                Ui.Text address=new Ui.Text(monitor.connectString(),()->Ui.mono(12),()->Theme.now().muted()); add(address);
                setToolTipText(monitor.connectString()); setComponentPopupMenu(menu());
                getInputMap().put(KeyStroke.getKeyStroke("DELETE"),"remove"); getInputMap().put(KeyStroke.getKeyStroke("BACK_SPACE"),"remove");
                getActionMap().put("remove",new AbstractAction() { @Override public void actionPerformed(ActionEvent event) { askToRemove(monitor); } });
            } else line.setText("One chart for each");
            add(line); getAccessibleContext().setAccessibleName(monitor==null ? "All databases" : monitor.name());
            addActionListener(event->select(monitor)); update();
        }
        private JPopupMenu menu() {
            JPopupMenu menu=new JPopupMenu(); JMenuItem again=new JMenuItem("Try again"),edit=new JMenuItem("Edit\u2026"),remove=new JMenuItem("Remove\u2026");
            edit.addActionListener(event->edit(monitor)); remove.addActionListener(event->askToRemove(monitor)); again.addActionListener(event->retry(monitor)); menu.add(again); menu.add(edit); menu.add(remove);
            menu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
                @Override public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent event) { again.setEnabled(monitor.canRetry()); }
                @Override public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent event) { }
                @Override public void popupMenuCanceled(javax.swing.event.PopupMenuEvent event) { }
            });
            return menu;
        }
        void update() { if(monitor!=null) { DatabaseStrip.Status.show(pill,monitor); line.setText(DatabaseStrip.Status.line(monitor)); } }
        @Override public void updateUI() { setUI(new javax.swing.plaf.basic.BasicToggleButtonUI()); setContentAreaFilled(false); setOpaque(false); setFocusPainted(false); if(getComponentPopupMenu()!=null) SwingUtilities.updateComponentTreeUI(getComponentPopupMenu()); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=Ui.smooth(graphics); Shape shape=new java.awt.geom.RoundRectangle2D.Float(.5f,.5f,getWidth()-1f,getHeight()-1f,8,8);
            if(isSelected() || getModel().isRollover()) { g.setColor(isSelected() ? Theme.now().selection() : Theme.now().track()); g.fill(shape); }
            if(isFocusOwner()) { g.setColor(Theme.now().accent()); g.draw(shape); }
            g.dispose();
        }
    }
}
