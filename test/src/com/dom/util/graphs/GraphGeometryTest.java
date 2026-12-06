package com.dom.util.graphs;

import org.junit.jupiter.api.Test;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import static org.junit.jupiter.api.Assertions.*;

class GraphGeometryTest {
    private static void layout(Container container) {
        container.doLayout();
        for(Component child:container.getComponents()) if(child instanceof Container nested) layout(nested);
    }
    private static <T> T find(Container parent,Class<T> type) {
        for(Component child:parent.getComponents()) {
            if(type.isInstance(child)) return type.cast(child);
            if(child instanceof Container nested) { T value=find(nested,type); if(value!=null) return value; }
        }
        return null;
    }
    @Test void tinyScalesNeverGenerateMoreThanOneDecimalPlaceByDefault() {
        YAxis axis=new YAxis(null); axis.setSize(50,180);
        for(double maximum:new double[]{0.001,0.005,0.05,0.3,4.3,6.3}) {
            axis.setMaxValue(maximum);
            for(double value:axis.tickValues())
                assertTrue(java.math.BigDecimal.valueOf(value).stripTrailingZeros().scale()<=1);
        }
    }
    @Test void coreMarkerAndAxisUseIdenticalCoordinatesAfterResizeAndScaleChanges() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            Chart chart=new Chart(Chart.ChartType.AREACHART,120,1,new Color[]{Color.GREEN},new String[]{"CPU"},com.dom.util.Constants.LookAndFeel.BLACK);
            chart.setYAxisVisible(true);
            BaseChart plot=find(chart,BaseChart.class); YAxis axis=find(chart,YAxis.class);
            for(int height:new int[]{120,167,260}) for(double maximum:new double[]{400,630,1000}) {
                chart.setSize(650,height); layout(chart);
                plot.setMaxYVal(maximum); axis.setScaler(100);
                int marker=(int)Math.round(plot.valueToY(400));
                int markerInAxis=SwingUtilities.convertPoint(plot,0,marker,axis).y;
                assertEquals(markerInAxis,chart.axisY(400));
                for(double tick:axis.tickValues()) {
                    int expected=(int)Math.round(plot.valueToY(tick*100));
                    assertTrue(chart.gridTickLocations().contains(expected));
                    assertTrue(tick>=0 && tick<=maximum/100);
                }
            }
        });
    }
    @Test void transformMapsZeroMaximumAndMidpointExactly() {
        BaseChart chart=new AreaChart(); chart.setSize(400,101); chart.setMaxYVal(800d);
        assertEquals(100,chart.valueToY(0)); assertEquals(50,chart.valueToY(400)); assertEquals(0,chart.valueToY(800));
        chart.setMaxYVal(0d); assertTrue(Double.isFinite(chart.valueToY(0)));
    }
    @Test void lineChartPaintsWithoutNativePeerAndAtSmallSizes() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            Chart chart=new Chart(Chart.ChartType.LINECHART,2,1,new Color[]{Color.GREEN},new String[]{"CPU"},com.dom.util.Constants.LookAndFeel.BLACK);
            chart.setSize(300,100); layout(chart);
            BufferedImage image=new BufferedImage(300,100,BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics=image.createGraphics();
            try { assertDoesNotThrow(()->chart.paint(graphics)); }
            finally { graphics.dispose(); }
        });
    }
}
