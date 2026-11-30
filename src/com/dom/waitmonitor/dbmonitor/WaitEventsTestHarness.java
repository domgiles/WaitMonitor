package com.dom.waitmonitor.dbmonitor;


import com.dom.waitmonitor.Preference;
import com.dom.waitmonitor.Preference.EventTypes;

import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;


public class WaitEventsTestHarness {
    private static final Logger logger = Logger.getLogger(WaitEventsTestHarness.class.getName());

    public WaitEventsTestHarness() throws Exception {
        long c = System.currentTimeMillis();
        AnalysisThread at = new AnalysisThread("system", "manager1", "jdbc:oracle:thin:@//192.168.128.129/orcl", null, new Preference(1, true, EventTypes.ForegroundOnly));
        logger.fine("Created Thread in " + (System.currentTimeMillis() - c));
        //at.collectSystemStats();
        for (int i = 0; i < 10; i++) {
            long s = System.currentTimeMillis();
            Map<String, WaitEvent> list = at.getWaitEventClasses();
            print(list);
            Thread.sleep(1000);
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
            WaitEventsTestHarness weth = new WaitEventsTestHarness();
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Unexpected Exception", e);
        }
    }

}
