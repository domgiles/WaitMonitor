package com.dom.waitmonitor;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import javax.swing.table.*;

/** Recent active sessions for one database, busiest first. */
final class SessionView extends Ui.Card {
    private final SessionWorker worker;
    private final Ui.Text status=Ui.muted("",-1);
    private final Ui.Legend legend=new Ui.Legend(true);
    private final AtomicBoolean pending=new AtomicBoolean();
    private List<SessionActivity> rows=List.of();
    private SessionDetailsDialog details;
    private final Ui.Button again;

    SessionView(SessionWorker worker,Runnable retry) {
        super(new BorderLayout(0,12)); this.worker=worker; again=new Ui.Button("Try again",null,Ui.Kind.PLAIN,retry);
        AbstractTableModel model=new AbstractTableModel() {
            final String[] names={"Session : serial / container","User ID","Activity","Samples","SQL ID"};
            @Override public int getRowCount() { return rows.size(); }
            @Override public int getColumnCount() { return names.length; }
            @Override public String getColumnName(int column) { return names[column]; }
            @Override public Object getValueAt(int row,int column) {
                SessionActivity value=rows.get(row);
                return switch(column) { case 0 -> value.session; case 1 -> value.user; case 2 -> value; case 3 -> value.samples; default -> value.sqlId; };
            }
        };
        JTable table=WaitEventsTable.table(model,32);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setToolTipText("Double-click a session, click its SQL ID, or press Enter for details");
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if(!SwingUtilities.isLeftMouseButton(event)) return;
                int row=table.rowAtPoint(event.getPoint()),column=table.columnAtPoint(event.getPoint());
                if(row>=0 && (event.getClickCount()==2 || (event.getClickCount()==1 && column==4))) { table.setRowSelectionInterval(row,row); open(row); }
            }
        });
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ENTER"),"session-details");
        table.getActionMap().put("session-details",new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { open(table.getSelectedRow()); }
        });
        int[] widths={190,80,460,80,150};
        for(int i=0;i<widths.length;i++) {
            TableColumn column=table.getColumnModel().getColumn(i);
            column.setPreferredWidth(widths[i]); column.setHeaderRenderer(new WaitEventsTable.HeaderRenderer(i==3));
            column.setCellRenderer(i==2 ? new ActivityRenderer() : i==0 || i==4 ? new CodeRenderer(i==4) : new WaitEventsTable.CellRenderer(i==3,false));
        }
        JPanel top=Ui.clear(new BorderLayout(12,0)); top.add(Ui.heading(Ui.text("Active sessions",1,Font.BOLD),status,legend),BorderLayout.CENTER); top.add(again,BorderLayout.EAST);
        add(top,BorderLayout.NORTH);
        add(Ui.scroll(table,()->Theme.now().card()),BorderLayout.CENTER);
        describe();
        worker.changed=()->{
            if(pending.compareAndSet(false,true)) SwingUtilities.invokeLater(()->{
                pending.set(false);
                String selected=table.getSelectedRow()>=0 && table.getSelectedRow()<rows.size() ? rows.get(table.getSelectedRow()).session : null;
                rows=worker.rows; model.fireTableDataChanged();
                for(int i=0;i<rows.size();i++) if(rows.get(i).session.equals(selected)) table.setRowSelectionInterval(i,i);
                Set<String> classes=new HashSet<>(); for(SessionActivity row:rows) for(String name:row.activity.keySet()) classes.add(Theme.waitClass(name));
                legend.show(classes); describe();
            });
        };
    }
    private void describe() { status.setText(worker.status.replace(" | "," \u00b7 ")); again.setVisible(worker.stopped()); }
    /** ASH is only read while someone is looking at it. */
    void watching(boolean selected) { worker.selected=selected; }

    private void open(int index) {
        if(index<0 || index>=rows.size()) return;
        SessionActivity sample=rows.get(index);
        if(details!=null) details.dispose();
        SessionDetailsDialog dialog=new SessionDetailsDialog(SwingUtilities.getWindowAncestor(this),
            worker.database.getDisplayName()+" \u00b7 "+worker.database.getConnectString(),sample.session);
        details=dialog; dialog.setVisible(true);
        if(!worker.requestDetails(sample,(found,error)->SwingUtilities.invokeLater(()->dialog.complete(sample,found,error))))
            dialog.complete(sample,null,new ConfigurationException("Session details are unavailable or another lookup is pending. Please try again shortly."));
    }

    private static final class CodeRenderer extends WaitEventsTable.CellRenderer {
        private final boolean link;
        CodeRenderer(boolean link) { super(false,false); this.link=link; }
        @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column) {
            super.getTableCellRendererComponent(table,value==null ? "\u2013" : value,selected,focus,row,column);
            setFont(Ui.mono(12)); if(link && value!=null) setForeground(Theme.now().accent()); setToolTipText(null); return this;
        }
    }
    static final class ActivityRenderer extends JComponent implements TableCellRenderer {
        private SessionActivity value;
        @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column) {
            this.value=(SessionActivity)value;
            setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            StringJoiner tooltip=new StringJoiner(", ");
            this.value.activity.forEach((name,count)->tooltip.add(name+": "+count+" samples ("+Math.round(count*100.0/this.value.samples)+"%)"));
            setToolTipText(tooltip.toString()); return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight());
            if(value!=null && value.samples>0) {
                Graphics2D g=Ui.smooth(graphics); long cumulative=0; int left=8,start=left,width=Math.max(0,getWidth()-16),y=getHeight()/2-7;
                for(Map.Entry<String,Long> entry:value.activity.entrySet()) {
                    cumulative+=entry.getValue(); int end=left+(int)Math.round(width*(double)cumulative/value.samples);
                    boolean last=cumulative==value.samples;
                    g.setColor(Theme.wait(entry.getKey())); g.fill(new RoundRectangle2D.Float(start,y,Math.max(1,end-start-(last ? 0 : 2)),14,4,4)); start=end;
                }
                g.dispose();
            }
            WaitEventsTable.hairline(graphics,this);
        }
    }
}
