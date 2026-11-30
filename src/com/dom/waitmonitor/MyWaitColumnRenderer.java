package com.dom.waitmonitor;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.TableCellRenderer;


public class MyWaitColumnRenderer extends JLabel implements TableCellRenderer {
    // This method is called each time a column header
    // using this renderer needs to be rendered.

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g); // paints everything else
        g.setColor(new Color(146, 146, 146, 125));
        g.drawLine(0, this.getHeight() - 1, this.getWidth(), this.getHeight() - 1);
        //g.drawLine((int)cpuChart.getLocation().getX() - 2, 0, (int)cpuChart.getLocation().getX() - 2, this.getHeight() - 1);
    }

    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int rowIndex, int vColIndex) {
        // 'value' is column header value of column 'vColIndex'
        // rowIndex is always -1
        // isSelected is always false
        // hasFocus is always false

        // Configure the component with the specified value
        setBackground(Color.black);
        setOpaque(true);
        setForeground(new Color(45, 247, 14));
        setFont(new Font("Arial", Font.BOLD, 11));
        setText(value.toString());
        setHorizontalAlignment(SwingConstants.CENTER);

        // Set tool tip if desired
        setToolTipText((String)value);

        // Since the renderer is a component, return itself
        return this;
    }

    // The following methods override the defaults for performance reasons

    public void validate() {
    }

    public void revalidate() {
    }

    protected void firePropertyChange(String propertyName, Object oldValue, Object newValue) {
    }

    public void firePropertyChange(String propertyName, boolean oldValue, boolean newValue) {
    }
}
