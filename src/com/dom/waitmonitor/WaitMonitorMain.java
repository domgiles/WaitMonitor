package com.dom.waitmonitor;


import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.ObjectFactory;
import com.dom.waitmonitor.jaxb.WaitMonitor;

import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;

import java.io.File;

import java.net.URL;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JFrame;

import org.apache.commons.cli.*;
import org.apache.commons.cli.help.HelpFormatter;


public class WaitMonitorMain {

    private static final Logger logger = Logger.getLogger(WaitMonitorMain.class.getName());

    public enum CommandLineOptions {

        CONFIGFILE,
        USERNAME,
        PASSWORD,
        CONNECTSTRING,
        DISPLAYNAME,
        CREDENTIALS_FILE,
        ENABLE_ASH, TERMINAL, MONITOR, ASCII;

    }

    private static final String DEFAULTCONFIGFILE = "databases.xml";

    public WaitMonitorMain(String[] args) throws Exception {

        logger.finest("Starting Run");
        Map<CommandLineOptions,Object> parameters = parseCommandLine(args);
        boolean terminal=parameters.containsKey(CommandLineOptions.TERMINAL);
        if(terminal && System.console()==null)
            throw new ConfigurationException("Terminal mode needs an interactive terminal. Run the packaged launcher directly without redirecting input/output.");
        WaitMonitor wm = null;
        if ((parameters.get(CommandLineOptions.USERNAME) != null) ||
                (parameters.get(CommandLineOptions.PASSWORD) != null) ||
                (parameters.get(CommandLineOptions.CONNECTSTRING) != null) ||
                (parameters.get(CommandLineOptions.CREDENTIALS_FILE) != null)) {


            logger.fine("Creating WaitMonitor from command line options");
            ObjectFactory of = new ObjectFactory();
            wm = of.createWaitMonitor();
            wm.setTitle("Database Time Monitor");
            MonitoredDatabase md = of.createMonitoredDatabase();
            md.setUsername((String)parameters.get(CommandLineOptions.USERNAME));
            md.setPassword((String)parameters.get(CommandLineOptions.PASSWORD));
            md.setConnectString((String)parameters.get(CommandLineOptions.CONNECTSTRING));
            if (parameters.get(CommandLineOptions.CREDENTIALS_FILE) != null) {
                md.setCredentialsLocation((String)parameters.get(CommandLineOptions.CREDENTIALS_FILE));
            }
            logger.fine(md.getConnectString());
            String displayName = (String)parameters.get(CommandLineOptions.DISPLAYNAME);
            md.setDisplayName(displayName == null ? md.getConnectString() : displayName);
            wm.getMonitoredDatabase().add(md);
            WaitMonitorFactory.validateConfiguration(wm);
            WaitMonitorFactory.encryptPasswords(wm);
        } else {
            WaitMonitorFactory wmf = new WaitMonitorFactory();
            wm = wmf.getCPUMonitorFactory(new File((String)parameters.get(WaitMonitorMain.CommandLineOptions.CONFIGFILE)));
        }

        logger.fine("Parsed XML for WaitMonitor");
        logger.fine("Number of charts = " + wm.getMonitoredDatabase().size());
        int numberOfCharts = wm.getMonitoredDatabase().size();
        logger.fine("Number of databases to monitor = " + numberOfCharts);

        final WaitMonitor configuration = wm;
        AshConsent consent=new AshConsent(java.nio.file.Paths.get(System.getProperty("waitmonitor.state.dir",
                System.getProperty("user.home")+File.separator+".waitmonitor"),"ash-consents.properties"));
        String target=(String)parameters.get(CommandLineOptions.ENABLE_ASH);
        MonitoredDatabase confirmed=target==null ? null : AshConsent.target(configuration,target);
        if(confirmed!=null) {
            String warning="Active Session History uses Oracle Diagnostics Pack, a licensed option.\n"
                    +"Confirm that you are entitled to use it for monitor '"+target+"'.\n"
                    +"This acknowledgement will be remembered for this endpoint and database.\nProceed?";
            java.io.Console console=System.console();
            if(console!=null) {
                if(!"yes".equalsIgnoreCase(console.readLine("%s [type yes]: ",warning)))
                    throw new ConfigurationException("ASH acknowledgement declined; no ASH access was enabled.");
            } else {
                if(terminal) throw new ConfigurationException("ASH acknowledgement requires an interactive terminal.");
                final boolean[] accepted={false};
                SwingStartup.run(()->accepted[0]=javax.swing.JOptionPane.showConfirmDialog(null,warning,
                    "Oracle Diagnostics Pack acknowledgement",javax.swing.JOptionPane.YES_NO_OPTION,
                    javax.swing.JOptionPane.WARNING_MESSAGE)==javax.swing.JOptionPane.YES_OPTION);
                if(!accepted[0]) throw new ConfigurationException("ASH acknowledgement declined; no ASH access was enabled.");
            }
        }
        if(terminal) {
            TerminalDashboard dashboard=new TerminalDashboard(configuration,consent,confirmed,
                (String)parameters.get(CommandLineOptions.MONITOR),parameters.containsKey(CommandLineOptions.ASCII));
            dashboard.run();
            System.exit(0);
        } else SwingStartup.run(() -> showApplication(configuration,consent,confirmed));
    }

    private void showApplication(WaitMonitor wm,AshConsent consent,MonitoredDatabase confirmed) throws Exception {
        int numberOfCharts = wm.getMonitoredDatabase().size();
        setMyLookAndFeel();
        SplashWindow splashFrame = null;
        URL imageURL = WaitMonitorMain.class.getClassLoader().getResource("images/databasetimesplash.png");
        if (imageURL != null) {
            splashFrame = new SplashWindow(new Frame(), Toolkit.getDefaultToolkit().createImage(imageURL));
            splashFrame.display();
        } else {
            logger.log(Level.SEVERE, "Splash image not found");
        }

        WaitMonitorFrame wmf = new WaitMonitorFrame(wm, splashFrame,consent,confirmed);
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(wmf::shutdownMonitoring, "waitmonitor-shutdown-hook"));
            if (splashFrame != null) wmf.addConnectionListener(splashFrame);
            // Include the actual toolbar, headings and platform window decorations.
            wmf.pack();
            wmf.setSize(950,wmf.getHeight());
            wmf.setTitle(wm.getTitle());
            wmf.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            wmf.startMonitoring();
            centerAndShow(wmf);
            wmf.exitApplicationOnClose();
        } catch (Exception e) {
            wmf.dispose();
            throw e;
        } finally {
            if (splashFrame != null) {
                Window owner = splashFrame.getOwner();
                splashFrame.dispose();
                if (owner != null) owner.dispose();
            }
        }

    }

    private void setMyLookAndFeel() {

        if (System.getProperties().getProperty("os.name").equals("Mac OS X")) {
            System.setProperty("com.apple.mrj.application.apple.menu.about.name", "WaitMonitor");
        }
    }


    public static void centerAndShow(Window aWindow) {
        //aWindow.pack();
        Rectangle screenBounds=aWindow.getGraphicsConfiguration().getBounds();
        java.awt.Insets screenInsets=Toolkit.getDefaultToolkit().getScreenInsets(aWindow.getGraphicsConfiguration());
        Dimension screen=new Dimension(screenBounds.width-screenInsets.left-screenInsets.right,
                screenBounds.height-screenInsets.top-screenInsets.bottom);
        Dimension window = aWindow.getSize();
        if (window.height > screen.height) {
            window.height = screen.height;
        }
        if (window.width > screen.width) {
            window.width = screen.width;
        }
        aWindow.setSize(window);
        int xCoord = screenBounds.x+screenInsets.left+(screen.width / 2 - window.width / 2);
        int yCoord = screenBounds.y+screenInsets.top+(screen.height / 2 - window.height / 2);
        aWindow.setLocation(xCoord, yCoord);
        aWindow.setVisible(true);
    }

    public static void main(String[] args) {
        try {
            WaitMonitorMain wm = new WaitMonitorMain(args);
        } catch (Exception e) {
            ErrorReporter.startup(e);
            System.exit(-1);
        }
    }

    public static Map<CommandLineOptions, Object> parseCommandLine(String[] args) throws Exception {
        Options options = getOptions();
        CommandLineParser clp = new DefaultParser();
        Map<CommandLineOptions, Object> commandLineParameters = new HashMap<>();
        CommandLine cl;
        try {
            ErrorReporter.setDebug(false);
            cl = clp.parse(options, args);
            ErrorReporter.setDebug(cl.hasOption("debug"));
            if(cl.hasOption("terminal") || cl.hasOption("cl")) commandLineParameters.put(CommandLineOptions.TERMINAL,true);
            if(cl.hasOption("ascii")) commandLineParameters.put(CommandLineOptions.ASCII,true);
            if(cl.hasOption("monitor")) commandLineParameters.put(CommandLineOptions.MONITOR,cl.getOptionValue("monitor"));

            if (cl.hasOption("h")) {
                printHelp(options);
                System.exit(0);
            } else {

                if (cl.hasOption("c")) {
                    commandLineParameters.put(CommandLineOptions.CONFIGFILE, cl.getOptionValue("c"));
                } else {
                    commandLineParameters.put(CommandLineOptions.CONFIGFILE, DEFAULTCONFIGFILE);
                }
                if (cl.hasOption("u")) {
                    commandLineParameters.put(CommandLineOptions.USERNAME, cl.getOptionValue("u"));
                }
                if (cl.hasOption("p")) {
                    commandLineParameters.put(CommandLineOptions.PASSWORD, cl.getOptionValue("p"));
                }
                if (cl.hasOption("cs")) {
                    commandLineParameters.put(CommandLineOptions.CONNECTSTRING, cl.getOptionValue("cs"));
                    logger.fine(cl.getOptionValue("cs"));
                }
                if (cl.hasOption("d")) {
                    commandLineParameters.put(CommandLineOptions.DISPLAYNAME, cl.getOptionValue("d"));
                }
                if (cl.hasOption("enable-ash")) commandLineParameters.put(CommandLineOptions.ENABLE_ASH,cl.getOptionValue("enable-ash"));
                if (cl.hasOption("cf")) {
                    commandLineParameters.put(CommandLineOptions.CREDENTIALS_FILE, cl.getOptionValue("cf"));
                }
            }
            return commandLineParameters;
        } catch (ParseException e) {
            System.out.println("ERROR : " + e.getMessage());
            printHelp(options);
            throw new IllegalArgumentException("Invalid command-line arguments",e);
        }
    }

    private static void printHelp(Options options) throws java.io.IOException {
        HelpFormatter formatter = HelpFormatter.builder().setShowSince(false).get();
        formatter.setSyntaxPrefix("usage:");
        formatter.printHelp("parameters:", null, options, null, false);
    }

    public static Options getOptions() {
        Options options = new Options();
        Option option4 = new Option("c", "specify config file");
        option4.setArgs(1);
        option4.setArgName("filename");
        Option option5 = new Option("u", "username for connections (requires access to V$ tables i.e. system)");
        option5.setArgs(1);
        Option option6 = new Option("p", "password of user");
        option6.setArgs(1);
        Option option7 = new Option("cs", "connect string of database you wish to monitor. i.e. //<servername>/<servicename>");
        option7.setArgs(1);
        Option option8 = new Option("d", "display name for monitored database");
        option8.setArgs(1);
        Option option9 = new Option("cf", "the location of a crendentials file for Oracle Cloud (ADW/ATP/ExaExp)");
        option9.setArgs(1);

        Option option100 = new Option("h", "print this message");
        option100.setLongOpt("help");
        Option option20 = new Option("debug", "include diagnostic details and exception stack traces");
        Option ash=new Option(null,"enable-ash",true,"enable licensed ASH for one exact DisplayName; asks for acknowledgement and remembers database identity");
        ash.setArgName("DisplayName");
        options.addOption(ash);
        options.addOption(new Option(null,"terminal",false,"run an interactive terminal dashboard"));
        options.addOption(new Option("cl","cl",false,"alias for --terminal"));
        options.addOption(new Option(null,"monitor",true,"initial monitor DisplayName in terminal mode"));
        options.addOption(new Option(null,"ascii",false,"use ASCII chart graphics in terminal mode"));
        options.addOption(option4);
        options.addOption(option5);
        options.addOption(option6);
        options.addOption(option7);
        options.addOption(option8);
        options.addOption(option9);
        options.addOption(option20);
        options.addOption(option100);
        return options;
    }

}
