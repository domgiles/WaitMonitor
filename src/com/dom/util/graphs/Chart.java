package com.dom.util.graphs;


import com.dom.util.Constants;
import com.dom.util.Constants.LookAndFeel;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;


public class Chart extends JPanel {


    private BaseChart baseChart = new AreaChart();
    private BorderLayout borderLayout1 = new BorderLayout();
    private BorderLayout borderLayout2 = new BorderLayout();
    private BorderLayout borderLayout3 = new BorderLayout();
    private BorderLayout northBufferLayout = new BorderLayout();
    private BorderLayout southBufferLayout = new BorderLayout();
    private ChartType chartType = Chart.ChartType.AREACHART;
    private Color backGroundColor = Color.white;
    private Color gridColor = Color.gray;
    private Color TitleFontColor = Color.black;
    private Color xAxisFontColor = Color.darkGray;
    private Color yAxisFontColor = Color.black;
    private Font titleFont = new Font("Arial", Font.BOLD, 13);
    private Font xAxisFont = new Font("Arial", Font.PLAIN, 10);
    private Font yAxisFont = new Font("Arial", Font.PLAIN, 11);
    private int eastBuffer = 0;
    private int northBuffer = 0;
    private int southBuffer = 0;
    private long refreshRate = 1000;
    private JLabel eastInset = new JLabel();
    private JLabel northInset = new JLabel();
    private JLabel southInset = new JLabel();
    private JLabel westInset = new JLabel();
    private JPanel chartPanel = new JPanel();
    private JPanel drawingArea = new JPanel();
    private JPanel northChartBuffer = new JPanel();
    private JPanel southChartBuffer = new JPanel();
    private LookAndFeel lookAndFeel = Constants.LookAndFeel.WHITE;
    private static final Logger logger = Logger.getLogger(Chart.class.getName());
    private String titleLabel = "";
    private String xAxisLabel = "";
    private String yAxisLabel = "";
    //private VTextIcon vTextIcon = new VTextIcon(westInset,"YAxis");
    private XAxisTimePanel xAxisTimePanel = null;
    private YAxis yAxis = new YAxis(this);
    protected boolean drawing50percentile = true;
    protected boolean drawingAdditionalValueLines = true;
    protected boolean drawingChartValues = false;
    protected boolean drawingCurrentValue = true;
    protected boolean drawingDataString = false;
    protected boolean drawingFloatingLegend = false;
    protected boolean drawingGrid = true;
    protected boolean drawingXAxisTime = false;
    protected boolean drawingYAxisLabel = false;
    protected boolean drawingYAxisTicks = false;
    protected boolean dynamicallyReset = false;
    protected boolean maxSetManually = false;
    protected Color[] chartForegroundColors = Chart.getColorArray(8);
    protected String[] dataLabels = Chart.getLabelArray(8);


    public enum ChartType {
        LINECHART,
        AREACHART;
    }

    public enum ChartLocation {
        TOP_LEFT, BOTTOM_LEFT, TOP_RIGHT, BOTTOM_RIGHT
    }

    public Chart() {
        super();
        this.chartType = chartType;
        init();
        baseChart.init(120, 1, new Color[]{Color.red});
    }

    public Chart(ChartType chartType, int xAxisItemCount) {
        super();
        this.chartType = chartType;
        init();
        baseChart.init(xAxisItemCount, 1, new Color[]{Color.red});
    }

    public Chart(ChartType chartType, int xAxisItemCount, int dataSetCount) {
        super();
        this.chartType = chartType;
        init();
        baseChart.init(xAxisItemCount, dataSetCount, Arrays.copyOfRange(chartForegroundColors, 0, dataSetCount), Arrays.copyOfRange(dataLabels, 0, dataSetCount));
    }

    public Chart(ChartType chartType, int xAxisItemCount, Color[] chartColors) {
        super();
        this.chartType = chartType;
        init();
        baseChart.init(xAxisItemCount, 1, chartColors);
    }

    public Chart(ChartType chartType, int xAxisItemCount, int dataSetCount, Color[] chartColors, String[] dataLabels) {
        super();
        this.chartType = chartType;
        init();
        baseChart.init(xAxisItemCount, dataSetCount, chartColors, dataLabels);
    }

    public Chart(ChartType chartType, int xAxisItemCount, int dataSetCount, Color[] chartColors, String[] dataLabels, LookAndFeel lf) {
        super();
        this.chartType = chartType;
        this.lookAndFeel = lf;
        init();
        baseChart.init(xAxisItemCount, dataSetCount, chartColors, dataLabels);
    }

    public void init() {
        switch (chartType) {
            case LINECHART:
                baseChart = new LineChart();
                break;
            case AREACHART:
                baseChart = new AreaChart();
                break;
            default:
        }
        setLookandFeel(lookAndFeel);
        westInset.setFont(yAxisFont);
        southInset.setFont(xAxisFont);
        northInset.setFont(titleFont);
        yAxis.setTickColor(getGridColor());
        try {
            jbInit();
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Error initialising chart components", e);
        }
    }

    public void putData(Integer[] dataArray) throws Exception {
        Long[] newArray = new Long[dataArray.length];

        for (int i = 0; i < dataArray.length; i++) {
            if (dataArray[i] != null)
                newArray[i] = Long.valueOf(dataArray[i]);
            else
                newArray[i] = 0L;
        }
        putData(newArray);
    }


    public void putData(Long[] data) throws Exception {
        baseChart.putData(data);
        yAxis.revalidate();
        yAxis.repaint();
        if (isDrawingXAxisTime() && xAxisTimePanel != null)
            xAxisTimePanel.tick();
    }

    public void addNewSeries(String label) {
        baseChart.addNewSeries(label);
    }

    int axisY(double value) {
        return javax.swing.SwingUtilities.convertPoint(baseChart,0,(int)Math.round(baseChart.valueToY(value)),yAxis).y;
    }
    java.util.List<Integer> gridTickLocations() {
        java.util.List<Integer> result=new java.util.ArrayList<>();
        if(yAxis!=null) for(double value:yAxis.tickValues()) result.add((int)Math.round(baseChart.valueToY(value*yAxis.getScaler())));
        return result;
    }

    public void paintChart() {
        yAxis.repaint();
        baseChart.repaint();
    }

    public void jbInit() {
        this.setLayout(borderLayout1);
        chartPanel.setLayout(borderLayout2);
        drawingArea.setLayout(borderLayout3);
        //southChartBuffer.setPreferredSize(new Dimension(10,5));
        northChartBuffer.setLayout(northBufferLayout);
        southChartBuffer.setLayout(southBufferLayout);
        //northChartBuffer.setPreferredSize(new Dimension(10,5));
        eastInset.setOpaque(true);
        westInset.setOpaque(true);
        northInset.setHorizontalAlignment(SwingConstants.CENTER);
        southInset.setHorizontalAlignment(SwingConstants.CENTER);
        drawingArea.add(northChartBuffer, BorderLayout.NORTH);
        drawingArea.add(southChartBuffer, BorderLayout.SOUTH);
        drawingArea.add(baseChart, BorderLayout.CENTER);
        //chartPanel.add(yAxis, BorderLayout.WEST);
        chartPanel.add(drawingArea, BorderLayout.CENTER);
        this.add(northInset, BorderLayout.NORTH);
        //this.add(southInset, BorderLayout.SOUTH);
        this.add(eastInset, BorderLayout.EAST);
        this.add(westInset, BorderLayout.WEST);
        this.add(chartPanel, BorderLayout.CENTER);
    }


    public void setYAxisVisible(boolean visible) {
        if (!visible) {
            chartPanel.remove(yAxis);
            yAxis = null;
            revalidate();
        } else {
            if (yAxis == null)
                yAxis = new YAxis(this);
            setNorthBuffer(yAxis.getNorthernBuffer());
            logger.finest("YAxis Northern = " + yAxis.getNorthernBuffer());
            chartPanel.add(yAxis, BorderLayout.WEST);
            FontMetrics metrics = this.getFontMetrics(xAxisFont);
            double fontHeight = metrics.getAscent() + metrics.getDescent() + (metrics.getAscent() + metrics.getDescent() / 2);
            setSouthBuffer((int) fontHeight / 4);
            yAxis.setSouthernVerticalBuffer((int) fontHeight / 4);
            revalidate();
        }
    }

    public boolean isDrawingYAxisLabel() {
        return drawingYAxisLabel;
    }


    public void setDrawingYAxisLabel(boolean drawingYAxisLabel) {
        this.drawingYAxisLabel = drawingYAxisLabel;
        if (!drawingYAxisLabel) {
            //westInset.setIcon(new VTextIcon(westInset,""));
            westInset.setText("");
            westInset.setUI(new VerticalLabelUI(true));
            westInset.setHorizontalAlignment(JLabel.CENTER);
            revalidate();
        } else {
            westInset.setFont(yAxis.getFont());
            //westInset.setIcon(new VTextIcon(westInset,yAxisLabel));
            westInset.setText(yAxisLabel);
            westInset.setUI(new VerticalLabelUI(true));
            westInset.setHorizontalAlignment(JLabel.CENTER);
            revalidate();
        }
    }

    public void setMaxYValue(Double maxVal) {
        baseChart.setMaxYValue(maxVal);
        baseChart.setMaxSetManually(true);
    }


    public void setMinYValue(Double maxVal) {
        baseChart.setMinYVal(maxVal);
    }

    public Double getMaxYVal() {
        return baseChart.getMaxYVal();
    }

    public void setDynamicallyReset(boolean dynamicallyReset) {
        baseChart.setDynamicallyReset(dynamicallyReset);
    }

    public void setChartStrokeThickness(float st) {
        baseChart.setChartStrokeThickness(st);
    }

    public boolean isDynamicallyReset() {
        return baseChart.isDynamicallyReset();
    }

    public void setDrawingGrid(boolean drawingGrid) {
        baseChart.setDrawGrid(drawingGrid);
    }

    public boolean isDrawingGrid() {
        return baseChart.isDrawGrid();
    }

    public void setDrawingCurrentValue(boolean drawingCurrentValue) {
        baseChart.setDrawingCurrentValue(drawingCurrentValue);
    }

    public boolean isDrawingCurrentValue() {
        return baseChart.isDrawingCurrentValue();
    }

    public void setDrawing50percentile(boolean drawing50percentile) {
        baseChart.setDraw50percentile(drawing50percentile);
    }

    public boolean isDrawing50percentile() {
        return baseChart.isDraw50percentile();
    }

    public void setDrawingAdditionalValueLines(boolean drawingAdditionalValueLines) {
        baseChart.setIsdrawingAdditionalValueLines(drawingAdditionalValueLines);
    }

    public boolean isDrawingAdditionalValueLines() {
        return baseChart.isdrawingAdditionalValueLines;
    }

    public void setDrawingFloatingLegend(boolean drawingFloatingLegend) {
        baseChart.setDrawingFloatingLegend(drawingFloatingLegend);
    }

    public boolean isDrawingFloatingLegend() {
        return baseChart.isDrawingFloatingLegend();
    }

    public void setDrawOnlyNonZeroLegendValues(boolean drawOnlyNonZeroLegendValues) {
        baseChart.setDrawOnlyNonZeroLegendValues(drawOnlyNonZeroLegendValues);
    }

    public boolean isDrawOnlyNonZeroLegendValues() {
        return baseChart.isDrawOnlyNonZeroLegendValues();
    }

    public void setYAxisLabel(String yAxisLabel) {
        this.yAxisLabel = yAxisLabel;
        westInset.setText(yAxisLabel);
        westInset.setUI(new VerticalLabelUI(true));
        westInset.setHorizontalAlignment(JLabel.CENTER);
        revalidate();
    }

    public String getYAxisLabel() {
        return yAxisLabel;
    }

    public void setXAxisLabel(String XAxisLabel) {
        this.xAxisLabel = XAxisLabel;
        southInset.setFont(new Font("Arial", Font.PLAIN, 10));
        southInset.setText(xAxisLabel);
        revalidate();
    }

    public String getXAxisLabel() {
        return xAxisLabel;
    }

    public void setTitleLabel(String titleLabel) {
        this.titleLabel = titleLabel;
        northInset.setText(titleLabel);
        revalidate();
    }

    public String getTitleLabel() {
        return titleLabel;
    }

    public void setNorthBuffer(int northBuffer) {
        this.northBuffer = northBuffer;
        northChartBuffer.setPreferredSize(new Dimension(200, northBuffer));
    }

    public int getNorthBuffer() {
        return northBuffer;
    }

    public void setSouthBuffer(int southBuffer) {

        this.southBuffer = southBuffer;
        southChartBuffer.setPreferredSize(new Dimension(200, southBuffer));
    }

    public int getSouthBuffer() {
        return southBuffer;
    }

    public void setEastBuffer(int eastBuffer) {
        this.eastBuffer = eastBuffer;
        eastInset.setPreferredSize(new Dimension(eastBuffer, 10));
    }

    public int getEastBuffer() {
        return eastBuffer;
    }

    public void setYAxisWidth(int westBuffer) {
        yAxis.setYAxisWidth(westBuffer);
        revalidate();
    }

    public int getYAxisTextAndTicksWidth() {
        return yAxis.getYAxisDecorationsWidth();
    }

    public int getYAxisWidth() {
        return yAxis.getYAxisDecorationsWidth() + yAxis.getYAxisHorizontalSpacer();
//        return westBuffer;
    }

    public void setChartType(Chart.ChartType chartType) {
        this.chartType = chartType;
    }

    public Chart.ChartType getChartType() {
        return chartType;
    }

    public void setYAxisFont(Font yAxisFont) {
        this.yAxisFont = yAxisFont;
    }

    public Font getYAxisFont() {
        return yAxisFont;
    }

    public void setXAxisFont(Font xAxisFont) {
        this.xAxisFont = xAxisFont;
    }

    public Font getXAxisFont() {
        return xAxisFont;
    }

    public void setTitleFont(Font titleFont) {
        this.titleFont = titleFont;
    }

    public Font getTitleFont() {
        return titleFont;
    }

    public void setYAxisFontColor(Color yAxisFontColor) {
        this.yAxisFontColor = yAxisFontColor;
        westInset.setForeground(yAxisFontColor);
        repaint();
    }

    public void setChartForegroundColors(Color[] chartForegroundColors) {
        this.chartForegroundColors = chartForegroundColors;
    }

    public Color[] getChartForegroundColors() {
        return chartForegroundColors;
    }


    public Color getYAxisFontColor() {
        return yAxisFontColor;
    }

    public void setXAxisFontColor(Color xAxisFontColor) {
        this.xAxisFontColor = xAxisFontColor;
        southInset.setForeground(xAxisFontColor);
        repaint();
    }

    public Color getXAxisFontColor() {
        return xAxisFontColor;
    }

    public void setDisplayMessage(String message) {
        baseChart.setDataString(message);
        repaint();
    }

    public void setInsetTitle(String label, ChartLocation location) {
        ChartLocation location1 = location;
        baseChart.setInsetTitle(label, new Font("Arial", Font.PLAIN, 12), location);
    }

    public void setDisplayMessageFont(Font f) {
        baseChart.setDisplayMessageFont(f);

    }

    public void setDrawingDisplayMessage(boolean b) {
        baseChart.setDrawingDataString(b);
    }

    public void setTitleFontColor(Color TitleFontColor) {
        this.TitleFontColor = TitleFontColor;
        northInset.setForeground(TitleFontColor);
        repaint();
    }

    public Color getTitleFontColor() {
        return TitleFontColor;
    }

    public void setBackGroundColor(Color backGroundColor) {
        this.backGroundColor = backGroundColor;
    }

    public Color getBackGroundColor() {
        return backGroundColor;
    }

    public void setGridColor(Color gridColor) {
        this.gridColor = gridColor;
    }

    public Color getGridColor() {
        return gridColor;
    }

    public void setDrawingYAxisTicks(boolean drawingYAxisTicks) {
        this.drawingYAxisTicks = drawingYAxisTicks;
    }

//    public void setDrawingYAxisTicks(List<Integer> ticks) {
//        this.drawingYAxisTicks = true;
//        baseChart.setTickMarkers(ticks);
//    }

    public boolean isDrawingYAxisTicks() {
        return drawingYAxisTicks;
    }

    public YAxis getYAxis() {
        return yAxis;
    }

    public static Color[] getColorArray(int size) {
        return Arrays.copyOf(BaseChart.COLOR_MAP, size);

    }

    public static String[] getLabelArray(int size) {
        return Arrays.copyOf(BaseChart.LABEL_MAP, size);

    }

    public void setAdditionalValueLines(Map<String, Integer> additionalValueLines) {
        baseChart.setAdditionalValueLines(additionalValueLines);
    }

    public void setYAxisLabelFont(Font font) {
        westInset.setFont(font);
    }

    public void setYAxisLabelFontColor(Color color) {
        westInset.setForeground(color);
    }

    public void setLegendValueScaler(Double legendValueScaler) {
        baseChart.setLegendValueScaler(legendValueScaler);
    }

    public Double getLegendValueScaler() {
        return baseChart.getLegendValueScaler();
    }

    public void setRefreshRate(long rr) {
        refreshRate = rr;
        xAxisTimePanel.setRefreshRate(refreshRate);
    }

    public long getRefreshRate() {
        return refreshRate;
    }

    public void setDrawingXAxisTime(boolean newDrawingXAxisTime) {

        FontMetrics metrics = this.getFontMetrics(xAxisFont);
        double fontHeight = metrics.getAscent() + metrics.getDescent() + (metrics.getAscent() + metrics.getDescent() / 2);
        if (newDrawingXAxisTime) {
            if (!this.drawingXAxisTime) {
                this.drawingXAxisTime = true;
                logger.finest("Trying to add XSeries Panel");
                xAxisTimePanel = new XAxisTimePanel(true);
                xAxisTimePanel.setFont(xAxisFont);
                xAxisTimePanel.setOpaque(true);
                setLookandFeel(lookAndFeel);
                setSouthBuffer((int) fontHeight);
                yAxis.setSouthernVerticalBuffer((int) fontHeight);
                southChartBuffer.add(xAxisTimePanel, BorderLayout.CENTER);
                baseChart.revalidate();
            }
        } else {
            this.drawingXAxisTime = false;
            xAxisTimePanel = null;
            setSouthBuffer(0);
            yAxis.setSouthernVerticalBuffer(0);
            baseChart.revalidate();
        }
    }

    public boolean isDrawingXAxisTime() {
        return drawingXAxisTime;
    }

    public XAxisTimePanel getXAxisTimePanel() {
        return xAxisTimePanel;
    }

    public void setLookandFeel(LookAndFeel lookAndFeel) {
        this.lookAndFeel = lookAndFeel;
        baseChart.setLookandFeel(lookAndFeel);
        switch (lookAndFeel) {
            case BLACK: {
                northChartBuffer.setBackground(Color.black);
                southChartBuffer.setBackground(Color.black);
                westInset.setBackground(Color.black);
                eastInset.setBackground(Color.black);
                chartPanel.setBackground(Color.black);
                chartPanel.setForeground(new Color(45, 247, 14));
                yAxis.setForeground(new Color(4, 203, 0));
                yAxis.setBackground(Color.black);
                yAxis.setFont(new Font("Arial", Font.BOLD, 11));
                setYAxisLabelFontColor(new Color(4, 203, 0));
                setYAxisLabelFont(new Font("Arial", Font.BOLD, 11));
                setGridColor(Color.lightGray);
                if (isDrawingXAxisTime()) {
                    xAxisTimePanel.setTextColor(new Color(4, 203, 0));
                    xAxisTimePanel.setFont(new Font("Arial", 1, 11));
                    xAxisTimePanel.setBackground(Color.black);
                }
            }
            break;
            case WHITE: {
                northChartBuffer.setBackground(Color.white);
                southChartBuffer.setBackground(Color.white);
                westInset.setBackground(Color.white);
                eastInset.setBackground(Color.white);
                chartPanel.setBackground(Color.white);
                chartPanel.setForeground(Color.darkGray);
                yAxis.setForeground(Color.darkGray);
                yAxis.setBackground(Color.white);
                yAxis.setFont(new Font("Arial", Font.PLAIN, 11));
                setYAxisLabelFontColor(Color.darkGray);
                setYAxisLabelFont(new Font("Arial", Font.PLAIN, 11));
                setGridColor(Color.darkGray);
                if (isDrawingXAxisTime()) {
                    xAxisTimePanel.setTextColor(Color.darkGray);
                    xAxisTimePanel.setFont(new Font("Arial", 1, 11));
                    xAxisTimePanel.setBackground(Color.white);
                }
            }
        }
    }


}
