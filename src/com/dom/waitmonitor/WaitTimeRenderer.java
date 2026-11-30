package com.dom.waitmonitor;


import com.dom.waitmonitor.dbmonitor.WaitEvent;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Transparency;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;


public class WaitTimeRenderer extends JPanel implements TableCellRenderer {
    private static final Logger logger = Logger.getLogger(WaitTimeRenderer.class.getName());
    private WaitEvent waitEvent = new WaitEvent("CPU", 0, 0, "CPU");
    protected Color clrHi = new Color(255, 230, 130);
    protected Color clrLo = new Color(255, 0, 0);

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

    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
        try {
            waitEvent = (WaitEvent)value;

        } catch (Exception e) {
            com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Unexpected Exception : ",e);
        }
        return this;
    }

    @Override
    public void paint(Graphics g) {
        super.paint(g);
        Shape rect = new Rectangle((int)(this.getWidth() * (waitEvent.getPercentageCallTime() / 100)), this.getHeight());
        g.setColor(Color.black);
        g.fillRect(0, 0, this.getWidth(), this.getHeight());
        BufferedImage graphImage = colourGraph(g, rect, barColours.get(waitEvent.getEventClass()));
        g.drawImage(graphImage, 0, 0, null);
        drawCurrentValue((Graphics2D)g);
    }

    protected void drawCurrentValue(Graphics2D g) {
        try {
            int fontSize = 10;
            Font dataFont = new Font("Arial", Font.PLAIN, fontSize);
            g.setColor(new Color(45, 247, 14));
            String currentLoad = Integer.toString((int)waitEvent.getPercentageCallTime());
            FontRenderContext frc = g.getFontRenderContext();
            Rectangle2D bounds = dataFont.getStringBounds(currentLoad, frc);
            LineMetrics metrics = dataFont.getLineMetrics(currentLoad, frc);
            float width = (float)bounds.getWidth(); // The width of our text
            float lineheight = metrics.getHeight(); // Total line height
            float ascent = metrics.getAscent(); // Top of text to baseline
            float x0 = (float)(getWidth() - width) / 2;
            float y0 = (float)(getHeight() - lineheight) / 2 + ascent;
            g.setFont(dataFont);
            g.drawString(currentLoad, x0, y0);
        } catch (NoSuchElementException nse) {
        }
    }

    private BufferedImage createClipImage(Shape s, Graphics2D g) {
        GraphicsConfiguration gc = g.getDeviceConfiguration();
        BufferedImage img = gc.createCompatibleImage(this.getWidth(), this.getHeight(), Transparency.TRANSLUCENT);
        Graphics2D g2 = img.createGraphics();
        g2.setComposite(AlphaComposite.Clear);
        g2.fillRect(0, 0, this.getWidth(), this.getHeight());
        g2.setComposite(AlphaComposite.Src);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(Color.WHITE);
        g2.fill(s);
        g2.dispose();

        return img;
    }

    public BufferedImage colourGraph(Graphics g, Shape shape, Color color) {
        setColourProfile(color);
        BufferedImage graphImage = createClipImage(shape, (Graphics2D)g);
        Graphics2D g2 = graphImage.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        BasicStroke stroke = new BasicStroke(2.0f);
        g2.setColor(clrHi);
        g2.setStroke(stroke);
        g2.draw(shape);
        g2.setPaint(new GradientPaint(0, 0, clrHi, 0, this.getHeight(), clrLo));
        g2.fill(shape);
        g2.dispose();
        return graphImage;
    }

    private void setColourProfile(Color color) {

        int maxChannel = 0;

        try {
            int r = color.getRed();
            maxChannel = r;
            int g = color.getGreen();
            maxChannel = (g > maxChannel) ? g : maxChannel;
            int b = color.getBlue();
            maxChannel = (b > maxChannel) ? b : maxChannel;
            if (maxChannel == r) {
                clrHi = new Color(setColorRatio(r, 255), setColorRatio(g, 230), setColorRatio(b, 230));
                clrLo = new Color(setColorRatio(r, 100), setColorRatio(g, 10), setColorRatio(b, 10));
            } else if (maxChannel == b) {
                clrHi = new Color(setColorRatio(r, 230), setColorRatio(g, 230), setColorRatio(b, 255));
                clrLo = new Color(setColorRatio(r, 10), setColorRatio(g, 10), setColorRatio(b, 100));
            } else {
                clrHi = new Color(setColorRatio(r, 230), setColorRatio(g, 255), setColorRatio(b, 230));
                clrLo = new Color(setColorRatio(r, 10), setColorRatio(g, 100), setColorRatio(b, 10));
            }

        } catch (Exception e) {
            //Syslog.debug(this,"Exception Setting color profile" + e.getMessage());
        }
    }

    private int setColorRatio(int value, int diff) {
        return maxrgb((int)(((float)diff / 255.0f) * value));
    }

    private int maxrgb(int rgb) {
        rgb = (rgb > 255) ? 255 : rgb;
        return rgb;
    }


    public WaitTimeRenderer() {
        super();
        this.setOpaque(true);
    }


}
