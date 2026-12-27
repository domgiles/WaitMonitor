package com.dom.waitmonitor;


import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.ObjectFactory;
import com.dom.waitmonitor.jaxb.WaitMonitor;

import java.io.File;

import java.util.HashMap;
import java.util.Map;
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
        ENABLE_ASH, TERMINAL, MONITOR, ASCII, SMALL, CONFIG_CHOSEN;

    }

    private static final String DEFAULTCONFIGFILE = "databases.xml";

    public WaitMonitorMain(String[] args) throws Exception {

        logger.finest("Starting Run");
        Map<CommandLineOptions,Object> parameters = parseCommandLine(args);
        boolean terminal=parameters.containsKey(CommandLineOptions.TERMINAL);
        if(terminal && System.console()==null)
            throw new ConfigurationException("Terminal mode needs an interactive terminal. Run the packaged launcher directly without redirecting input/output.");
        String small=(String)parameters.get(CommandLineOptions.SMALL);
        if(terminal && small!=null) throw new ConfigurationException("Choose either --terminal or --small.");
        WaitMonitorFrame.Corner corner=small==null ? null : WaitMonitorFrame.Corner.named(small);
        WaitMonitor wm = null;
        File file = null;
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
            file = new File((String)parameters.get(WaitMonitorMain.CommandLineOptions.CONFIGFILE));
            wm = terminal ? new WaitMonitorFactory().getCPUMonitorFactory(file)
                    : desktopConfiguration(file,parameters.containsKey(CommandLineOptions.CONFIG_CHOSEN));
        }

        logger.fine("Parsed XML for WaitMonitor");
        logger.fine("Number of charts = " + wm.getMonitoredDatabase().size());
        int numberOfCharts = wm.getMonitoredDatabase().size();
        logger.fine("Number of databases to monitor = " + numberOfCharts);

        final WaitMonitor configuration = wm;
        java.nio.file.Path state=java.nio.file.Paths.get(System.getProperty("waitmonitor.state.dir",
                System.getProperty("user.home")+File.separator+".waitmonitor"));
        AshConsent consent=new AshConsent(state.resolve("ash-consents.properties"));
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
        } else {
            DatabaseStore store=new DatabaseStore(file==null ? null : file.toPath(),configuration.getTitle());
            AppSettings settings=new AppSettings(state.resolve("preferences.properties"));
            boolean systemDark=settings.appearance()==Theme.Appearance.SYSTEM && Theme.systemIsDark();
            SwingStartup.run(() -> showApplication(configuration,store,settings,systemDark,consent,confirmed,corner));
        }
    }

    private void showApplication(WaitMonitor wm,DatabaseStore store,AppSettings settings,boolean systemDark,AshConsent consent,
                                 MonitoredDatabase confirmed,WaitMonitorFrame.Corner corner) {
        Theme.apply(settings.appearance(),systemDark);
        WaitMonitorFrame wmf = new WaitMonitorFrame(wm,store,settings,systemDark,consent,confirmed);
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(wmf::shutdownMonitoring, "waitmonitor-shutdown-hook"));
            wmf.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            if(corner!=null) { wmf.setCorner(corner); wmf.setSmall(true); }
            wmf.startMonitoring();
            wmf.open();
            wmf.exitApplicationOnClose();
        } catch (RuntimeException e) {
            wmf.dispose();
            throw e;
        }
    }

    /** On the desktop, a first run needs no configuration file: databases can be added from the window. */
    static WaitMonitor desktopConfiguration(File file,boolean chosen) throws Exception {
        if(!chosen && !file.exists()) {
            WaitMonitor empty=new ObjectFactory().createWaitMonitor();
            empty.setTitle("Database Time Monitor");
            return empty;
        }
        WaitMonitor configuration=ConfigurationXml.read(file.toPath());
        return configuration.getMonitoredDatabase().isEmpty() ? configuration : new WaitMonitorFactory().getCPUMonitorFactory(file);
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

            if(cl.hasOption("small")) commandLineParameters.put(CommandLineOptions.SMALL,cl.getOptionValue("small","bottom-right"));

            if (cl.hasOption("h")) {
                printHelp(options);
                System.exit(0);
            } else {

                if (cl.hasOption("c")) {
                    commandLineParameters.put(CommandLineOptions.CONFIGFILE, cl.getOptionValue("c"));
                    commandLineParameters.put(CommandLineOptions.CONFIG_CHOSEN, true);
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
        Option small=Option.builder().longOpt("small").optionalArg(true).numberOfArgs(1).argName("corner")
                .desc("start as a small window in a corner of the screen: top-left, top-right, bottom-left or bottom-right (the default)").get();
        options.addOption(small);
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
