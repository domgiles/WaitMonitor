package com.dom.waitmonitor;


import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.LayoutManager;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;


public class ErrorPanel extends JPanel {

    private FormLayout mainLayout = new FormLayout("f:p:n, f:m:g", "c:max(d;15dlu):g, c:max(d;12dlu):n, c:3dlu:n");

    private JLabel connectStringLabel = new JLabel();
    private Color greenColor = new Color(4, 203, 0);
    private JLabel errorMessage = new JLabel();

    public ErrorPanel(String cs, String message) throws Exception {
        connectStringLabel.setText(cs);
        connectStringLabel.setUI(new VerticalLabelUI(true));
        connectStringLabel.setHorizontalAlignment(JLabel.CENTER);
        errorMessage.setText(message);
        jbInit();
    }

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g); // paints everything else
        g.setColor(new Color(146, 146, 146, 125));
        g.drawLine(0, this.getHeight() - 1, this.getWidth(), this.getHeight() - 1);
        g.drawLine(30, 0, 30, this.getHeight() - 1);
    }

    public ErrorPanel(boolean b) {
        super(b);
    }

    public ErrorPanel(LayoutManager layoutManager) {
        super(layoutManager);
    }

    public ErrorPanel(LayoutManager layoutManager, boolean b) {
        super(layoutManager, b);
    }

    private void jbInit() throws Exception {
        this.setLayout(mainLayout);
        this.setBackground(Color.black);
        this.setOpaque(true);
        connectStringLabel.setFont(new Font("Arial", 1, 12));
        connectStringLabel.setForeground(greenColor);
        connectStringLabel.setPreferredSize(new Dimension(30, 10));
        errorMessage.setFont(new Font("Arial", 1, 12));
        errorMessage.setForeground(greenColor);
        errorMessage.setHorizontalTextPosition(SwingConstants.CENTER);
        this.add(connectStringLabel, new CellConstraints(1, 1, 1, 2, CellConstraints.FILL, CellConstraints.FILL));
        this.add(errorMessage, new CellConstraints(2, 1, 1, 1, CellConstraints.DEFAULT, CellConstraints.DEFAULT));
    }
}
