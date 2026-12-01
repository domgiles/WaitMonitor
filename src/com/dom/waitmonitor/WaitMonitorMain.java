package com.dom.waitmonitor;


import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import com.dom.waitmonitor.jaxb.ObjectFactory;
import com.dom.waitmonitor.jaxb.WaitMonitor;

import java.awt.Dimension;
import java.awt.Frame;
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
        CREDENTIALS_FILE;

    }

    private static final String DEFAULTCONFIGFILE = "databases.xml";

    public WaitMonitorMain(String[] args) throws Exception {

        logger.finest("Starting Run");
        Map parameters = parseCommandLine(args);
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
        SwingStartup.run(() -> showApplication(configuration));
    }

    private void showApplication(WaitMonitor wm) throws Exception {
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

        WaitMonitorFrame wmf = new WaitMonitorFrame(wm, splashFrame);
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(wmf::shutdownMonitoring, "waitmonitor-shutdown-hook"));
            if (splashFrame != null) wmf.addConnectionListener(splashFrame);
            wmf.setSize(950, (numberOfCharts * 167) + 65);
            wmf.setTitle(wm.getTitle());
            wmf.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            wmf.startMonitoring();
            centerAndShow(wmf);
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
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        Dimension window = aWindow.getSize();
        if (window.height > screen.height) {
            window.height = screen.height;
        }
        if (window.width > screen.width) {
            window.width = screen.width;
        }
        int xCoord = (screen.width / 2 - window.width / 2);
        int yCoord = (screen.height / 2 - window.height / 2);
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
