package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import com.dom.waitmonitor.jaxb.*;
import java.awt.*;
import java.io.File;
import java.nio.file.Path;
import java.sql.*;
import java.util.function.*;
import javax.swing.*;

/** Adds a database to the display, or changes one that's there. Connecting and saving happen off the Swing event thread. */
final class DatabaseDialog extends JDialog {
    interface Save { void save(MonitoredDatabase entry) throws Exception; }
    interface Test { void connect(MonitoredDatabase entry) throws Exception; }

    final JTextField name=new JTextField(),connect=new JTextField(),user=new JTextField(),wallet=new JTextField();
    final JPasswordField password=new JPasswordField();
    final JCheckBox sessions=new JCheckBox("Show active sessions as well");
    final Note note=new Note();
    private final MonitoredDatabase previous;
    private final Predicate<String> nameTaken;
    private final Save save;
    private final Test test;
    private final Consumer<MonitoredDatabase> saved;
    private final Ui.Button check,accept;

    /** @param previous the entry being changed, or null to add one */
    DatabaseDialog(Window owner,MonitoredDatabase previous,Path file,Predicate<String> nameTaken,Save save,Consumer<MonitoredDatabase> saved) {
        this(owner,previous,file,nameTaken,save,DatabaseDialog::connect,saved);
    }
    DatabaseDialog(Window owner,MonitoredDatabase previous,Path file,Predicate<String> nameTaken,Save save,Test test,Consumer<MonitoredDatabase> saved) {
        super(owner,previous==null ? "Add a database" : "Edit "+previous.getDisplayName(),ModalityType.APPLICATION_MODAL);
        this.previous=previous; this.nameTaken=nameTaken; this.save=save; this.test=test; this.saved=saved;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE); Theme.decorate(this);
        placeholder(name,"Order entry"); placeholder(connect,"//host:1521/service"); placeholder(user,"monitor_user"); placeholder(wallet,"Only for Oracle Cloud");
        if(previous!=null) {
            name.setText(previous.getDisplayName()); connect.setText(previous.getConnectString()); user.setText(previous.getUsername());
            wallet.setText(previous.getCredentialsLocation()); placeholder(password,"Unchanged");
            sessions.setSelected(previous.getActiveSessionHistory()!=null && previous.getActiveSessionHistory().isEnabled());
        }
        sessions.setOpaque(false);

        Ui.Column body=new Ui.Column(14); body.setBorder(Ui.pad(18,20,18,20));
        body.add(field("Name",name,null)); body.add(field("Connect string",connect,null));
        JPanel account=Ui.clear(new GridLayout(1,2,14,0)); account.add(field("Username",user,null)); account.add(field("Password",password,null)); body.add(account);
        body.add(Ui.muted(file==null ? "Use env(NAME) to read the password from an environment variable." : "Saved scrambled, not encrypted. Use env(NAME) to read it from an environment variable.",-2));
        JPanel walletLine=Ui.clear(new BorderLayout(8,0)); walletLine.add(wallet,BorderLayout.CENTER);
        walletLine.add(new Ui.Button("Browse\u2026",null,Ui.Kind.PLAIN,this::browse),BorderLayout.EAST);
        body.add(field("Wallet ZIP",wallet,walletLine));
        JPanel history=Ui.clear(new BorderLayout(0,3)); history.add(sessions,BorderLayout.NORTH);
        Note licence=new Note(); licence.say("Reads Active Session History, part of the Oracle Diagnostics Pack. Turn this on only if this database is licensed for it: ticking the box confirms that it is.",false);
        licence.setBorder(Ui.pad(0,24,0,0)); history.add(licence,BorderLayout.CENTER); body.add(history);
        note.say(" ",false); body.add(note);

        check=new Ui.Button("Test connection",null,Ui.Kind.PLAIN,()->run(true));
        accept=new Ui.Button(previous==null ? "Add database" : "Save",null,Ui.Kind.PRIMARY,()->run(false));
        Ui.Surface header=new Ui.Surface(new BorderLayout(12,0),()->Theme.now().panel(),"b"); header.setBorder(Ui.pad(11,20,12,20));
        JPanel titles=Ui.clear(new GridLayout(2,1,0,1)); titles.add(Ui.text(getTitle(),1,Font.BOLD));
        titles.add(Ui.muted(file==null ? "Kept until you close the application" : "Saved in "+file.getFileName(),-1));
        header.add(new JLabel(new Ui.Mark(28)),BorderLayout.WEST); header.add(titles,BorderLayout.CENTER);
        Ui.Surface footer=new Ui.Surface(new BorderLayout(),()->Theme.now().panel(),"t"); footer.setBorder(Ui.pad(12,20,12,20));
        footer.add(check,BorderLayout.WEST); footer.add(Ui.row(8,new Ui.Button("Cancel",null,Ui.Kind.TOOL,this::dispose),accept),BorderLayout.EAST);
        Ui.Surface content=new Ui.Surface(new BorderLayout(),()->Theme.now().panel(),"");
        content.add(header,BorderLayout.NORTH); content.add(body,BorderLayout.CENTER); content.add(footer,BorderLayout.SOUTH);
        setContentPane(content); getRootPane().setDefaultButton(accept);
        getRootPane().registerKeyboardAction(event->dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        Ui.fix(content,520); pack();
        setResizable(false); setLocationRelativeTo(owner);
    }

    /** What's wrong with the form, or null. The first problem's field takes the focus. */
    String problem() {
        if(blank(name)) return at(name,"Give the database a name.");
        if((previous==null || !name.getText().trim().equals(previous.getDisplayName())) && nameTaken.test(tidy(name.getText())))
            return at(name,"There\u2019s already a database called "+tidy(name.getText())+".");
        if(blank(connect)) return at(connect,"Enter the connect string, such as //host:1521/service.");
        if(blank(user)) return at(user,"Enter the username to connect as.");
        String typed=new String(password.getPassword());
        if(typed.isEmpty() && previous==null) return at(password,"Enter the password.");
        if(PasswordReference.isReference(typed)) {
            try { PasswordReference.resolve(typed,System::getenv); }
            catch(IllegalArgumentException e) { return at(password,e.getMessage()+"."); }
        } else if(typed.startsWith("enc(")) {
            try { WaitMonitorFactory.decryptPassword(typed); }
            catch(Exception e) { return at(password,"That enc(\u2026) password can\u2019t be read. Type the password itself."); }
        }
        if(!blank(wallet) && !new File(wallet.getText().trim()).canRead()) return at(wallet,"The wallet ZIP can\u2019t be read.");
        return null;
    }
    /** The form as an entry, keeping anything in the old one that the form doesn't show. */
    MonitoredDatabase entry() {
        MonitoredDatabase entry=new MonitoredDatabase();
        entry.setDisplayName(tidy(name.getText())); entry.setConnectString(connect.getText().trim()); entry.setUsername(user.getText().trim());
        String typed=new String(password.getPassword());
        entry.setPassword(typed.isEmpty() && previous!=null ? previous.getPassword() : typed);
        entry.setCredentialsLocation(blank(wallet) ? null : wallet.getText().trim());
        ActiveSessionHistoryType history=previous==null ? null : previous.getActiveSessionHistory();
        if(previous!=null) { entry.setPosition(previous.getPosition()); entry.setComment(previous.getComment()); }
        if(sessions.isSelected()!=(history!=null && history.isEnabled())) {
            history=new ActiveSessionHistoryType(); history.setEnabled(sessions.isSelected()); history.setDiagnosticsPackAcknowledged(sessions.isSelected());
        }
        entry.setActiveSessionHistory(history);
        return entry;
    }
    /** Display names are stored as XML tokens, which hold single spaces only. */
    private static String tidy(String text) { return text.trim().replaceAll("\\s+"," "); }
    private static boolean blank(JTextField field) { return field.getText()==null || field.getText().isBlank(); }
    private static String at(JComponent field,String message) { field.requestFocusInWindow(); return message; }

    private void run(boolean testing) {
        String problem=problem();
        if(problem!=null) { note.say(problem,true); return; }
        MonitoredDatabase entry=entry();
        check.setEnabled(false); accept.setEnabled(false);
        note.say(testing ? "Connecting to "+entry.getConnectString()+"\u2026" : "Saving\u2026",false);
        new SwingWorker<Void,Void>() {
            @Override protected Void doInBackground() throws Exception {
                if(testing) { DatabaseStore.prepare(entry); test.connect(entry); } else save.save(entry);
                return null;
            }
            @Override protected void done() {
                Exception failure=null;
                try { get(); }
                catch(InterruptedException e) { Thread.currentThread().interrupt(); return; }
                catch(java.util.concurrent.ExecutionException e) { failure=e.getCause() instanceof Exception cause ? cause : e; }
                check.setEnabled(true); accept.setEnabled(true);
                if(failure!=null) note.say(ErrorReporter.describe(failure),true);
                else if(testing) note.say("Connected. The monitoring views can be read.",false);
                else { dispose(); saved.accept(entry); } // Once written to the file it belongs on the display, even if the dialog was closed meanwhile.
            }
        }.execute();
    }
    /** Connects, and reads the views the overview needs, so a missing privilege shows up here. */
    private static void connect(MonitoredDatabase entry) throws Exception {
        try(WalletCredentials wallet=entry.getCredentialsLocation()==null ? null : WalletCredentials.open(Path.of(entry.getCredentialsLocation()));
            Connection connection=MonitorConnections.connect(entry.getUsername(),WaitMonitorFactory.decryptPassword(entry.getPassword()),
                "jdbc:oracle:thin:@"+entry.getConnectString(),wallet);
            Statement statement=connection.createStatement()) {
            statement.setQueryTimeout(10);
            for(String view:new String[]{"v$system_event","v$sys_time_model"})
                try(ResultSet rows=statement.executeQuery("select count(*) from "+view)) { rows.next(); }
        }
    }
    private void browse() {
        JFileChooser chooser=new JFileChooser(blank(wallet) ? null : new File(wallet.getText().trim()).getParentFile());
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Wallet ZIP files","zip"));
        if(chooser.showOpenDialog(this)==JFileChooser.APPROVE_OPTION) wallet.setText(chooser.getSelectedFile().getAbsolutePath());
    }
    private static void placeholder(JTextField field,String text) { field.putClientProperty("JTextField.placeholderText",text); }
    private static JPanel field(String title,JComponent input,JComponent line) {
        JPanel field=Ui.clear(new BorderLayout(0,5)); JLabel label=Ui.text(title,0,Font.BOLD); label.setLabelFor(input);
        input.setPreferredSize(new Dimension(120,30));
        field.add(label,BorderLayout.NORTH); field.add(line==null ? input : line,BorderLayout.CENTER); return field;
    }
    /** A line or two of small text that wraps. */
    static final class Note extends JTextArea {
        private boolean bad;
        Note() { setEditable(false); setFocusable(false); setLineWrap(true); setWrapStyleWord(true); setColumns(40); setRows(2); }
        @Override public void updateUI() { super.updateUI(); setOpaque(false); setFont(Ui.font(-1,Font.PLAIN)); if(getBorder()==null || !(getBorder() instanceof javax.swing.border.EmptyBorder)) setBorder(Ui.pad(0,0,0,0)); }
        @Override public void setBounds(int x,int y,int width,int height) {
            boolean changed=width!=getWidth(); super.setBounds(x,y,width,height);
            if(changed) javax.swing.SwingUtilities.invokeLater(this::revalidate); // Wrapped text knows its height once it has a width.
        }
        @Override public Color getForeground() { return bad ? Theme.now().bad() : Theme.now().muted(); }
        void say(String text,boolean bad) { this.bad=bad; setText(text); repaint(); }
    }
}
