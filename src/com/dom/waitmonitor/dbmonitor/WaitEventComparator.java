package com.dom.waitmonitor.dbmonitor;

import java.util.Comparator;

public class WaitEventComparator implements Comparator<WaitEvent> {
    @Override
    public int compare(WaitEvent first, WaitEvent second) {
        return Long.compare(first.getTimeWaited(), second.getTimeWaited());
    }
}
