package com.dom.waitmonitor;

import java.awt.*;
import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;

    /** Keep standard scrollbar input handling while painting only this view's scrollbars. */
final class MonitorScrollBarUI extends BasicScrollBarUI {
        @Override protected void configureScrollBarColors() {
            super.configureScrollBarColors();
            trackColor=Color.BLACK;
            thumbColor=new Color(90,90,90);
            scrollbar.setBackground(Color.BLACK);
            scrollbar.setBorder(BorderFactory.createEmptyBorder());
        }
        @Override protected void installDefaults() {
            super.installDefaults();
            scrollBarWidth=12;
        }
        private JButton arrow(int direction) {
            JButton button=new JButton();
            Dimension hidden=new Dimension(0,0);
            button.setPreferredSize(hidden);
            button.setMinimumSize(hidden);
            button.setMaximumSize(hidden);
            button.setFocusable(false);
            button.setBorder(BorderFactory.createEmptyBorder());
            return button;
        }
        @Override protected JButton createDecreaseButton(int orientation) { return arrow(orientation); }
        @Override protected JButton createIncreaseButton(int orientation) { return arrow(orientation); }
        @Override protected void paintTrack(Graphics g,JComponent component,Rectangle bounds) {
            g.setColor(Color.BLACK);
            g.fillRect(bounds.x,bounds.y,bounds.width,bounds.height);
        }
        @Override protected void paintThumb(Graphics g,JComponent component,Rectangle bounds) {
            if(bounds.isEmpty() || !scrollbar.isEnabled()) return;
            g.setColor(isDragging || isThumbRollover() ? new Color(155,155,155) : thumbColor);
            g.fillRoundRect(bounds.x+2,bounds.y+2,Math.max(0,bounds.width-4),Math.max(0,bounds.height-4),6,6);
        }
    }
