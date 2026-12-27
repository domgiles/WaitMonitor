package com.dom.waitmonitor;

import java.awt.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/** Every change applies at once. The appearance is remembered; the rest last until the application closes. */
final class PreferencesFrame extends JDialog {
    PreferencesFrame(Window owner,Preference preferences,Theme.Appearance appearance,Consumer<Theme.Appearance> look) {
        super(owner,"Preferences",ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE); Theme.decorate(this);
        Ui.Surface header=new Ui.Surface(new BorderLayout(12,0),()->Theme.now().panel(),"b"); header.setBorder(Ui.pad(13,20,14,20));
        header.add(new JLabel(new Ui.Mark(28)),BorderLayout.WEST); header.add(Ui.text("Preferences",4,Font.BOLD),BorderLayout.CENTER);

        Ui.Column body=new Ui.Column(22); body.setBorder(Ui.pad(20,20,20,20));
        body.add(setting("Appearance","Used by every window, and remembered.",
            new Ui.Segments<>(List.of(Theme.Appearance.values()),value->value.label,appearance,look)));
        body.add(setting("Sessions to monitor","Background sessions include log writer and database writer.",eventChoices(preferences)));
        body.add(line("Refresh every","From 1 to 10 seconds.",refresh(preferences)));
        body.add(line("Scale charts automatically","Fits the vertical axis to the busiest moment on show.",
            new Ui.Switch("Scale charts automatically",preferences.isDynamicallyReset(),preferences::setDynamicallyReset)));

        Ui.Button done=new Ui.Button("Done",null,Ui.Kind.PRIMARY,this::dispose);
        Ui.Surface footer=new Ui.Surface(new BorderLayout(16,0),()->Theme.now().panel(),"t"); footer.setBorder(Ui.pad(12,20,12,20));
        footer.add(Ui.muted("Changes apply at once.",-1),BorderLayout.CENTER); footer.add(done,BorderLayout.EAST);

        Ui.Surface content=new Ui.Surface(new BorderLayout(),()->Theme.now().panel(),"");
        content.add(header,BorderLayout.NORTH); content.add(body,BorderLayout.CENTER); content.add(footer,BorderLayout.SOUTH);
        setContentPane(content); getRootPane().setDefaultButton(done);
        getRootPane().registerKeyboardAction(event->dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        Ui.fix(content,480); pack(); setResizable(false); setLocationRelativeTo(owner);
    }
    static Ui.Segments<Preference.EventTypes> eventChoices(Preference preferences) {
        return new Ui.Segments<>(List.of(Preference.EventTypes.values()),
            type->type==Preference.EventTypes.ForegroundOnly ? "Foreground only" : "Foreground and background",
            preferences.getMonitoredEvents(),preferences::setMonitoredEvents);
    }
    private static JComponent refresh(Preference preferences) {
        Ui.Text value=Ui.text("",0,Font.BOLD);
        Ui.Button less=new Ui.Button("\u2212",null,Ui.Kind.PLAIN,null),more=new Ui.Button("+",null,Ui.Kind.PLAIN,null);
        less.getAccessibleContext().setAccessibleName("Refresh more often"); more.getAccessibleContext().setAccessibleName("Refresh less often");
        Runnable show=()->{
            int seconds=preferences.getRefreshRate()/1000;
            value.setText(seconds+" s"); less.setEnabled(seconds>1); more.setEnabled(seconds<10);
        };
        less.addActionListener(event->{ preferences.setRefreshRate(preferences.getRefreshRate()/1000-1); show.run(); });
        more.addActionListener(event->{ preferences.setRefreshRate(preferences.getRefreshRate()/1000+1); show.run(); });
        show.run();
        return Ui.row(8,value,less,more);
    }
    private static JPanel words(String name,String note) {
        JPanel words=Ui.clear(new BorderLayout(0,2));
        words.add(Ui.text(name,0,Font.BOLD),BorderLayout.NORTH); words.add(Ui.muted(note,-1),BorderLayout.CENTER); return words;
    }
    private static JPanel setting(String name,String note,JComponent control) {
        JPanel setting=Ui.clear(new BorderLayout(0,8));
        setting.add(words(name,note),BorderLayout.NORTH); setting.add(control,BorderLayout.CENTER); return setting;
    }
    private static JPanel line(String name,String note,JComponent control) {
        JPanel line=Ui.clear(new BorderLayout(16,0));
        line.add(words(name,note),BorderLayout.CENTER); line.add(control,BorderLayout.EAST); return line;
    }
}
