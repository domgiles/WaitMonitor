package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.WaitEvent;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.*;
import javax.swing.table.*;

/** The busiest wait events, with a bar for each one's share of the time. */
final class WaitEventsTable extends JPanel {
    enum Column {
        EVENT("Wait event",210,false), CLASS("Wait class",110,false), SHARE("Share of time",115,false),
        TIME("Time waited",96,true), WAITS("Waits",62,true);
        final String title; final int width; final boolean right;
        Column(String title,int width,boolean right) { this.title=title; this.width=width; this.right=right; }
    }
    private final List<Column> columns;
    private final int rows;
    private List<WaitEvent> events=List.of();
    final AbstractTableModel model=new AbstractTableModel() {
        @Override public int getRowCount() { return Math.min(rows,events.size()); }
        @Override public int getColumnCount() { return columns.size(); }
        @Override public String getColumnName(int column) { return columns.get(column).title; }
        @Override public Object getValueAt(int row,int column) {
            WaitEvent event=events.get(row);
            return switch(columns.get(column)) {
                case EVENT -> "CPU Time".equals(event.getEvent()) ? "CPU time" : event.getEvent();
                case CLASS -> Theme.waitClass(event.getEventClass());
                case SHARE -> event;
                case TIME -> String.format("%,d",event.getTimeWaited());
                case WAITS -> String.format("%,d",event.getTotalWaits());
            };
        }
    };
    WaitEventsTable(int rows,int rowHeight,Column... columns) {
        super(new BorderLayout()); this.rows=rows; this.columns=List.of(columns); setOpaque(false);
        JTable table=table(model,rowHeight);
        table.setFocusable(false); table.setRowSelectionAllowed(false);
        for(int i=0;i<columns.length;i++) {
            TableColumn column=table.getColumnModel().getColumn(i);
            column.setPreferredWidth(columns[i].width);
            column.setCellRenderer(columns[i]==Column.SHARE ? new ShareRenderer() : new CellRenderer(columns[i].right,columns[i]==Column.CLASS));
            column.setHeaderRenderer(new HeaderRenderer(columns[i].right));
        }
        table.getTableHeader().setToolTipText("Time waited is in hundredths of a second, for each second since the last refresh");
        add(table.getTableHeader(),BorderLayout.NORTH); add(table,BorderLayout.CENTER);
        // The height is fixed, so the layout holds still as events come and go.
        setPreferredSize(new Dimension(320,table.getTableHeader().getPreferredSize().height+rows*rowHeight));
    }
    void show(List<WaitEvent> events) { this.events=events; model.fireTableDataChanged(); }

    /** A table in the house style: hairlines between rows and nothing between columns. */
    static JTable table(TableModel model,int rowHeight) {
        JTable table=new JTable(model) {
            @Override public void updateUI() { super.updateUI(); setShowGrid(false); setIntercellSpacing(new Dimension(0,0)); setFont(Ui.font(-1,Font.PLAIN)); }
            @Override public Color getBackground() { return Theme.now().card(); }
            @Override public Color getForeground() { return Theme.now().text(); }
            @Override public Color getSelectionBackground() { return Theme.now().selection(); }
            @Override public Color getSelectionForeground() { return Theme.now().text(); }
        };
        table.setRowHeight(rowHeight); table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false); table.getTableHeader().setResizingAllowed(false);
        return table;
    }
    static void hairline(Graphics g,JComponent cell) { g.setColor(Theme.now().line()); g.fillRect(0,cell.getHeight()-1,cell.getWidth(),1); }

    static final class HeaderRenderer extends JLabel implements TableCellRenderer {
        HeaderRenderer(boolean right) { setHorizontalAlignment(right ? RIGHT : LEFT); setBorder(Ui.pad(5,8,7,8)); }
        @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column) {
            setText(String.valueOf(value)); setFont(Ui.font(-1,Font.PLAIN)); setForeground(Theme.now().muted()); return this;
        }
        @Override protected void paintComponent(Graphics g) {
            g.setColor(Theme.now().card()); g.fillRect(0,0,getWidth(),getHeight()); super.paintComponent(g);
            g.setColor(Theme.now().border()); g.fillRect(0,getHeight()-1,getWidth(),1);
        }
    }
    static class CellRenderer extends DefaultTableCellRenderer {
        private final boolean quiet;
        CellRenderer(boolean right,boolean quiet) { this.quiet=quiet; putClientProperty("html.disable",Boolean.TRUE); setHorizontalAlignment(right ? RIGHT : LEFT); }
        @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column) {
            super.getTableCellRendererComponent(table,value,selected,false,row,column);
            setBorder(Ui.pad(0,8,0,8)); setForeground(quiet ? Theme.now().muted() : Theme.now().text());
            setToolTipText(column==0 ? String.valueOf(value) : null); return this;
        }
        @Override protected void paintComponent(Graphics g) { super.paintComponent(g); hairline(g,this); }
    }
    static final class ShareRenderer extends Ui.Drawn implements TableCellRenderer {
        private WaitEvent event;
        @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column) {
            event=(WaitEvent)value; getAccessibleContext().setAccessibleName(Math.round(event.getPercentageCallTime())+"%"); return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=Ui.smooth(graphics); Theme.Palette p=Theme.now();
            g.setColor(p.card()); g.fillRect(0,0,getWidth(),getHeight());
            g.setFont(Ui.font(-1,Font.PLAIN)); FontMetrics metrics=g.getFontMetrics();
            String text=Math.round(event.getPercentageCallTime())+"%"; int room=metrics.stringWidth("100%")+8,width=getWidth()-16-room,y=getHeight()/2-4;
            if(width>12) {
                g.setColor(p.track()); g.fill(new RoundRectangle2D.Float(8,y,width,8,4,4));
                double share=Math.max(0,Math.min(100,event.getPercentageCallTime()))/100;
                g.setColor(Theme.wait(event.getEventClass()));
                if(share>0) g.fill(new RoundRectangle2D.Double(8,y,Math.max(3,width*share),8,4,4));
            }
            g.setColor(p.text()); g.drawString(text,getWidth()-8-metrics.stringWidth(text),(getHeight()-metrics.getHeight())/2+metrics.getAscent());
            g.dispose(); hairline(graphics,this);
        }
    }
}
