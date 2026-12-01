package com.dom.util.graphs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.geom.Rectangle2D;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JPanel;


public class YAxis extends JPanel {

    private static final Logger logger = Logger.getLogger(YAxis.class.getName());
    private static final Font DEFAULT_FONT = new Font("Arial", Font.PLAIN, 11);
    private static final int TICKWIDTH = 4;
    private static final int TICKWIDTHBORDER = 3;
    private static final double TICKBUFFER = 25d;
    private static final int YOFFSET = 0;
    private double maxValue = 1;
    private double oldMaxValue = 0;
    private Color tickColor = this.getForeground();
    private int maxTextWidth = 0;
    private boolean dynamicWidth = false;
    private boolean drawingSouthVerticalBuffer = false; // Used when drawing xAxis or xAxis Label
    private Font renderingFont = DEFAULT_FONT;
    protected int horizontalSpacer = 0;
    protected int verticalBuffer = 0;
    protected double scaler = 1.0d;



    protected Chart chart = null;
    protected List<Integer> tickLocations = null;

    public YAxis(Chart chart) {
        this.chart = chart;
        setFont(DEFAULT_FONT);
    }

    @Override
    public void setFont(Font font) {
        super.setFont(font);
    }

    @Override
    public void paint(Graphics g) {
        Graphics2D g2 = (Graphics2D)g;
//        g.setFont(DEFAULT_FONT);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        tickLocations = new ArrayList<Integer>();

        super.paint(g);
        if (chart != null) {
            //maxValue = (Math.max(maxValue, chart.getMaxYVal()))/scaler;
            maxValue = (chart.getMaxYVal()/scaler == 0) ? 1 : chart.getMaxYVal()/scaler;

            if (maxValue != oldMaxValue) {
                setPreferredSize(new Dimension(getYAxisDecorationsWidth() + horizontalSpacer, 10));
            }
        }

        try {
            g.setFont(renderingFont);
            double height = (drawingSouthVerticalBuffer) ? (getHeight() - verticalBuffer) : (getHeight() - (verticalBuffer * 2)); // We only have a southern buffer
            double width = getWidth();


            FontRenderContext frc = ((Graphics2D)g).getFontRenderContext();

            LineMetrics metrics = getFont().getLineMetrics("10", frc);

            double ascent = metrics.getAscent(); // Top of text to baseline

            height = height - ascent;


            double maxPossTicks = Math.ceil((double)height / (ascent + TICKBUFFER));

            maxPossTicks = (maxPossTicks >= maxValue) ? maxValue : maxPossTicks;
            double numberOfTicks = maxPossTicks;
            double tickHeight = (height / (numberOfTicks));

            double drawValueStep = (double)maxValue / (double)numberOfTicks;
            double drawValue = 0;

            Rectangle2D bounds = null;
            int textWidth = 0;

            g.setColor(tickColor);
            double tickLoc = (height - 1) + ascent;

            g.drawLine((int)width - TICKWIDTH, (int)tickLoc, (int)width, (int)tickLoc);


            maxTextWidth = 0;
            for (int i = 0; i <= numberOfTicks; i++) {
                double drawAt = Math.ceil(tickLoc - tickHeight);
                if (i <= (numberOfTicks - 1))
                    g.drawLine((int)width - TICKWIDTH, (int)drawAt - YOFFSET, (int)width, (int)drawAt - YOFFSET);
                tickLocations.add((int)drawAt);
                String text = Long.toString(Math.round(drawValue));
                bounds = getFont().getStringBounds(text, frc);
                textWidth = (int)bounds.getWidth(); // The width of our text
                maxTextWidth = Math.max(maxTextWidth, textWidth);
                g.setColor(getForeground());

                g.drawString(text, (int)width - (TICKWIDTH + (int)textWidth + TICKWIDTHBORDER), (int)((drawAt + (tickHeight + ((int)ascent) / 2)) - YOFFSET));
                tickLoc -= tickHeight;
                drawValue = drawValue + drawValueStep;
            }

        } catch (Exception e) {
            logger.log(Level.SEVERE, "Unexpected Exception", e);
        }
    }

    public int getNorthernBuffer() {
        FontMetrics fm = this.getFontMetrics(renderingFont);
        return (fm.getAscent() - 1);
    }


    public void setTickColor(Color tc) {
        tickColor = tc;
    }

    public void setMaxValue(int maxValue) {
        this.maxValue = maxValue;
    }

    public void setMaxValue(double maxValue) {
        this.maxValue = maxValue;
    }


    public int getMaxValue() {
        return (int)maxValue;
    }

    public void setDynamicWidth(boolean dynamicWidth) {
        this.dynamicWidth = dynamicWidth;
    }

    public boolean isDynamicWidth() {
        return dynamicWidth;
    }

    public void setYAxisWidth(int hborder) {
        if (hborder > (maxTextWidth + TICKWIDTH + TICKWIDTHBORDER)) {
            horizontalSpacer = hborder - (maxTextWidth + TICKWIDTH + TICKWIDTHBORDER);
        } else {
            horizontalSpacer = 0;
        }
    }

    public int getYAxisDecorationsWidth() { // Size of text and ticks
        return maxTextWidth + TICKWIDTH + TICKWIDTHBORDER;
    }

    public int getYAxisHorizontalSpacer() {
        return horizontalSpacer;
    }

    public void setVerticalBuffer(int vborder) {
        this.drawingSouthVerticalBuffer = false;
        this.verticalBuffer = vborder;
    }

    public void setSouthernVerticalBuffer(int vborder) {
        this.drawingSouthVerticalBuffer = true;
        this.verticalBuffer = vborder;
    }

    public int getVerticalBuffer() {
        return verticalBuffer;
    }


        public List<Integer> getTickLocations() {
            return tickLocations;
        }

    public void setScaler(double scaler) {
        this.scaler = scaler;
    }

    public double getScaler() {
        return scaler;
    }
}
