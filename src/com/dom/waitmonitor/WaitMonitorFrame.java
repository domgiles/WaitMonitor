package com.dom.waitmonitor;


import com.dom.util.layoutmanagers.VerticalFlowLayout;
import com.dom.waitmonitor.dbmonitor.AnalysisThread;
import com.dom.waitmonitor.concurrent.WorkerGroup;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.WaitMonitor;
import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.PrintWriter;
import java.text.DateFormat;
import java.util.List;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;


public class WaitMonitorFrame extends JFrame implements PreferenceListener {

    private final FormLayout buttonLayout = new FormLayout("f:p:n, f:3dlu:n, f:p:n, f:3dlu:n, f:p:n, f:3dlu:n", "c:p:n");
    private final FormLayout formLayout1 = new FormLayout("f:p:g, f:p:n", "c:max(d;15dlu):n, c:3dlu:n, c:3dlu:n");
    private final FormLayout mainFormLayout = new FormLayout("f:max(d;20dlu):g", "c:max(d;12dlu):n, c:max(d;11dlu):n, c:3dlu:n, c:max(d;15dlu):g");
    private ImageIcon imageBigRecord = new ImageIcon();
    private ImageIcon imageColor = new ImageIcon();
    private ImageIcon imagePreferences = new ImageIcon();
    private ImageIcon imageRecord = new ImageIcon();
    private JButton keyButton = new JButton();
    private JButton preferencesButton = new JButton();
    private final JLabel topTenHeaderLabel = new JLabel();
    private final JLabel waitClassHeaderLabel = new JLabel();
    private final JPanel buttonPanel = new JPanel();
    private final JPanel chartParentPanel = new JPanel();
    private final JPanel headerLabelsPanel = new JPanel();
    private final JPanel myContentPanel = new JPanel();
    private JScrollPane tableScrollPanel = new JScrollPane();
    private JToggleButton recordButton = new JToggleButton();
    private List<JPanel> chartList = new LinkedList<JPanel>();
    private static final Logger logger = Logger.getLogger(WaitMonitorFrame.class.getName());
    private final WorkerGroup workers = new WorkerGroup();
    private RecordingWorker recording;
    private final Map<JPanel,JPanel> databaseViews=new IdentityHashMap<>();
    private AshConsent ashConsent;
    private MonitoredDatabase ashConfirmed;
    private volatile boolean shutdownRequested;
    private Runnable exitAfterShutdown=()->{};

    /** Only the standalone entry point owns JVM termination; embedded frames still just dispose. */
    void exitApplicationOnClose() { exitAfterShutdown=()->System.exit(0); }
    private final List<Window> auxiliaryWindows = new ArrayList<>();
    private transient List<ConnectionListener> connectionListeners = new ArrayList<ConnectionListener>();
    private transient Preference preferences = new Preference(2, true, Preference.EventTypes.ForegroundOnly);
    private VerticalFlowLayout verticalFlowLayout = new VerticalFlowLayout();
    private WaitMonitor waitMonitor = null;
    WaitChart wc = new WaitChart();

    public WaitMonitorFrame(WaitMonitor waitMonitor, SplashWindow splash) {
        this(waitMonitor,splash,null,null);
    }

    WaitMonitorFrame(WaitMonitor waitMonitor,SplashWindow splash,AshConsent consent,MonitoredDatabase confirmed) {
        this.ashConsent=consent;
        this.ashConfirmed=confirmed;
        this.waitMonitor = waitMonitor;
        try {
            WaitMonitorFactory.validateConfiguration(waitMonitor);
            initSources();
            jbInit();
            displayCharts();

            preferences.addPreferenceListener(this);
            recording = new RecordingWorker(java.nio.file.Paths.get("."), preferences::getRefreshRate, this::writeRecordingSamples,
                    new RecordingWorker.Listener() {
                        public void started(java.nio.file.Path file) { SwingUtilities.invokeLater(() -> {
                            if(shutdownRequested) return;
                            recordButton.setEnabled(true);
                            JOptionPane.showMessageDialog(WaitMonitorFrame.this,"Recording data into file " + file.getFileName() + ".\nPressing the record button again will halt the recording","Recording",JOptionPane.INFORMATION_MESSAGE,imageBigRecord);
                        }); }
                        public void stopped() { SwingUtilities.invokeLater(() -> {
                            if(shutdownRequested) return;
                            recordButton.setSelected(false);
                            recordButton.setEnabled(true);
                            JOptionPane.showMessageDialog(WaitMonitorFrame.this,"Stopping recording","Recording",JOptionPane.INFORMATION_MESSAGE,imageBigRecord);
                        }); }
                        public void failed(Exception error) {
                            ErrorReporter.report(logger,Level.SEVERE,"Recording stopped",error);
                            SwingUtilities.invokeLater(() -> {
                                if(shutdownRequested) return;
                                recordButton.setSelected(false);
                                recordButton.setEnabled(true);
                                JOptionPane.showMessageDialog(WaitMonitorFrame.this,ErrorReporter.describe(error),"Recording stopped",JOptionPane.ERROR_MESSAGE);
                            });
                        }
                    });
            workers.add("waitmonitor-recording", recording);
        } catch (Exception e) {
            workers.close();
            if(recording!=null) recording.close();
            throw new IllegalStateException("Unable to initialize monitoring", e);
        }
    }

    public void startMonitoring() {
        workers.start();
    }

    /** Also used by the JVM shutdown hook. Do not call on the Swing event thread. */
    public void shutdownMonitoring() {
        if(recording!=null) recording.close();
        workers.close();
    }

    /** Stop first, then wait away from the Swing event thread. Also handles programmatic disposal. */
    @Override public void dispose() {
        synchronized (this) {
            if (!shutdownRequested) {
                shutdownRequested = true;
                workers.requestStop();
                Thread shutdown = new Thread(new ApplicationShutdown(this::shutdownMonitoring,exitAfterShutdown), "waitmonitor-shutdown");
                shutdown.setDaemon(false);
                shutdown.start();
            }
        }
        for (Window window : new ArrayList<>(auxiliaryWindows)) window.dispose();
        super.dispose();
    }

    private void showOwnedWindow(Window window) {
        auxiliaryWindows.add(window);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { auxiliaryWindows.remove(window); }
        });
        centerAndShow(window);
    }

    @Override
    public void paint(Graphics g) {
        super.paint(g); // paints everything else
        g.setColor(new Color(146, 146, 146, 125));
        int titleBarHeight = this.getHeight() - this.getContentPane().getHeight();
        //logger.fine("Title Bar Height = " + titleBarHeight);
        g.drawLine(0, (int) tableScrollPanel.getLocation().getY() + titleBarHeight - 4, this.getWidth(), (int) tableScrollPanel.getLocation().getY() + titleBarHeight - 4);

    }

    public void addConnectionListener(ConnectionListener cl) {
        connectionListeners.add(cl);
    }

    private void fireConnectionEvent(int percentageConnected) {
        for (ConnectionListener cl : connectionListeners) {
            cl.connectionEventOccured(percentageConnected);
        }
    }


    public void preferenceChanged() {
        //    for (JPanel chart : chartList) {
        //      if (chart instanceof OverviewChart) {
        //        ((OverviewChart)chart).setRefreshRate(preferences.getRefreshRate());
        //        ((OverviewChart)chart).setDynamicallyReset(preferences.isDynamicallyReset());
        //      }
        //    }
        logger.fine("Changing refresh rate");
    }

    private void initSources() throws Exception {
        int numberOfServers = waitMonitor.getMonitoredDatabase().size();
        int serversConnected = 0;
        AnalysisThread at = null;
        logger.fine("Init sources : " + waitMonitor.getMonitoredDatabase().size());
        for (MonitoredDatabase md : (List<MonitoredDatabase>) waitMonitor.getMonitoredDatabase()) {
            try {
                at = new AnalysisThread(md.getUsername(), md.getPassword(), "jdbc:oracle:thin:@" + md.getConnectString(), md.getCredentialsLocation(), preferences);
                wc = new WaitChart(at, md.getDisplayName(), preferences);
                chartList.add(wc);
                boolean xml=com.dom.waitmonitor.ash.AshAccess.forMonitor(md).isPresent();
                boolean remembered=ashConsent!=null && md.getActiveSessionHistory()==null && ashConsent.hasCandidate(md);
                if(xml || md==ashConfirmed || remembered) {
                    SessionWorker sessions=new SessionWorker(md,ashConsent,md==ashConfirmed);
                    databaseViews.put(wc,new SessionView(wc,sessions));
                    workers.add("waitmonitor-ash-"+serversConnected,sessions);
                }
                workers.add("waitmonitor-poll-" + serversConnected, at);
                workers.add("waitmonitor-chart-" + serversConnected, wc);
            } catch (Exception e) {
                ErrorPanel errorPanel = new ErrorPanel((md.getDisplayName() == null) ? md.getConnectString() : md.getDisplayName(), "Unable to connect to server: " + ErrorReporter.describe(e));
                errorPanel.setOpaque(true);
                errorPanel.setBackground(Color.BLACK);
                chartList.add(errorPanel);
                com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Unable to initialize database monitor",e);
            }
            int percentageComplete = (int) (((double) ++serversConnected / (double) numberOfServers) * 100D);
            fireConnectionEvent(percentageComplete);

        }
    }

    private void displayCharts() {
        chartParentPanel.setBackground(Color.black);
        verticalFlowLayout.setVgap(0);
        verticalFlowLayout.setHgap(0);
        verticalFlowLayout.setMaximizeOtherDimension(true);


        for (JPanel wc : chartList) {
            JPanel view=databaseViews.getOrDefault(wc,wc);
            // Reserve the separator outside both cards so child tables cannot paint over it.
            JPanel databasePanel=new JPanel(new BorderLayout());
            databasePanel.setBackground(Color.BLACK);
            databasePanel.setBorder(BorderFactory.createMatteBorder(0,0,1,0,new Color(73,73,73)));
            databasePanel.add(view,BorderLayout.CENTER);
            databasePanel.setPreferredSize(new Dimension(400,167));
            chartParentPanel.add(databasePanel);
        }
    }


    private void writeRecordingSamples(PrintWriter writer) {
        for (JPanel panel : chartList) {
            if (panel instanceof WaitChart) {
                WaitChart chart = (WaitChart) panel;
                chart.writeRecordingSample(writer);
            }
        }
    }

    private void preferencesButtonActionPerformed(ActionEvent e) {
        PreferencesFrame pf = new PreferencesFrame(preferences);
        pf.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        showOwnedWindow(pf);
    }

    public static void centerAndShow(Window aWindow) {
        //aWindow.pack();
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        Dimension window = aWindow.getSize();
        if (window.height > screen.height) {
            window.height = screen.height;
        }
        if (window.width > screen.width) {
            window.width = screen.width;
        }
        int xCoord = (screen.width / 2 - window.width / 2);
        int yCoord = (screen.height / 2 - window.height / 2);
        aWindow.setLocation(xCoord, yCoord);
        aWindow.setVisible(true);
    }


    private void recordButtonActionPerformed(ActionEvent e) {
        recordButton.setEnabled(false);
        try {
            if (recordButton.isSelected()) {
                String prefix = "waits" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("ddMMMyyyyHHmmss", java.util.Locale.ENGLISH));
                recording.startRecording(prefix);
            } else recording.stopRecording();
        } catch (IllegalArgumentException | IllegalStateException error) {
            recordButton.setSelected(false);
            recordButton.setEnabled(true);
            ErrorReporter.report(logger,Level.SEVERE,"Unable to change recording state",error);
        }
    }

    private void keyButtonActionPerformed(ActionEvent e) {
        WaitEventKeyFrame wekf = new WaitEventKeyFrame();
        showOwnedWindow(wekf);
    }


    private void jbInit() throws Exception {
        ClassLoader classloader = this.getClass().getClassLoader();
        myContentPanel.setBackground(Color.black);
        myContentPanel.setOpaque(true);
        this.setContentPane(myContentPanel);
        imageRecord = new ImageIcon(Objects.requireNonNull(classloader.getResource("images/record3.png")));
        imagePreferences = new ImageIcon(Objects.requireNonNull(classloader.getResource("images/preferences3.png")));
        imageBigRecord = new ImageIcon(Objects.requireNonNull(classloader.getResource("images/bigrecord.png")));
        imageColor = new ImageIcon(Objects.requireNonNull(classloader.getResource("images/colorwheel.png")));
        recordButton.setIcon(imageRecord);
        recordButton.setBorderPainted(false);
        recordButton.setToolTipText("Record Load : Press to start recording load info to a file");
        recordButton.setPreferredSize(new Dimension(16, 16));
        recordButton.setOpaque(true);
        recordButton.setBackground(Color.black);
        recordButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                recordButtonActionPerformed(e);
            }

        });
        preferencesButton.setIcon(imagePreferences);
        preferencesButton.setBorderPainted(false);
        preferencesButton.setToolTipText("Preferences : Press to change settings  ");
        preferencesButton.setPreferredSize(new Dimension(16, 16));
        preferencesButton.setOpaque(true);
        preferencesButton.setBackground(Color.black);
        preferencesButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                preferencesButtonActionPerformed(e);
            }

        });
        keyButton.setIcon(imageColor);
        keyButton.setBorderPainted(false);
        keyButton.setToolTipText("Color Descriptions");
        keyButton.setPreferredSize(new Dimension(16, 16));
        keyButton.setOpaque(true);
        keyButton.setBackground(Color.black);
        keyButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                keyButtonActionPerformed(e);
            }

        });
        buttonPanel.setLayout(buttonLayout);
        buttonPanel.add(recordButton, new CellConstraints(1, 1, 1, 1, CellConstraints.CENTER, CellConstraints.CENTER));
        buttonPanel.add(preferencesButton, new CellConstraints(3, 1, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        buttonPanel.add(keyButton, new CellConstraints(5, 1, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        buttonPanel.setBackground(Color.black);
        tableScrollPanel.getViewport().setBackground(Color.black);
        tableScrollPanel.setBackground(Color.BLACK);
        tableScrollPanel.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        tableScrollPanel.getVerticalScrollBar().setUI(new MonitorScrollBarUI());
        tableScrollPanel.getHorizontalScrollBar().setUI(new MonitorScrollBarUI());

        //this.setSize(600,200);
        headerLabelsPanel.setPreferredSize(new Dimension(10, 15));
        headerLabelsPanel.setLayout(formLayout1);
        headerLabelsPanel.setBackground(Color.black);
        waitClassHeaderLabel.setText("Wait Event Classes over Time");
        waitClassHeaderLabel.setHorizontalAlignment(SwingConstants.CENTER);
        waitClassHeaderLabel.setPreferredSize(new Dimension(400, 13));
        waitClassHeaderLabel.setFont(new Font("Arial", Font.BOLD, 11));
        waitClassHeaderLabel.setForeground(new Color(45, 247, 14));
        topTenHeaderLabel.setText("Top Ten Wait Events ");
        topTenHeaderLabel.setHorizontalAlignment(SwingConstants.CENTER);
        this.getContentPane().setLayout(mainFormLayout);
        topTenHeaderLabel.setFont(new Font("Arial", Font.BOLD, 11));
        topTenHeaderLabel.setForeground(new Color(45, 247, 14));
        topTenHeaderLabel.setPreferredSize(new Dimension(350, 200));
        //this.setSize(new Dimension(800, 220));
        //this.getContentPane().add(wc);
        this.getContentPane().add(buttonPanel, new CellConstraints(1, 1, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        //this.getContentPane().add(wc, new CellConstraints(1, 3, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        headerLabelsPanel.add(waitClassHeaderLabel, new CellConstraints(1, 1, 1, 1, CellConstraints.CENTER, CellConstraints.CENTER));
        headerLabelsPanel.add(topTenHeaderLabel, new CellConstraints(2, 1, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(headerLabelsPanel, new CellConstraints(1, 2, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        //tableScrollPanel.getViewport().add(monitorTable, null);
        chartParentPanel.setLayout(verticalFlowLayout);
        tableScrollPanel.getViewport().add(chartParentPanel, null);
        this.getContentPane().add(tableScrollPanel, new CellConstraints(1, 4, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        tableScrollPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        //monitorTable.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        this.setResizable(false);
    }


}
