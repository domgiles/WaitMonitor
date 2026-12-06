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
    private int maximumFractionDigits=1;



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

    /** Tick values are exact multiples; labels never round a different value to an integer. */
    List<Double> tickValues() {
        double maximum=chart==null ? maxValue : chart.getMaxYVal()/scaler;
        if(!Double.isFinite(maximum) || maximum<=0) maximum=1;
        int count=Math.max(1,(getHeight()-verticalBuffer)/Math.max(1,getFontMetrics(renderingFont).getHeight()+12));
        double rough=maximum/count;
        double power=Math.pow(10,Math.floor(Math.log10(rough)));
        double fraction=rough/power;
        double step=Math.max(Math.pow(10,-maximumFractionDigits),(fraction<=1?1:fraction<=2?2:fraction<=5?5:10)*power);
        List<Double> values=new ArrayList<>();
        for(int i=0;i<=count+1 && i*step<=maximum+step*1e-9;i++) values.add(java.math.BigDecimal.valueOf(step).multiply(java.math.BigDecimal.valueOf(i)).doubleValue());
        return values;
    }
    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g=(Graphics2D)graphics.create();
        try {
            g.setFont(renderingFont);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics metrics=g.getFontMetrics();
            for(double value:tickValues()) {
                int y=chart==null ? (int)Math.round((getHeight()-1)*(1-value/Math.max(1,maxValue))) : chart.axisY(value*scaler);
                String label=java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
                g.setColor(tickColor); g.drawLine(getWidth()-TICKWIDTH,y,getWidth(),y);
                g.setColor(getForeground());
                g.drawString(label,getWidth()-TICKWIDTH-TICKWIDTHBORDER-metrics.stringWidth(label),y+(metrics.getAscent()-metrics.getDescent())/2);
            }
        } finally { g.dispose(); }
    }
    @Override public Dimension getPreferredSize() {
        FontMetrics metrics=getFontMetrics(renderingFont==null?DEFAULT_FONT:renderingFont);
        int width=0;
        if(chart!=null && renderingFont!=null) for(double value:tickValues())
            width=Math.max(width,metrics.stringWidth(java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()));
        maxTextWidth=width;
        return new Dimension(width+TICKWIDTH+TICKWIDTHBORDER+horizontalSpacer,10);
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
        return (int)(chart==null?maxValue:chart.getMaxYVal()/scaler);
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
        List<Integer> result=new ArrayList<>();
        if(chart!=null) for(double value:tickValues()) result.add(chart.axisY(value*scaler));
        return java.util.Collections.unmodifiableList(result);
    }

    public void setMaximumFractionDigits(int digits) {
        if(digits<0 || digits>6) throw new IllegalArgumentException("Axis precision must be between zero and six decimal places");
        maximumFractionDigits=digits; revalidate(); repaint();
    }

    public void setScaler(double scaler) {
        if(!Double.isFinite(scaler) || scaler<=0) throw new IllegalArgumentException("Axis scaler must be finite and positive");
        this.scaler = scaler;
    }

    public double getScaler() {
        return scaler;
    }
}
