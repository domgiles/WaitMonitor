package com.dom.waitmonitor.dbmonitor;

import java.util.Comparator;


public class WaitEventComparator implements Comparator {


    public int compare(Object event1, Object event2) {
        int result = 0;
        WaitEvent waitEvent1 = (WaitEvent)event1;
        WaitEvent waitEvent2 = (WaitEvent)event2;
        if (waitEvent1.getTimeWaited() < waitEvent2.getTimeWaited()) {
            result = -1;
        } else if (waitEvent1.getTimeWaited() > waitEvent2.getTimeWaited()) {
            result = 1;
        } else {
            return 0;
        }
        return result;
    }
}
