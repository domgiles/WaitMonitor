package com.dom.waitmonitor;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Active sessions by wait class over the last couple of minutes, stacked, against the CPU cores. Point at it to read a moment. */
final class WaitHistoryChart extends Ui.Drawn {
    private static final long[] TIME_STEPS={10_000,15_000,30_000,60_000,120_000,300_000,600_000};
    private static final long SHORTEST=60_000;
    private final DatabaseMonitor monitor;
    private final BooleanSupplier rescale;
    private double peak;
    private int pointer=-1;

    /** @param rescale true to fit the axis to what's on show; false to keep room for the highest value so far */
    WaitHistoryChart(DatabaseMonitor monitor,BooleanSupplier rescale,int height) {
        this.monitor=monitor; this.rescale=rescale;
        setPreferredSize(new Dimension(360,height)); setMinimumSize(new Dimension(160,80));
        MouseAdapter hover=new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent event) { pointer=event.getX(); repaint(); }
            @Override public void mouseExited(MouseEvent event) { pointer=-1; repaint(); }
        };
        addMouseListener(hover); addMouseMotionListener(hover);
        getAccessibleContext().setAccessibleName(monitor.name()+": active sessions by wait class");
    }

    /** A round step giving at most the number of gridlines asked for. */
    static double step(double top,int lines) {
        double raw=top/Math.max(1,lines),power=Math.pow(10,Math.floor(Math.log10(raw)));
        for(double multiple:new double[]{1,2,5}) if(multiple*power>=raw*.999999) return multiple*power;
        return 10*power;
    }
    /** Cores stay on the axis unless the load is so small beside them that it would be flattened. */
    static boolean showCores(int cores,double load) { return cores>0 && cores<=Math.max(1,load)*4; }
    static String number(double value) {
        if(Math.abs(value-Math.rint(value))<1e-9) return String.format("%,.0f",value);
        return value<.1 ? String.format("%.2f",value) : String.format("%.1f",value);
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g=Ui.smooth(graphics); Theme.Palette p=Theme.now();
        g.setFont(Ui.font(-2,Font.PLAIN)); FontMetrics metrics=g.getFontMetrics();
        List<DatabaseMonitor.Point> points=new ArrayList<>(monitor.points());
        double load=0; for(DatabaseMonitor.Point point:points) load=Math.max(load,point.total());
        peak=Math.max(peak,load); double tallest=rescale.getAsBoolean() ? load : peak;
        int cores=monitor.sample().getCpuCount(); boolean line=showCores(cores,tallest);
        double wanted=Math.max(.1,Math.max(tallest,line ? cores : 0))*1.08;
        String coreLabel=cores+(cores==1 ? " core" : " cores");
        int right=cores>0 ? metrics.stringWidth((line ? "" : "\u2191 ")+coreLabel)+8 : 4;
        int top=metrics.getAscent()/2+1,bottom=getHeight()-metrics.getHeight()-6;
        int lines=Math.max(2,Math.min(5,(bottom-top)/28));
        double step=step(wanted,lines),ceiling=Math.ceil(wanted/step-1e-9)*step;
        int left=0; for(double v=0;v<=ceiling+step/2;v+=step) left=Math.max(left,metrics.stringWidth(number(v)));
        left+=8;
        Rectangle plot=new Rectangle(left,top,getWidth()-left-right,bottom-top);
        if(plot.width<40 || plot.height<20) { g.dispose(); return; }
        for(double v=0;v<=ceiling+step/2;v+=step) {
            int y=(int)Math.round(y(v,ceiling,plot)); String label=number(v);
            g.setColor(p.line()); g.drawLine(plot.x,y,plot.x+plot.width,y);
            g.setColor(p.muted()); g.drawString(label,plot.x-8-metrics.stringWidth(label),y+metrics.getAscent()/2-1);
        }
        if(points.isEmpty()) {
            String waiting=monitor.connected() ? "Waiting for the first figures" : monitor.state()==DatabaseMonitor.State.CONNECTING ? "Connecting\u2026" : "No figures yet";
            g.setColor(p.muted()); g.drawString(waiting,plot.x+(plot.width-metrics.stringWidth(waiting))/2,plot.y+plot.height/2);
            g.dispose(); return;
        }
        long latest=points.get(points.size()-1).time(),span=Math.max(SHORTEST,latest-points.get(0).time()),earliest=latest-span;
        times(g,metrics,plot,earliest,latest,span);
        for(int start=0;start<points.size();) {
            int end=start+1; while(end<points.size() && !points.get(end).afterGap()) end++;
            bands(g,points.subList(start,end),earliest,span,ceiling,plot); start=end;
        }
        if(cores>0) {
            int y=line ? (int)Math.round(y(cores,ceiling,plot)) : plot.y;
            g.setColor(p.text());
            if(line) {
                Stroke solid=g.getStroke();
                g.setStroke(new BasicStroke(1.4f,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER,10,new float[]{5,4},0));
                g.drawLine(plot.x,y,plot.x+plot.width,y); g.setStroke(solid);
            }
            g.drawString((line ? "" : "\u2191 ")+coreLabel,plot.x+plot.width+6,y+metrics.getAscent()/2-1);
        }
        if(pointer>=plot.x && pointer<=plot.x+plot.width) readout(g,metrics,points,plot,earliest,span);
        g.dispose();
    }
    private static double y(double value,double ceiling,Rectangle plot) { return plot.y+plot.height-value/ceiling*plot.height; }
    private static double x(long time,long earliest,long span,Rectangle plot) { return plot.x+(time-earliest)/(double)span*plot.width; }

    private static void times(Graphics2D g,FontMetrics metrics,Rectangle plot,long earliest,long latest,long span) {
        long step=TIME_STEPS[TIME_STEPS.length-1];
        for(long candidate:TIME_STEPS) if(plot.width/((double)span/candidate)>=metrics.stringWidth("00:00:00")+24) { step=candidate; break; }
        SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss");
        g.setColor(Theme.now().muted());
        for(long time=(earliest/step+1)*step;time<=latest;time+=step) {
            String label=clock.format(new Date(time)); int width=metrics.stringWidth(label),x=(int)x(time,earliest,span,plot)-width/2;
            if(x>=plot.x && x+width<=plot.x+plot.width) g.drawString(label,x,plot.y+plot.height+metrics.getAscent()+5);
        }
    }
    private static void bands(Graphics2D g,List<DatabaseMonitor.Point> run,long earliest,long span,double ceiling,Rectangle plot) {
        Shape clip=g.getClip(); g.clip(new Rectangle(plot.x,plot.y,plot.width+1,plot.height));
        double[] base=new double[run.size()];
        for(int metric=0;metric<WaitClassPalette.METRICS.size();metric++) {
            boolean any=false; for(DatabaseMonitor.Point point:run) any|=point.sessions()[metric]>0;
            if(!any) continue;
            Path2D band=new Path2D.Double();
            for(int i=0;i<run.size();i++) {
                double x=x(run.get(i).time(),earliest,span,plot),y=y(base[i]+run.get(i).sessions()[metric],ceiling,plot);
                if(i==0) band.moveTo(x,y); else band.lineTo(x,y);
            }
            for(int i=run.size()-1;i>=0;i--) band.lineTo(x(run.get(i).time(),earliest,span,plot),y(base[i],ceiling,plot));
            band.closePath();
            g.setColor(Theme.wait(WaitClassPalette.METRICS.get(metric))); g.fill(band);
            g.setColor(Theme.now().card()); g.setStroke(new BasicStroke(1)); g.draw(band); // A hairline keeps neighbouring bands apart.
            for(int i=0;i<base.length;i++) base[i]+=run.get(i).sessions()[metric];
        }
        g.setClip(clip);
    }
    private void readout(Graphics2D g,FontMetrics metrics,List<DatabaseMonitor.Point> points,Rectangle plot,long earliest,long span) {
        DatabaseMonitor.Point nearest=points.get(0);
        for(DatabaseMonitor.Point point:points)
            if(Math.abs(x(point.time(),earliest,span,plot)-pointer)<Math.abs(x(nearest.time(),earliest,span,plot)-pointer)) nearest=point;
        Theme.Palette p=Theme.now(); int at=(int)x(nearest.time(),earliest,span,plot);
        g.setStroke(new BasicStroke(1)); g.setColor(p.muted()); g.drawLine(at,plot.y,at,plot.y+plot.height);
        List<String[]> rows=new ArrayList<>(); int names=0,values=0;
        rows.add(new String[]{"Active sessions",String.format("%.2f",nearest.total())});
        for(int i=WaitClassPalette.METRICS.size()-1;i>=0;i--) if(nearest.sessions()[i]>0)
            rows.add(new String[]{Theme.waitClass(WaitClassPalette.METRICS.get(i)),String.format("%.2f",nearest.sessions()[i])});
        for(String[] row:rows) { names=Math.max(names,metrics.stringWidth(row[0])); values=Math.max(values,metrics.stringWidth(row[1])); }
        String when=new SimpleDateFormat("HH:mm:ss").format(new Date(nearest.time()));
        int height=metrics.getHeight()+1,width=10+13+names+16+values+10,tall=8+height*(rows.size()+1)+6;
        int x=at+10+width>getWidth() ? Math.max(0,at-10-width) : at+10,y=Math.max(0,Math.min(plot.y+4,getHeight()-tall-1));
        g.setColor(p.card()); g.fillRoundRect(x,y,width,tall,10,10); g.setColor(p.border()); g.drawRoundRect(x,y,width-1,tall,10,10);
        int line=y+8+metrics.getAscent(); g.setColor(p.muted()); g.drawString(when,x+10,line);
        for(int i=0;i<rows.size();i++) {
            line+=height; String[] row=rows.get(i);
            if(i>0) { g.setColor(Theme.wait(row[0])); g.fillRoundRect(x+10,line-8,8,8,3,3); }
            g.setColor(p.text()); g.drawString(row[0],x+(i==0 ? 10 : 23),line); g.drawString(row[1],x+width-10-metrics.stringWidth(row[1]),line);
        }
    }
}
