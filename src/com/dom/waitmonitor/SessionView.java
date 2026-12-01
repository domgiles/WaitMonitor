package com.dom.waitmonitor;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import javax.swing.table.*;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

/** Compact per-database cards; all Swing state is owned by the EDT. */
final class SessionView extends JPanel {
    private static final Color GREEN=new Color(45,247,14);
    private SessionDetailsDialog detailsDialog;
    private List<SessionActivity> rows=List.of();
    private final AtomicBoolean pending=new AtomicBoolean();
    SessionView(WaitChart overview,SessionWorker worker) {
        super(new BorderLayout());
        setBackground(Color.BLACK);
        JLabel status=new JLabel(worker.status);
        status.setForeground(GREEN);
        status.setFont(new Font("Arial",Font.PLAIN,10));
        status.setBorder(BorderFactory.createEmptyBorder(1,5,1,5));
        AbstractTableModel model=new AbstractTableModel() {
            final String[] names={"Session : serial / container","User ID","Activity","Samples","SQL ID"};
            public int getRowCount() { return rows.size(); }
            public int getColumnCount() { return names.length; }
            public String getColumnName(int column) { return names[column]; }
            public Object getValueAt(int row,int column) {
                SessionActivity value=rows.get(row);
                switch(column) {
                    case 0:return value.session; case 1:return value.user; case 2:return value;
                    case 3:return value.samples; default:return value.sqlId;
                }
            }
        };
        JTable table=new JTable(model);
        table.setToolTipText("Double-click a session, click its SQL ID, or press Enter for details");
        Runnable openDetails=()->{
            int index=table.getSelectedRow();
            if(index<0 || index>=rows.size()) return;
            SessionActivity sample=rows.get(table.convertRowIndexToModel(index));
            if(detailsDialog!=null) detailsDialog.dispose();
            SessionDetailsDialog dialog=new SessionDetailsDialog(SwingUtilities.getWindowAncestor(this),worker.database.getDisplayName());
            detailsDialog=dialog;
            dialog.setVisible(true);
            if(!worker.requestDetails(sample,(details,error)->SwingUtilities.invokeLater(()->dialog.complete(sample,details,error))))
                dialog.complete(sample,null,new ConfigurationException("Session details are unavailable or another lookup is pending. Please try again shortly."));
        };
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                if(!SwingUtilities.isLeftMouseButton(event)) return;
                int row=table.rowAtPoint(event.getPoint()),column=table.columnAtPoint(event.getPoint());
                if(row>=0 && (event.getClickCount()==2 || (event.getClickCount()==1 && column>=0 && table.convertColumnIndexToModel(column)==4))) {
                    table.setRowSelectionInterval(row,row); openDetails.run();
                }
            }
        });
        table.getInputMap().put(KeyStroke.getKeyStroke("ENTER"),"session-details");
        table.getActionMap().put("session-details",new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { openDetails.run(); }
        });
        table.setRowHeight(20);
        table.setBackground(Color.BLACK);
        table.setForeground(GREEN);
        table.setFont(new Font("Arial",Font.PLAIN,11));
        table.setSelectionBackground(new Color(20,55,20));
        table.setSelectionForeground(GREEN);
        table.setGridColor(new Color(65,65,65));
        table.setShowGrid(true);
        table.setIntercellSpacing(new Dimension(1,1));
        table.setFillsViewportHeight(true);
        DefaultTableCellRenderer heading=new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable owner,Object value,boolean selected,boolean focus,int row,int column) {
                super.getTableCellRendererComponent(owner,value,selected,focus,row,column);
                setFont(new Font("Arial",Font.BOLD,11));
                setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0,0,1,0,new Color(105,105,105)),
                    BorderFactory.createEmptyBorder(2,2,3,2)));
                return this;
            }
        };
        heading.setBackground(Color.BLACK); heading.setForeground(GREEN);
        heading.setFont(new Font("Arial",Font.BOLD,11));
        table.getTableHeader().setFont(new Font("Arial",Font.BOLD,11));
        table.getTableHeader().setDefaultRenderer(heading);
        table.getTableHeader().setBackground(Color.BLACK);
        table.getColumnModel().getColumn(2).setCellRenderer(new ActivityRenderer());
        table.getColumnModel().getColumn(2).setPreferredWidth(300);
        JPanel sessions=new JPanel(new BorderLayout());
        sessions.setBackground(Color.BLACK);
        JScrollPane scroll=new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Color.BLACK);
        scroll.setBackground(Color.BLACK);
        scroll.getVerticalScrollBar().setUI(new MonitorScrollBarUI());
        scroll.getHorizontalScrollBar().setUI(new MonitorScrollBarUI());
        JPanel corner=new JPanel();
        corner.setBackground(Color.BLACK);
        scroll.setCorner(JScrollPane.UPPER_RIGHT_CORNER,corner);
        sessions.add(scroll,BorderLayout.CENTER); sessions.add(status,BorderLayout.SOUTH);
        JTabbedPane tabs=new JTabbedPane();
        tabs.setBackground(Color.BLACK); tabs.setForeground(GREEN);
        tabs.setFont(new Font("Arial",Font.BOLD,11));
        tabs.setUI(new MonitorTabsUI());
        tabs.addTab("Overview",overview);
        tabs.addTab("Sessions",sessions);
        tabs.setToolTipTextAt(0,worker.database.getDisplayName()+" - wait overview");
        tabs.setToolTipTextAt(1,worker.database.getDisplayName()+" - recent active sessions");
        tabs.addChangeListener(e->{
            worker.selected=tabs.getSelectedIndex()==1;
            if(worker.selected) status.setText(worker.status);
        });
        add(tabs,BorderLayout.CENTER);
        worker.changed=()->{
            if(pending.compareAndSet(false,true)) SwingUtilities.invokeLater(()->{
                pending.set(false); rows=worker.rows; status.setText(worker.status); model.fireTableDataChanged();
            });
        };
    }
    /** Local styling avoids changing Swing defaults for the rest of the application. */
    static final class MonitorTabsUI extends BasicTabbedPaneUI {
        private final boolean showFocus;
        MonitorTabsUI() { this(true); }
        MonitorTabsUI(boolean showFocus) { this.showFocus=showFocus; }
        @Override protected void installDefaults() {
            super.installDefaults();
            tabInsets=new Insets(3,12,3,12);
            tabAreaInsets=new Insets(0,4,0,0);
            contentBorderInsets=new Insets(0,0,0,0);
        }
        @Override protected void paintTabBackground(Graphics g,int placement,int index,int x,int y,int w,int h,boolean selected) {
            g.setColor(selected ? new Color(15,35,15) : Color.BLACK);
            g.fillRect(x,y,w,h);
        }
        @Override protected void paintTabBorder(Graphics g,int placement,int index,int x,int y,int w,int h,boolean selected) {
            g.setColor(selected ? GREEN : new Color(55,75,55));
            g.fillRect(x+2,y+h-2,w-4,2);
        }
        @Override protected void paintText(Graphics g,int placement,Font font,FontMetrics metrics,int index,String title,Rectangle text,boolean selected) {
            g.setFont(font);
            g.setColor(selected ? GREEN : new Color(135,185,135));
            javax.swing.plaf.basic.BasicGraphicsUtils.drawStringUnderlineCharAt(g,title,tabPane.getDisplayedMnemonicIndexAt(index),text.x,text.y+metrics.getAscent());
        }
        @Override protected void paintContentBorder(Graphics g,int placement,int selected) { }
        @Override protected void paintFocusIndicator(Graphics g,int placement,Rectangle[] rectangles,int index,Rectangle icon,Rectangle text,boolean selected) {
            if(showFocus && selected && tabPane.hasFocus()) {
                g.setColor(GREEN);
                g.drawRect(text.x-3,text.y-1,text.width+6,text.height+2);
            }
        }
    }
    static final class ActivityRenderer extends JComponent implements TableCellRenderer {
        private SessionActivity value;
        public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column) {
            this.value=(SessionActivity)value;
            setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            StringJoiner tooltip=new StringJoiner(", ");
            this.value.activity.forEach((name,count)->tooltip.add(name+": "+count+" samples ("+Math.round(count*100.0/this.value.samples)+"%)"));
            setToolTipText(tooltip.toString()); return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight());
            if(value==null || value.samples==0) return;
            long cumulative=0; int start=2; int width=Math.max(0,getWidth()-4);
            for(Map.Entry<String,Long> entry:value.activity.entrySet()) {
                cumulative+=entry.getValue(); int end=2+(int)Math.round(width*(double)cumulative/value.samples);
                graphics.setColor(WaitEventKeyFrame.barColours.getOrDefault(entry.getKey(),WaitEventKeyFrame.barColours.get("Other")));
                graphics.fillRect(start,3,end-start,Math.max(0,getHeight()-6)); start=end;
            }
        }
    }
}
