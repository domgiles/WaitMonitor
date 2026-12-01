package com.dom.waitmonitor;

import java.awt.*;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.text.*;

/** Read-only snapshot; no database work is performed on the Swing event thread. */
final class SessionDetailsDialog extends JDialog {
    private final JPanel information=new JPanel(new GridBagLayout());
    private static final Color GREEN=new Color(45,247,14);
    private final JTabbedPane sqlTabs=new JTabbedPane();
    SessionDetailsDialog(Window owner,String monitor) {
        super(owner,monitor+" - Session details",ModalityType.MODELESS);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        information.setBackground(Color.BLACK);
        information.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(7,7,7,7),
                BorderFactory.createMatteBorder(0,0,1,0,new Color(65,65,65))));
        showFields(java.util.Map.of("Status","Loading session details..."));
        sqlTabs.setBackground(Color.BLACK); sqlTabs.setForeground(new Color(45,247,14));
        sqlTabs.setUI(new SessionView.MonitorTabsUI(false));
        sqlTabs.setFont(new Font("Arial",Font.BOLD,11));
        JPanel content=new JPanel(new BorderLayout()); content.setBackground(Color.BLACK);
        content.add(information,BorderLayout.NORTH); content.add(sqlTabs,BorderLayout.CENTER);
        setContentPane(content); setSize(800,450); setLocationRelativeTo(owner);
    }
    void complete(SessionActivity sample,SessionDetails details,Exception error) {
        if(!isDisplayable()) return;
        if(error!=null) {
            java.util.Map<String,String> fields=new java.util.LinkedHashMap<>();
            fields.put("Session",sample.session); fields.put("Sampled SQL ID",SessionDetails.display(sample.sqlId));
            fields.put("Status",ErrorReporter.describe(error)); showFields(fields);
            return;
        }
        showFields(details.fields);
        sqlTabs.addTab("Sampled SQL",sqlPane(details.sampledSql));
        if(details.currentSqlId!=null && !details.currentSqlId.equals(sample.sqlId)) sqlTabs.addTab("Current SQL",sqlPane(details.currentSql));
    }
    private void showFields(java.util.Map<String,String> fields) {
        information.removeAll();
        int index=0;
        for(java.util.Map.Entry<String,String> field:fields.entrySet()) {
            int column=(index%2)*2,row=index/2;
            GridBagConstraints constraints=new GridBagConstraints();
            constraints.gridx=column; constraints.gridy=row;
            constraints.anchor=GridBagConstraints.WEST; constraints.insets=new Insets(2,0,3,8);
            JLabel label=new JLabel(field.getKey()+":");
            label.setForeground(new Color(135,185,135)); label.setFont(new Font("Arial",Font.BOLD,11));
            information.add(label,constraints);
            JTextField value=new JTextField(field.getValue());
            value.setEditable(false); value.setBorder(BorderFactory.createEmptyBorder());
            value.setBackground(Color.BLACK); value.setForeground(GREEN);
            value.setFont(new Font("Arial",Font.PLAIN,11)); value.setCaretColor(GREEN);
            value.setToolTipText(field.getValue());
            constraints.gridx=column+1; constraints.weightx=1; constraints.fill=GridBagConstraints.HORIZONTAL;
            information.add(value,constraints); index++;
        }
        information.revalidate(); information.repaint();
    }
    static JScrollPane sqlPane(String sql) {
        JTextPane pane=new JTextPane(); pane.setEditable(false);
        pane.setBackground(Color.BLACK); pane.setForeground(new Color(210,220,210));
        pane.setCaretColor(new Color(45,247,14)); pane.setFont(new Font(Font.MONOSPACED,Font.PLAIN,11));
        pane.setText(sql);
        StyledDocument document=pane.getStyledDocument();
        Pattern tokens=Pattern.compile("--[^\\r\\n]*|/\\*[\\s\\S]*?\\*/|'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|\\b(?:select|from|where|and|or|insert|into|values|update|set|delete|merge|join|left|right|inner|outer|on|group|by|order|having|union|all|as|case|when|then|else|end|with|over|partition|distinct|null|is|not|in|exists|begin|declare|return|create|table|commit|rollback)\\b|\\b[0-9]+(?:\\.[0-9]+)?\\b",Pattern.CASE_INSENSITIVE);
        Matcher matcher=tokens.matcher(sql);
        while(matcher.find()) {
            String token=matcher.group(); SimpleAttributeSet style=new SimpleAttributeSet();
            Color colour=token.startsWith("--") || token.startsWith("/*") ? new Color(140,150,140)
                : token.startsWith("'") ? new Color(230,185,110) : token.startsWith("\"") ? new Color(210,220,210)
                : Character.isDigit(token.charAt(0)) ? new Color(120,190,235) : new Color(45,247,14);
            StyleConstants.setForeground(style,colour);
            document.setCharacterAttributes(matcher.start(),matcher.end()-matcher.start(),style,false);
        }
        pane.setCaretPosition(0);
        pane.setBorder(BorderFactory.createEmptyBorder(6,6,6,6));
        JScrollPane scroll=new JScrollPane(pane); scroll.getViewport().setBackground(Color.BLACK);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setBackground(Color.BLACK);
        scroll.getVerticalScrollBar().setUI(new MonitorScrollBarUI()); scroll.getHorizontalScrollBar().setUI(new MonitorScrollBarUI());
        return scroll;
    }
}
