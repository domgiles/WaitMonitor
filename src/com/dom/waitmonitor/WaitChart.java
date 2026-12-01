package com.dom.waitmonitor;

import com.dom.util.Constants.LookAndFeel;
import com.dom.util.Constants.State;
import com.dom.util.graphs.Chart;
import com.dom.waitmonitor.dbmonitor.AnalysisThread;
import com.dom.waitmonitor.dbmonitor.WaitEvent;
import com.dom.waitmonitor.dbmonitor.SampleSnapshot;
import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;

import javax.swing.*;
import javax.swing.event.CellEditorListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.util.EventObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;


public class WaitChart extends JPanel implements Runnable, TableCellEditor, TableCellRenderer {

    private AbstractTableModel waitEventsModel = null;
    private AnalysisThread analysisThread = null;
    private String displayName;
    private final RecordingCursor recordingCursor = new RecordingCursor();
    private List<WaitEvent> displayedEvents = java.util.Collections.emptyList();
    private SampleSnapshot displayedSnapshot = SampleSnapshot.empty();
    private volatile boolean stopped;
    private int oldCPUCount = 0;
    private Chart chart = null;
    private final Color greenColor = new Color(4, 203, 0);
    private final FormLayout mainLayout = new FormLayout("f:p:n, f:m:n, f:m:n, f:m:n, f:max(p;20dlu):g, f:3dlu:n, f:p:n", "c:max(d;15dlu):g, c:3dlu:n");
    private final JLabel connectStringLabel = new JLabel();
    private final JScrollPane jScrollPane1 = new JScrollPane();
    private final JTable topWaitEventsTable = new JTable();
    private LookAndFeel lookAndFeel = LookAndFeel.BLACK;
    private Preference preferences = null;
    private volatile State state = State.RUNNING;
    private volatile State requestedState = state;
    private static final int NUMBEROFTICKS = 120;
    private static final Logger logger = Logger.getLogger(WaitChart.class.getName());
    private static final String[] COLUMNS = new String[]{"Wait Event", "Wait %", "Time Waited", "Waits"};


    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
        return (JPanel) value;
    }


    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g); // paints everything else
        g.setColor(new Color(146, 146, 146, 125));
        g.drawLine(0, this.getHeight() - 1, this.getWidth(), this.getHeight() - 1);
    }

    public WaitChart(AnalysisThread at, String displayName, Preference pref) {

        logger.fine("Wait Chart Started");
        try {
            analysisThread = at;
            this.displayName = displayName;
            preferences = pref;

            connectStringLabel.setText(at.getShortConnectString());
            connectStringLabel.setUI(new VerticalLabelUI(true));
            connectStringLabel.setHorizontalAlignment(JLabel.CENTER);

            chart = new Chart(Chart.ChartType.AREACHART, NUMBEROFTICKS, 12, new Color[]{new Color(4, 203, 0), // CPU Time : Green
                    new Color(204, 255, 207), // Scheduler : Light Green
                    new Color(0, 74, 231), // User I/O : Blue
                    new Color(0, 143, 234), // System I/O : Cyan
                    new Color(142, 26, 3), // Concurrency : Dark Red
                    new Color(192, 41, 2), // Application : Red
                    new Color(226, 105, 0), // Commit : Orange
                    new Color(91, 69, 9), // Configuration : Brown
                    new Color(115, 116, 85), // Administrative : Light Brown
                    new Color(162, 147, 116), // Network : Gray Brown
                    new Color(196, 182, 156), // Queuing : Light Gray Brown
                    new Color(240, 110, 170)}, // Other : Pink
                    new String[]{"CPU Time", // CPU Time : Green
                            "Scheduler", // Scheduler : Light Green
                            "User I/O", // User I/O : Blue
                            "System I/O", // System I/O : Cyan
                            "Concurrency", // Concurrency : Dark Red
                            "Application", // Application : Red
                            "Commit", // Commit : Orange
                            "Configuration", // Configuration : Brown
                            "Administrative", // Administrative : Light Brown
                            "Network", // Network : Gray Brown
                            "Queuing", // Queuing : Light Gray Brown
                            "Other"}, lookAndFeel); // Other : Pink
            chart.setYAxisLabel("Sessions");
            chart.setDrawingGrid(true);
            chart.setDrawingFloatingLegend(true);
            chart.setYAxisVisible(true);
            chart.setDrawingYAxisLabel(true);
            chart.setLookandFeel(lookAndFeel);
            chart.setDrawingXAxisTime(true);
            chart.setChartStrokeThickness(2.0f);
            chart.getYAxis().setScaler(100d);
            chart.setLegendValueScaler(100d);
            chart.setDrawOnlyNonZeroLegendValues(true);
            chart.setRefreshRate(preferences.getRefreshRate());
            chart.setDisplayMessageFont(new Font("Arial", Font.BOLD, 12));
            if (displayName != null) {
                chart.setInsetTitle(displayName, Chart.ChartLocation.TOP_LEFT);
            }

            logger.fine("Chart Created");

            chart.setDynamicallyReset(pref.isDynamicallyReset());
            this.setBackground(Color.BLACK);
            initTable();
            jbInit();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to initialize database chart", e);
        }

        logger.fine("New WaitChart() created");
    }

    private void displayCPUCount() {
        HashMap<String, Integer> cpuInfo = new HashMap<>();
        if (oldCPUCount != displayedSnapshot.getCpuCount()) {
            if (analysisThread != null) {
                cpuInfo.put("CPUCores", displayedSnapshot.getCpuCount() * 100);
                chart.setAdditionalValueLines(cpuInfo);
                logger.fine("CPU Count = " + displayedSnapshot.getCpuCount());
            }
            assert analysisThread != null;
            oldCPUCount = displayedSnapshot.getCpuCount();
        }

    }

    private void initTable() {
        waitEventsModel = new AbstractTableModel() {

            public int getRowCount() {
                int result = 0;
                if (analysisThread != null) {
                    List<WaitEvent> events = displayedEvents;
                    result = events.size();
                }
                return result;
            }

            public int getColumnCount() {
                return 4;
            }

            public Object getValueAt(int row, int column) {
                Object result = null;
                if (analysisThread != null) {
                    List<WaitEvent> events = displayedEvents;
                    WaitEvent we = events.get(row);
                    if (column == 0) {
                        result = we.getEvent();
                    } else if (column == 1) {
                        result = we;
                    } else if (column == 2) {
                        result = we.getTimeWaited();
                    } else {
                        result = we.getTotalWaits();
                    }
                }
                return result;
            }

            public String getColumnName(int column) {
                return COLUMNS[column];
            }

            public boolean isCellEditable(int row, int column) {
                return true;
            }

            public Class getColumnClass(int column) {

                if (column == 0) {
                    return String.class;
                } else if (column == 1) {
                    return String.class;
                } else if (column == 2) {
                    return Integer.class;
                } else {
                    return Integer.class;
                }
            }

        };

        topWaitEventsTable.setModel(waitEventsModel);
        topWaitEventsTable.getColumnModel().getColumn(1).setCellRenderer(new WaitTimeRenderer());
        topWaitEventsTable.setRowHeight(15);
        topWaitEventsTable.setBackground(Color.black);
        topWaitEventsTable.setForeground(new Color(45, 247, 14));
        topWaitEventsTable.setFont(new Font("Arial", 1, 10));
        topWaitEventsTable.getColumnModel().getColumn(0).setHeaderRenderer(new MyWaitColumnRenderer());
        topWaitEventsTable.getColumnModel().getColumn(1).setHeaderRenderer(new MyWaitColumnRenderer());
        topWaitEventsTable.getColumnModel().getColumn(2).setHeaderRenderer(new MyWaitColumnRenderer());
        topWaitEventsTable.getColumnModel().getColumn(3).setHeaderRenderer(new MyWaitColumnRenderer());
        topWaitEventsTable.getColumnModel().getColumn(0).setPreferredWidth(200);
        topWaitEventsTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        topWaitEventsTable.getColumnModel().getColumn(3).setPreferredWidth(80);
        topWaitEventsTable.setShowHorizontalLines(false);
        topWaitEventsTable.setShowVerticalLines(false);

    }

    public WaitChart() {
        super();
    }

    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                SampleSnapshot sample = analysisThread.getSnapshot();
                boolean connected = analysisThread.isConnected();
                String message = analysisThread.isInError() ? "Can't connect to the database : " + analysisThread.getErrorMessage()
                        : "Attempting to connect to the database : " + analysisThread.getShortConnectString();
                SwingUtilities.invokeAndWait(() -> {
                    if (stopped) return;
                    displayedSnapshot = sample;
                    displayedEvents = sample.getEvents();
                    displayCPUCount();
                    chart.setRefreshRate(preferences.getRefreshRate());
                    chart.setDynamicallyReset(preferences.isDynamicallyReset());
                    chart.setDisplayMessage(connected ? "" : message);
                    try {
                        chart.putData(connected ? convertWaits(sample.getClasses()) : new Integer[]{0,0,0,0,0,0,0,0,0,0,0,0});
                    } catch (Exception e) { throw new IllegalStateException("Unable to update chart", e); }
                    waitEventsModel.fireTableDataChanged();
                });
                Thread.sleep(preferences.getRefreshRate());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Chart update stopped",e);
        } finally {
            stopped = true;
        }
    }

    public String getDisplayName() {
        return displayName;
    }

    private static final String[] RECORDING_METRICS = {"CPU Time", "Scheduler", "User I/O", "System I/O", "Concurrency", "Application", "Commit", "Configuration", "Administrative", "Network", "Queuing", "Other"};

    public void writeRecordingSample(java.io.PrintWriter writer) {
        recordingCursor.write(writer,displayName,analysisThread,sample -> recordingValues(sample.getClasses()));
    }

    public Long[] getRecordingValues() {
        return recordingValues(analysisThread == null ? java.util.Collections.emptyMap() : analysisThread.getSnapshot().getClasses());
    }

    private Long[] recordingValues(Map<String, WaitEvent> values) {
        Long[] result = new Long[RECORDING_METRICS.length];
        for (int i=0; i<result.length; i++) {
            WaitEvent event=values.get(RECORDING_METRICS[i]);
            result[i]=event==null ? 0L : event.getTimeWaited();
        }
        return result;
    }

    private Integer[] convertWaits(Map<String, WaitEvent> values) {
        Long[] rates=recordingValues(values);
        Integer[] result=new Integer[rates.length];
        for (int i=0; i<result.length; i++) result[i]=(int)Math.min(Integer.MAX_VALUE,Math.max(0,rates[i]));
        return result;
    }

    protected void moveToRequestedState() {
        state = requestedState;
    }


    public WaitChart(boolean b) {
        super(b);
    }

    public void setState(State state) {
        this.state = state;
    }

    protected void setDoingNothing() {
        state = State.DOINGNOTHING;
    }

//    public void setDynamicallyReset(boolean dynamicallyReset) {
//        chart.setDynamicallyReset(dynamicallyReset);
//    }


    public State getState() {
        return state;
    }

    public WaitChart(LayoutManager layoutManager) {
        super(layoutManager);
    }

    public WaitChart(LayoutManager layoutManager, boolean b) {
        super(layoutManager, b);
    }

    private void jbInit() throws Exception {
        this.setLayout(mainLayout);
        chart.setPreferredSize(new Dimension(300, 10));
        topWaitEventsTable.setBackground(Color.black);
        jScrollPane1.setBounds(new Rectangle(20, 265, 4, 4));
        jScrollPane1.setPreferredSize(new Dimension(350, 110));
        jScrollPane1.getViewport().setBackground(Color.black);
        topWaitEventsTable.setOpaque(true);
        this.add(chart, new CellConstraints(5, 1, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        jScrollPane1.getViewport().add(topWaitEventsTable);
        jScrollPane1.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        jScrollPane1.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER);
        connectStringLabel.setFont(new Font("Arial", 1, 12));
        connectStringLabel.setForeground(greenColor);
        connectStringLabel.setPreferredSize(new Dimension(20, 10));
        topWaitEventsTable.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        this.add(jScrollPane1, new CellConstraints(7, 1, 1, 2, CellConstraints.FILL, CellConstraints.FILL));
        this.add(connectStringLabel, new CellConstraints(1, 1, 1, 2, CellConstraints.FILL, CellConstraints.FILL));
    }

    public void setLookAndFeel(LookAndFeel lookAndFeel) {

        //chart.setLookandFeel(lookAndFeel);

        this.lookAndFeel = lookAndFeel;
        switch (lookAndFeel) {
            case WHITE: {
                this.setBackground(Color.white);
                for (Component component : this.getComponents()) {
                    if (component instanceof JLabel) {
                        component.setForeground(Color.black);
                        component.setFont(new Font("Arial", 1, 10));
                    }
                }

            }
            break;
            case BLACK: {
                this.setBackground(Color.black);
                for (Component component : this.getComponents()) {
                    if (component instanceof JLabel) {
                        component.setForeground(new Color(45, 247, 14));
                        component.setFont(new Font("Arial", 1, 10));
                    }
                }

            }
            break;
        }

    }

    public String getConnectString() {
        return analysisThread.getConnectString();
    }


    public Component getTableCellEditorComponent(JTable jTable, Object object, boolean b, int i, int i2) {
        return this;
    }

    public Object getCellEditorValue() {
        return this;
    }

    public boolean isCellEditable(EventObject eventObject) {
        return true;
    }

    public boolean shouldSelectCell(EventObject eventObject) {
        return false;
    }

    public boolean stopCellEditing() {
        return true;
    }

    public void cancelCellEditing() {
    }

    public void addCellEditorListener(CellEditorListener cellEditorListener) {
    }

    public void removeCellEditorListener(CellEditorListener cellEditorListener) {
    }
}
