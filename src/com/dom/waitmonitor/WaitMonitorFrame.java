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
import java.io.*;
import java.text.DateFormat;
import java.util.List;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;


public class WaitMonitorFrame extends JFrame implements Runnable, PreferenceListener {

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
    private final RecordingSession recording = new RecordingSession();
    private boolean shutdownRequested;
    private final List<Window> auxiliaryWindows = new ArrayList<>();
    private transient List<ConnectionListener> connectionListeners = new ArrayList<ConnectionListener>();
    private transient Preference preferences = new Preference(2, true, Preference.EventTypes.ForegroundOnly);
    private VerticalFlowLayout verticalFlowLayout = new VerticalFlowLayout();
    private WaitMonitor waitMonitor = null;
    WaitChart wc = new WaitChart();

    public WaitMonitorFrame(WaitMonitor waitMonitor, SplashWindow splash) {
        this.waitMonitor = waitMonitor;
        try {
            initSources();
            jbInit();
            displayCharts();

            preferences.addPreferenceListener(this);
            workers.add("waitmonitor-recording", this);
        } catch (Exception e) {
            workers.close();
            recording.close();
            throw new IllegalStateException("Unable to initialize monitoring", e);
        }
    }

    public void startMonitoring() {
        workers.start();
    }

    /** Also used by the JVM shutdown hook. Do not call on the Swing event thread. */
    public void shutdownMonitoring() {
        workers.close();
        try {
            // If a driver or disk write ignores cancellation, do not wait again.
            if (workers.awaitStopped(0, java.util.concurrent.TimeUnit.SECONDS)) recording.close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Stop first, then wait away from the Swing event thread. Also handles programmatic disposal. */
    @Override public void dispose() {
        synchronized (this) {
            if (!shutdownRequested) {
                shutdownRequested = true;
                workers.requestStop();
                Thread shutdown = new Thread(this::shutdownMonitoring, "waitmonitor-shutdown");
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
                workers.add("waitmonitor-poll-" + serversConnected, at);
                workers.add("waitmonitor-chart-" + serversConnected, wc);
            } catch (Exception e) {
                ErrorPanel errorPanel = new ErrorPanel((md.getDisplayName() == null) ? md.getConnectString() : md.getDisplayName(), "Unable to conect to server : " + e.getMessage());
                errorPanel.setOpaque(true);
                errorPanel.setBackground(Color.BLACK);
                chartList.add(errorPanel);
                logger.log(Level.SEVERE, "Failed to connect to database : " + md.getConnectString(), e);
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
            wc.setPreferredSize(new Dimension(400, 167));
            chartParentPanel.add(wc);
        }
    }


    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    recording.write(writer -> {
                        writer.print(DateFormat.getTimeInstance().format(new Date(System.currentTimeMillis())) + ", ");
                        for (JPanel chart : chartList) {
                            if (chart instanceof WaitChart) writer.println(" " + ((WaitChart) chart).getFormattedResults());
                        }
                    });
                } catch (IOException e) {
                    logger.log(Level.SEVERE, "Recording stopped after a write failure", e);
                }
                Thread.sleep(preferences.getRefreshRate());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            recording.close();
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
        try {
            if (recordButton.isSelected()) {
                String OUTPUTFILE = "waits";
                String fileName = OUTPUTFILE + DateFormat.getDateTimeInstance().format(new Date(System.currentTimeMillis()));
                fileName = fileName.replaceAll("[\\W]", "");
                File monitorFile = new File(fileName + ".csv");

                logger.fine("Creating output file " + fileName + ".csv");
                synchronized (recording) {
                    recording.start(monitorFile.toPath());
                    recording.write(writer -> {
                        for (JPanel chart : chartList) {
                            if (chart instanceof WaitChart) writer.print(((WaitChart) chart).getConnectString() + "\t");
                        }
                        writer.println();
                        writer.print("Time  ");
                        for (JPanel chart : chartList) {
                            if (chart instanceof WaitChart) {
                                writer.print("CPU Time, Scheduler, User I/O, System I/O, Concurrency, Application, Commit, Configuration, Administrative, Network, Queuing, Other");
                            }
                        }
                        writer.println();
                    });
                }
                JOptionPane.showMessageDialog(this, "Recording data into file " + fileName + ".csv.\nPressing the record button again will halt the recording", "Recording",
                        JOptionPane.INFORMATION_MESSAGE, imageBigRecord);

            } else {
                recording.stop();
                JOptionPane.showMessageDialog(this, "Stopping recording", "Recording", JOptionPane.INFORMATION_MESSAGE, imageBigRecord);
            }
        } catch (IOException | IllegalStateException ex) {
            recordButton.setSelected(false);
            logger.log(Level.SEVERE, "Unable to write to results file", ex);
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
