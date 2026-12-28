package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import org.junit.jupiter.api.*;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Builds and paints the real views, which need no display. */
class DatabaseViewsTest {
    @AfterEach void white() throws Exception { SwingUtilities.invokeAndWait(()->Theme.apply(Theme.Appearance.WHITE,false)); }

    private static DatabaseMonitor monitor(boolean online) {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(List.of(new SampleCalculator.Counter("read","User I/O",0,0)),0,0,0,8);
        SampleSnapshot sample=calculator.sample(List.of(new SampleCalculator.Counter("read","User I/O",20,300)),100,1_000_000_000L,60_000,8);
        MonitoredDatabase database=new MonitoredDatabase(); database.setDisplayName("<html><b>Test"); database.setConnectString("//host/service");
        return new DatabaseMonitor(database,new MonitorSource(database,new AnalysisThread() {
            @Override public boolean isConnected() { return online; }
            @Override public boolean isInError() { return !online; }
            @Override public String getErrorMessage() { return "No listener"; }
            @Override public SampleSnapshot getSnapshot() { return sample; }
        }),null);
    }
    private static void layout(Container container) { container.doLayout(); for(Component child:container.getComponents()) if(child instanceof Container inner) layout(inner); }
    private static BufferedImage paint(JComponent view,int width,int height) {
        view.setSize(width,height); layout(view);
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB); Graphics g=image.createGraphics(); view.paint(g); g.dispose(); return image;
    }
    private static boolean contains(BufferedImage image,Color colour) {
        for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++) if(image.getRGB(x,y)==colour.getRGB()) return true;
        return false;
    }
    @Test void everyViewPaintsInBothLooksWithAndWithoutFigures() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            for(Theme.Appearance look:List.of(Theme.Appearance.WHITE,Theme.Appearance.BLACK)) for(boolean online:new boolean[]{true,false}) {
                Theme.apply(look,false); DatabaseMonitor monitor=monitor(online); monitor.refresh(1000);
                assertEquals(online,contains(paint(new DatabasePage(monitor,()->true,()->{},()->{},()->{}),1000,760),Theme.wait("User I/O")));
                for(boolean slim:new boolean[]{true,false}) assertEquals(online,contains(paint(new DatabaseStrip(monitor,()->true,slim,()->{}),900,280),Theme.wait("User I/O")));
            }
        });
    }
    @Test void aDatabaseThatWontConnectTakesLessRoomThanOneWithAChart() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DatabaseMonitor online=monitor(true),offline=monitor(false); online.refresh(1000); offline.refresh(1000);
            for(boolean slim:new boolean[]{true,false})
                assertTrue(new DatabaseStrip(offline,()->true,slim,()->{}).getPreferredSize().height<new DatabaseStrip(online,()->true,slim,()->{}).getPreferredSize().height/2);
        });
    }
    @Test void theLegendWrapsRatherThanLosingAClass() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            Ui.Legend legend=new Ui.Legend(false); legend.show(Theme.now().waits().keySet());
            int total=Theme.now().waits().size(); assertEquals(1,legend.lines(5000).size());
            List<List<String>> lines=legend.lines(420); assertTrue(lines.size()>1); assertEquals(total,lines.stream().mapToInt(List::size).sum());
        });
    }
}
