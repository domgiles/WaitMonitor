package com.dom.waitmonitor;


import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.geom.Rectangle2D;

import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JPanel;


public class VerticalLabel extends JPanel {
    private static final Logger logger = Logger.getLogger(VerticalLabel.class.getName());
    private String myText = null;

    @Override
    public void paint(Graphics g) {
        super.paint(g);

        try {
            Graphics2D g2d = (Graphics2D)g;
            FontRenderContext frc = g2d.getFontRenderContext();
            Rectangle2D bounds = getFont().getStringBounds(getText(), frc);
            LineMetrics metrics = getFont().getLineMetrics(getText(), frc);
            float width = (float)bounds.getWidth(); // The width of our text
            float lineheight = metrics.getHeight(); // Total line height
            float ascent = metrics.getAscent(); // Top of text to baseline
            float x0 = (float)((getWidth() - width) / 2) + (width / 2);
            //float y0 = (float)((getHeight() - lineheight) / 2) + ascent;
            float y0 = (float)(getHeight() / 2);
            logger.fine("Painting Vertical Text : " + x0 + "  " + y0);
            //AffineTransform at = new AffineTransform();
            //at.setToRotation(Math.PI / 2.0, getWidth() / 2, (getHeight() / 2)); // Rotate around a point
            //at.setToRotation(Math.PI / 2.0, x0, y0); // Rotate around a point
            //g2d.setTransform(at);
            g2d.translate(getWidth() / 2, getHeight() / 2);
            g2d.drawString(getText(), 20, 0);
            g2d.rotate(Math.PI / 2.0);
            //g2d.drawString(getText(), x0, (float)(y0));
        } catch (Exception e) {
            com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Unexpected Exception",e);
        }
    }

    public void setText(String text) {
        this.myText = text;
    }

    public String getText() {
        return myText;
    }
}
