package com.dom.waitmonitor.dbmonitor;


import com.dom.waitmonitor.Preference;
import com.dom.waitmonitor.WaitMonitorFactory;
import com.dom.waitmonitor.concurrent.WorkerGroup;
import com.dom.waitmonitor.Preference.EventTypes;

import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;


public class WaitEventsTestHarness {
    private static final Logger logger = Logger.getLogger(WaitEventsTestHarness.class.getName());

    public WaitEventsTestHarness(String username, String password, String connectString) throws Exception {
        AnalysisThread at = new AnalysisThread(username, "enc(" + WaitMonitorFactory.encrypt(password) + ")",
                connectString, null, new Preference(1, true, EventTypes.ForegroundOnly));
        try (WorkerGroup workers = new WorkerGroup()) {
            workers.add("waitmonitor-test-harness", at);
            workers.start();
            for (int i = 0; i < 10; i++) {
                print(at.getWaitEventClasses());
                Thread.sleep(1000);
            }
        }
    }

    public void print(Map<String, WaitEvent> list) {
        System.out.format(String.format("%1$-50s %2$20s %3$20s %4$20s\n", "Event", "Total Wait", "Times Waited", "Overall Percentage"));
        for (WaitEvent we : list.values()) {
            System.out.format(String.format("%1$-50s %2$20s %3$20s %4$20.2f\n", we.getEvent(), we.getTimeWaited(), we.getTotalWaits(), we.getPercentageCallTime()));
        }
    }

    public static void main(String[] args) {
        try {
            if (args.length != 3) {
                System.err.println("Usage: WaitEventsTestHarness <username> <password> <jdbc-url>");
                return;
            }
            new WaitEventsTestHarness(args[0], args[1], args[2]);
        } catch (Exception e) {
            com.dom.waitmonitor.ErrorReporter.report(logger,Level.SEVERE,"Unexpected Exception",e);
        }
    }

}
