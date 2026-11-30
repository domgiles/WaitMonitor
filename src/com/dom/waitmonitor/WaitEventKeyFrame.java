package com.dom.waitmonitor;


import com.dom.util.graphs.GradientLabel;

import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;


public class WaitEventKeyFrame extends JFrame {
    private static final Logger logger = Logger.getLogger(WaitEventKeyFrame.class.getName());
    private FormLayout mainLayout =
        new FormLayout("f:max(d;8dlu):n, f:15px:n,f:3dlu:n, f:m:g", "c:5dlu:n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n, c:max(d;12dlu):n");
    private JLabel jLabel1 = new JLabel();
    private JPanel holderPanel = new JPanel();
    //private LookAndFeel lookAndFeel = LookAndFeel.BLACK;

    static final Map<String, Color> barColours = new HashMap<String, Color>() {
        {
            put("Other", new Color(240, 110, 170)); // Other : Pink
            put("Queuing", new Color(196, 182, 156)); // Queuing : Light Gray Brown
            put("Network", new Color(162, 147, 116)); // Network : Gray Brown
            put("Administrative", new Color(115, 116, 85)); // Administrative : Light Brown
            put("Configuration", new Color(91, 69, 9)); // Configuration : Brown
            put("Commit", new Color(226, 105, 0)); // Commit : Orange
            put("Application", new Color(192, 41, 2)); // Application : Red
            put("Concurrency", new Color(142, 26, 3)); // Concurrency : Dark Red
            put("System I/O", new Color(0, 143, 234)); // System I/O : Cyan
            put("User I/O", new Color(0, 74, 231)); // User I/O : Blue
            put("Scheduler", new Color(204, 255, 207)); // Scheduler : Light Green
            put("CPU", new Color(4, 203, 0)); // CPU : Green
        }
    };
    GradientLabel cpuLabel = new GradientLabel(barColours.get("CPU"));
    GradientLabel schedulerLabel = new GradientLabel(barColours.get("Scheduler"));
    GradientLabel userIOLabel = new GradientLabel(barColours.get("User I/O"));
    GradientLabel SystemIOLabel = new GradientLabel(barColours.get("System I/O"));
    GradientLabel concurrencyLabel = new GradientLabel(barColours.get("Concurrency"));
    GradientLabel applicationLabel = new GradientLabel(barColours.get("Application"));
    GradientLabel commitLabel = new GradientLabel(barColours.get("Commit"));
    GradientLabel configurationLabel = new GradientLabel(barColours.get("Configuration"));
    GradientLabel AdministrativeLabel = new GradientLabel(barColours.get("Administrative"));
    GradientLabel networkLabel = new GradientLabel(barColours.get("Network"));
    GradientLabel queuingLabel = new GradientLabel(barColours.get("Queuing"));
    GradientLabel otherLabel = new GradientLabel(barColours.get("Other"));
    private JLabel jLabel2 = new JLabel();
    private JLabel jLabel3 = new JLabel();
    private JLabel jLabel4 = new JLabel();
    private JLabel jLabel5 = new JLabel();
    private JLabel jLabel6 = new JLabel();
    private JLabel jLabel7 = new JLabel();
    private JLabel jLabel8 = new JLabel();
    private JLabel jLabel9 = new JLabel();
    private JLabel jLabel10 = new JLabel();
    private JLabel jLabel11 = new JLabel();
    private JLabel jLabel12 = new JLabel();


    public WaitEventKeyFrame() {
        super();
        try {
            //setLookAndFeel(lookAndFeel);
            this.setResizable(false);
            jbInit();

        } catch (Exception e) {
            // TODO: Add catch code
            com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Exception in jbInit()",e);
        }
    }

//    public void setLookAndFeel(PrettyChart.LookAndFeel lookAndFeel) {
//
//
//        this.lookAndFeel = lookAndFeel;
//        switch (lookAndFeel) {
//        case WHITE:
//            {
//                holderPanel.setBackground(Color.white);
//                for (Component component : this.getComponents()) {
//                    if (component instanceof JLabel) {
//                        component.setForeground(Color.black);
//                        component.setFont(new Font("Arial", 1, 10));
//                    }
//                }
//
//            }
//            break;
//        case BLACK:
//            {
//                holderPanel.setBackground(Color.black);
//                for (Component component : this.getComponents()) {
//                    if (component instanceof JLabel) {
//                        component.setForeground(new Color(45, 247, 14));
//                        component.setFont(new Font("Arial", 1, 10));
//                    }
//                }
//
//            }
//            break;
//        }
//
//    }

    private void jbInit() throws Exception {
        holderPanel.setLayout(mainLayout);

        this.setSize(new Dimension(130, 280));
        this.setContentPane(holderPanel);
        holderPanel.setBackground(Color.black);
        this.setForeground(new Color(45, 247, 14));
        cpuLabel.setOpaque(true);
        schedulerLabel.setOpaque(true);
        userIOLabel.setOpaque(true);
        SystemIOLabel.setOpaque(true);
        concurrencyLabel.setOpaque(true);
        commitLabel.setOpaque(true);
        configurationLabel.setOpaque(true);
        applicationLabel.setOpaque(true);
        AdministrativeLabel.setOpaque(true);
        networkLabel.setOpaque(true);
        queuingLabel.setOpaque(true);
        otherLabel.setOpaque(true);
        jLabel1.setText("DB CPU ");
        jLabel1.setForeground(new Color(45, 247, 14));
        jLabel1.setFont(new Font("Arial", 1, 10));
        jLabel2.setText("Scheduler");
        jLabel2.setForeground(new Color(45, 247, 14));
        jLabel2.setFont(new Font("Arial", 1, 10));
        jLabel3.setText("User I/O");
        jLabel3.setForeground(new Color(45, 247, 14));
        jLabel3.setFont(new Font("Arial", 1, 10));
        jLabel4.setText("System I/O");
        jLabel4.setForeground(new Color(45, 247, 14));
        jLabel4.setFont(new Font("Arial", 1, 10));
        jLabel5.setText("Concurrency");
        jLabel5.setForeground(new Color(45, 247, 14));
        jLabel5.setFont(new Font("Arial", 1, 10));
        jLabel6.setText("Application");
        jLabel6.setForeground(new Color(45, 247, 14));
        jLabel6.setFont(new Font("Arial", 1, 10));
        jLabel7.setText("Commit");
        jLabel7.setForeground(new Color(45, 247, 14));
        jLabel7.setFont(new Font("Arial", 1, 10));
        jLabel8.setText("Configuration");
        jLabel8.setForeground(new Color(45, 247, 14));
        jLabel8.setFont(new Font("Arial", 1, 10));
        jLabel9.setText("Administrative");
        jLabel9.setForeground(new Color(45, 247, 14));
        jLabel9.setFont(new Font("Arial", 1, 10));
        jLabel10.setText("Network");
        jLabel10.setForeground(new Color(45, 247, 14));
        jLabel10.setFont(new Font("Arial", 1, 10));
        jLabel11.setText("Queuing");
        jLabel11.setForeground(new Color(45, 247, 14));
        jLabel11.setFont(new Font("Arial", 1, 10));
        jLabel12.setText("Other");
        jLabel12.setForeground(new Color(45, 247, 14));
        jLabel12.setFont(new Font("Arial", 1, 10));
        applicationLabel.setOpaque(true);


        this.getContentPane().add(jLabel1, new CellConstraints(4, 1, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        holderPanel.add(cpuLabel, new CellConstraints(2, 2, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(schedulerLabel, new CellConstraints(2, 3, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(userIOLabel, new CellConstraints(2, 4, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(SystemIOLabel, new CellConstraints(2, 5, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(concurrencyLabel, new CellConstraints(2, 6, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(applicationLabel, new CellConstraints(2, 7, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(commitLabel, new CellConstraints(2, 8, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(configurationLabel, new CellConstraints(2, 9, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(AdministrativeLabel, new CellConstraints(2, 10, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(networkLabel, new CellConstraints(2, 11, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(queuingLabel, new CellConstraints(2, 12, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        holderPanel.add(otherLabel, new CellConstraints(2, 13, 1, 1, CellConstraints.FILL, CellConstraints.FILL));
        this.getContentPane().add(jLabel1, new CellConstraints(4, 2, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel2, new CellConstraints(4, 3, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel3, new CellConstraints(4, 4, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel4, new CellConstraints(4, 5, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel5, new CellConstraints(4, 6, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel6, new CellConstraints(4, 7, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel7, new CellConstraints(4, 8, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel8, new CellConstraints(4, 9, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel9, new CellConstraints(4, 10, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel10, new CellConstraints(4, 11, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel11, new CellConstraints(4, 12, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
        this.getContentPane().add(jLabel12, new CellConstraints(4, 13, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
    }
}
