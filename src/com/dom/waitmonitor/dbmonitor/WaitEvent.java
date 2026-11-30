package com.dom.waitmonitor.dbmonitor;

public class WaitEvent {

    String event = null;
    String eventClass = null;
    long previousTotalWaits = 0;
    long previousTimeWaited = 0;
    long deltaTotalWaits = 0;
    long deltaTimeWaited = 0;
    double percentageCallTime = 0.0d;

    public WaitEvent(String event, long totalWaits, long timeWaited) {
        this.event = event;
        this.previousTotalWaits = totalWaits;
        this.previousTimeWaited = timeWaited;
    }

    public WaitEvent(String event, long totalWaits, long timeWaited, String eventClass) {
        this.event = event;
        this.previousTotalWaits = totalWaits;
        this.previousTimeWaited = timeWaited;
        this.eventClass = eventClass;
    }

    public void setDelta(long totalWaits, long timeWaited) {
        this.deltaTotalWaits = totalWaits - previousTotalWaits;
        this.deltaTimeWaited = timeWaited - previousTimeWaited;
    }

    public void setEvent(String event) {
        this.event = event;
    }

    public String getEvent() {
        return event;
    }

    public long getTotalWaits() {
        return deltaTotalWaits;
    }

    public long getTimeWaited() {
        return deltaTimeWaited;
    }

    public void printDelta() {
        System.out.println(event + " | " + deltaTotalWaits + " | " + deltaTimeWaited);
    }

    public void setPercentageCallTime(double percentageCallTime) {
        this.percentageCallTime = percentageCallTime;
    }

    public double getPercentageCallTime() {
        return percentageCallTime;
    }

    public long getPreviousTotalWaits() {
        return previousTotalWaits;
    }

    public long getPreviousTimeWaited() {
        return previousTimeWaited;
    }

    public String getEventClass() {
        return eventClass;
    }
}
