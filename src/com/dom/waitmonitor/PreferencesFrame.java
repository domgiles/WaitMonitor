package com.dom.waitmonitor;


import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;

import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.EventObject;


public class PreferencesFrame extends JDialog {

    private final FormLayout formLayout1 =
            new FormLayout("f:3dlu:n, f:max(d;20dlu):n, f:3dlu:n, f:max(d;20dlu):g, f:3dlu:n, f:max(d;20dlu):n, f:3dlu:n", "c:3dlu:n, c:max(d;15dlu):n, c:3dlu:n, c:max(d;15dlu):n, c:3dlu:n, c:max(d;15dlu):n, c:3dlu:n, c:max(d;15dlu):n, c:3dlu:n, c:3dlu:n");
    private final JLabel jLabel1 = new JLabel();

    private final JCheckBox rescaleIOChartsCheckBox = new JCheckBox();
    private Preference preferences = new Preference(5, true, Preference.EventTypes.ForegroundOnly);
    private final JComboBox<Preference.EventTypes> monitoredEventsType = new JComboBox<>();
    private JSpinner refreshRateSpinner = new JSpinner(new SpinnerNumberModel(preferences.getRefreshRate() / 1000, 1, 10, 1));
    private final JLabel jLabel2 = new JLabel();

    public PreferencesFrame(Preference preferences) {
        this.preferences = preferences;
        refreshRateSpinner = new JSpinner(new SpinnerNumberModel(preferences.getRefreshRate() / 1000, 1, 10, 1));
        rescaleIOChartsCheckBox.setSelected(preferences.isDynamicallyReset());
        try {
            jbInit();

        } catch (Exception e) {
            com.dom.waitmonitor.ErrorReporter.report(java.util.logging.Logger.getLogger(PreferencesFrame.class.getName()), java.util.logging.Level.SEVERE, "Unable to open preferences", e);
        }
    }

    private void jbInit() throws Exception {
        this.setModal(true);
        this.getContentPane().setLayout(formLayout1);
        this.setTitle("Preferences");
        this.setSize(new Dimension(400, 170));
        jLabel1.setText("Refresh Rate (in seconds)");
        refreshRateSpinner.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                refreshRateSpinnerChange(e);
            }

        });
        rescaleIOChartsCheckBox.setHorizontalAlignment(SwingConstants.LEFT);
        rescaleIOChartsCheckBox.setMargin(new Insets(0, 0, 0, 0));
        rescaleIOChartsCheckBox.setText("Automatically resize the maximum Y value");
        rescaleIOChartsCheckBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                rescaleIOChartsCheckBoxStateChanged(e);
            }

        });
        initializeMonitoringChoices(monitoredEventsType, preferences);
        monitoredEventsType.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                monitoredEventsTypeActionPerformed(e);
            }
        });
        jLabel2.setText("Monitored Events");
        this.getContentPane().add(jLabel1, new CellConstraints(2, 4, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(refreshRateSpinner, new CellConstraints(4, 4, 3, 1, CellConstraints.FILL, CellConstraints.CENTER));
        this.getContentPane().add(rescaleIOChartsCheckBox, new CellConstraints(2, 6, 5, 1, CellConstraints.FILL, CellConstraints.CENTER));
        this.getContentPane().add(monitoredEventsType, new CellConstraints(4, 8, 3, 1, CellConstraints.FILL, CellConstraints.CENTER));
        this.getContentPane().add(jLabel2, new CellConstraints(2, 8, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));

    }

    static void initializeMonitoringChoices(JComboBox<Preference.EventTypes> choices, Preference preferences) {
        for (Preference.EventTypes type : Preference.EventTypes.values()) choices.addItem(type);
        choices.setSelectedItem(preferences.getMonitoredEvents());
    }

    private void refreshRateSpinnerChange(EventObject e) {
        preferences.setRefreshRate((Integer) refreshRateSpinner.getValue());
    }

    private void rescaleIOChartsCheckBoxStateChanged(ActionEvent e) {
        preferences.setDynamicallyReset(rescaleIOChartsCheckBox.isSelected());
    }

    private void monitoredEventsTypeActionPerformed(ActionEvent e) {
        preferences.setMonitoredEvents((Preference.EventTypes) monitoredEventsType.getSelectedItem());
    }
}
