package com.dom.waitmonitor;

import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.text.*;

/** Read-only snapshot; no database work is performed on the Swing event thread. */
final class SessionDetailsDialog extends JDialog {
    private static final Set<String> CODE=Set.of("Sampled SQL ID","Current SQL ID");
    private final JPanel information=Ui.clear(new GridLayout(0,3,20,14));
    private final Ui.Pill status=new Ui.Pill(true);
    private final JPanel sqlArea=Ui.clear(new BorderLayout());
    private final Ui.Card sqlCard=new Ui.Card(new BorderLayout(0,10));
    private String shown="";

    SessionDetailsDialog(Window owner,String database,String session) {
        super(owner,"Session "+session,ModalityType.MODELESS);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE); Theme.decorate(this);
        JPanel titles=Ui.clear(new GridLayout(2,1,0,1));
        titles.add(Ui.text("Session "+session,1,Font.BOLD)); titles.add(Ui.muted(database,-1));
        Ui.Surface header=new Ui.Surface(new BorderLayout(12,0),()->Theme.now().panel(),"b");
        header.setBorder(Ui.pad(11,18,12,18));
        header.add(new JLabel(new Ui.Mark(28)),BorderLayout.WEST); header.add(titles,BorderLayout.CENTER); header.add(Ui.row(0,status),BorderLayout.EAST);
        status.show(Ui.Tone.QUIET,"Loading");
        Ui.Card fields=new Ui.Card(new BorderLayout()); fields.add(information);
        JPanel body=Ui.clear(new BorderLayout(0,14)); body.setBorder(Ui.pad(16,16,16,16));
        body.add(fields,BorderLayout.NORTH); body.add(sqlCard,BorderLayout.CENTER);
        fields(Map.of("Session",session)); message("Loading session details\u2026");
        Ui.Surface content=new Ui.Surface(new BorderLayout(),()->Theme.now().ground(),"");
        content.add(header,BorderLayout.NORTH); content.add(body,BorderLayout.CENTER);
        setContentPane(content); setSize(840,620); setMinimumSize(new Dimension(620,420)); setLocationRelativeTo(owner);
        getRootPane().registerKeyboardAction(event->dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }
    void complete(SessionActivity sample,SessionDetails details,Exception error) {
        if(!isDisplayable()) return;
        if(error!=null) {
            Map<String,String> known=new LinkedHashMap<>();
            known.put("Session",sample.session); known.put("Sampled SQL ID",SessionDetails.display(sample.sqlId));
            fields(known); status.show(Ui.Tone.BAD,"Not available"); message(ErrorReporter.describe(error)); return;
        }
        Map<String,String> found=new LinkedHashMap<>(details.fields);
        String state=found.remove("Status"),wait=found.remove("Wait state"); found.remove("Session");
        if(details.fields.containsKey("User")) status.show(Ui.Tone.QUIET,sentence(state)+(wait==null ? "" : " \u00b7 "+wait.toLowerCase(Locale.ROOT)));
        else status.show(Ui.Tone.QUIET,state);
        fields(found); sql(details,sample);
    }
    private static String sentence(String text) { return text==null || text.isEmpty() ? "" : text.substring(0,1).toUpperCase(Locale.ROOT)+text.substring(1).toLowerCase(Locale.ROOT); }

    private void fields(Map<String,String> fields) {
        information.removeAll();
        fields.forEach((name,value)->{
            JTextField text=new JTextField(value) {
                @Override public void updateUI() { super.updateUI(); setOpaque(false); setBorder(Ui.pad(0,0,0,0)); }
                @Override public Color getForeground() { return Theme.now().text(); }
            };
            text.setEditable(false); text.setCaretPosition(0); text.setToolTipText(value); text.getAccessibleContext().setAccessibleName(name);
            if(CODE.contains(name)) text.setFont(Ui.mono(13));
            JPanel field=Ui.clear(new BorderLayout(0,3)); field.add(Ui.muted(name,-1),BorderLayout.NORTH); field.add(text,BorderLayout.CENTER);
            information.add(field);
        });
        information.revalidate(); information.repaint();
    }
    private void message(String text) {
        sqlCard.removeAll(); sqlCard.add(Ui.heading(Ui.text("SQL",1,Font.BOLD),null,null),BorderLayout.NORTH);
        Ui.Text label=Ui.muted(text,0); label.setVerticalAlignment(SwingConstants.TOP); sqlCard.add(label,BorderLayout.CENTER);
        sqlCard.revalidate(); sqlCard.repaint();
    }
    private void sql(SessionDetails details,SessionActivity sample) {
        boolean differs=!Objects.equals(sample.sqlId,details.currentSqlId);
        JPanel left=Ui.clear(new FlowLayout(FlowLayout.LEADING,10,0));
        left.add(Ui.text("SQL",1,Font.BOLD));
        if(differs) left.add(new Ui.Segments<>(List.of("Sampled","Current"),name->name,"Sampled",name->show(name.equals("Sampled") ? details.sampledSql : details.currentSql)));
        else left.add(Ui.muted("sampled and current are the same",-1));
        JPanel bar=Ui.clear(new BorderLayout()); bar.add(left,BorderLayout.WEST);
        bar.add(new Ui.Button("Copy",new Ui.Glyph(Ui.Shape16.COPY),Ui.Kind.TOOL,
            ()->getToolkit().getSystemClipboard().setContents(new StringSelection(shown),null)),BorderLayout.EAST);
        sqlCard.removeAll(); sqlCard.add(bar,BorderLayout.NORTH); sqlCard.add(sqlArea,BorderLayout.CENTER);
        show(details.sampledSql);
    }
    private void show(String sql) {
        shown=sql; sqlArea.removeAll(); sqlArea.add(sqlPane(sql),BorderLayout.CENTER); sqlCard.revalidate(); sqlCard.repaint();
    }

    /** SQL in a fixed font, coloured, with line numbers. Long lines scroll rather than wrap. */
    static JScrollPane sqlPane(String sql) {
        SqlPane pane=new SqlPane(); pane.setEditable(false); pane.setText(sql); pane.colour(); pane.setCaretPosition(0);
        JScrollPane scroll=Ui.scroll(pane,()->Theme.now().card());
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setRowHeaderView(new LineNumbers(pane));
        return scroll;
    }
    private static final class SqlPane extends JTextPane {
        @Override public void updateUI() { super.updateUI(); setFont(Ui.mono(12)); setBorder(Ui.pad(2,12,2,6)); if(getStyledDocument()!=null) colour(); }
        @Override public Color getBackground() { return Theme.now().card(); }
        @Override public Color getForeground() { return Theme.now().text(); }
        @Override public boolean getScrollableTracksViewportWidth() { return getParent()!=null && getUI().getPreferredSize(this).width<=getParent().getWidth(); }
        void colour() {
            for(SqlHighlight.Token token:SqlHighlight.tokens(getText())) {
                SimpleAttributeSet style=new SimpleAttributeSet();
                StyleConstants.setForeground(style,Theme.sql(token.kind()));
                StyleConstants.setBold(style,token.kind()==SqlHighlight.Kind.KEYWORD);
                getStyledDocument().setCharacterAttributes(token.start(),token.end()-token.start(),style,false);
            }
        }
    }
    private static final class LineNumbers extends JComponent {
        private final JTextComponent text;
        LineNumbers(JTextComponent text) { this.text=text; }
        private int lines() { return text.getDocument().getDefaultRootElement().getElementCount(); }
        @Override public Dimension getPreferredSize() {
            return new Dimension(getFontMetrics(text.getFont()).stringWidth("0".repeat(Math.max(2,String.valueOf(lines()).length())))+6,text.getPreferredSize().height);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=Ui.smooth(graphics); g.setColor(Theme.now().card()); g.fillRect(0,0,getWidth(),getHeight());
            g.setFont(text.getFont()); g.setColor(Theme.now().muted()); FontMetrics metrics=g.getFontMetrics(); Rectangle visible=graphics.getClipBounds();
            for(int i=0;i<lines();i++) {
                try {
                    java.awt.geom.Rectangle2D line=text.modelToView2D(text.getDocument().getDefaultRootElement().getElement(i).getStartOffset());
                    if(line==null || line.getMaxY()<visible.y) continue;
                    if(line.getY()>visible.getMaxY()) break;
                    String number=String.valueOf(i+1);
                    g.drawString(number,getWidth()-metrics.stringWidth(number)-2,(int)line.getY()+metrics.getAscent());
                } catch(BadLocationException e) { break; }
            }
            g.dispose();
        }
    }
}
